package dev.dumblauncher

import android.app.AlarmManager
import android.app.Application
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import java.time.LocalTime
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

private const val LONG_AGO = -60_000L

/**
 * Each time the screen turns off: puts today's quote on the lock screen, moves to the look for this part of the
 * day, asks whether the user is up if they haven't logged on, and shows the flip clock if the phone is on its side.
 */
class LauncherApplication : Application() {
    val settings by lazy { Settings(this) }
    val quotes by lazy { Quotes(this, settings) }
    val days by lazy { Days(this, settings) }
    val background = Executors.newSingleThreadExecutor()
    var main: MainActivity? = null
    var clock: ClockActivity? = null
    private var clockClosedAt = LONG_AGO

    /** Whether the phone was unlocked since the screen came on, so more than a glance at the time. */
    private var inUse = false

    override fun onCreate() {
        super.onCreate()
        settings.addWeekPage()
        settings.addDaysBlock()
        inUse = isScreenOn() && !isLocked()
        updateLook()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_USER_PRESENT) {
                    clockClosedAt = LONG_AGO
                    inUse = true
                    return
                }
                if (intent.action == Intent.ACTION_SCREEN_ON) {
                    if (!isLocked()) inUse = true
                    return
                }
                val off = intent.action == Intent.ACTION_SCREEN_OFF
                val pending = goAsync() // Keeps the phone awake until both jobs are done.
                val jobs = AtomicInteger(2)
                val done = { if (jobs.decrementAndGet() == 0) pending.finish() }
                if (off) {
                    if (inUse) settings.lastUsed = System.currentTimeMillis()
                    inUse = false
                    updateLook()
                    askToLogOn()
                }
                if (intent.action != Intent.ACTION_POWER_CONNECTED) {
                    background.execute {
                        quotes.updateLockScreen()
                        done()
                    }
                } else done()
                if (intent.action != Intent.ACTION_DATE_CHANGED) showClockIfSideways(done) else done()
            }
        }
        val events = IntentFilter(Intent.ACTION_SCREEN_OFF).apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }
        registerReceiver(receiver, events)
    }

    /** Applies the look for now. The launcher is redrawn out of sight when possible. */
    fun updateLook() {
        val look = settings.lookOf(if (settings.lookByDay) DayPart.at(LocalTime.now().hour) else null)
        if (look != palette.look) palette = Palette(look)
        main?.redrawIfLookChanged()
    }

    /**
     * Opens the log on screen over the lock screen, or sets an alarm for when it is time to. Only while the screen
     * is off or the flip clock was just closed, so that it never covers a ringing alarm or a call.
     */
    fun askToLogOn(clockClosed: Boolean = false) {
        days.endIfOver()
        if (settings.today == null && !settings.asksToLogOn) return
        if (isScreenOn() && !clockClosed) return
        val time = days.nextAsk()
        if (System.currentTimeMillis() < time) {
            val ask = Intent(this, AskReceiver::class.java)
            getSystemService(AlarmManager::class.java)
                .wakeAt(time, PendingIntent.getBroadcast(this, 0, ask, PendingIntent.FLAG_IMMUTABLE))
            return
        }
        days.noticeSleep()
        if (settings.asksToLogOn) {
            startActivity(
                Intent(this, WakeActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
            )
        }
    }

    private fun showClockIfSideways(done: () -> Unit) {
        // The power button closes the clock, and it shouldn't come straight back. Nor should it when the lock
        // screen it was closed on goes dark.
        clock?.let {
            it.finish()
            return done()
        }
        val justClosed = SystemClock.elapsedRealtime() - clockClosedAt < 30_000
        if (!settings.sidewaysClock || justClosed || isScreenOn()) return done()
        watchForSideways(this) { sideways ->
            if (sideways && !isScreenOn()) {
                startActivity(
                    Intent(this, ClockActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                        .putExtra(AUTOMATIC, true),
                )
            }
            done()
        }
    }

    fun clockClosed(closed: ClockActivity) {
        if (clock !== closed) return
        clock = null
        if (!closed.isAutomatic) return
        clockClosedAt = SystemClock.elapsedRealtime()
        askToLogOn(clockClosed = true)
    }

    private fun isScreenOn() = getSystemService(PowerManager::class.java).isInteractive

    private fun isLocked() = getSystemService(KeyguardManager::class.java).isKeyguardLocked
}

/** Rings in the night, unheard, so that the question is on the lock screen when the user wakes up. */
class AskReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) =
        (context.applicationContext as LauncherApplication).askToLogOn()
}

/** On time, even if the phone has been lying still for hours. */
fun AlarmManager.wakeAt(time: Long, action: PendingIntent) {
    if (Build.VERSION.SDK_INT < 31 || canScheduleExactAlarms()) {
        setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, action)
    } else {
        setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, action)
    }
}
