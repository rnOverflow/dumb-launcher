package dev.dumblauncher

import android.app.AlarmManager
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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

    override fun onCreate() {
        super.onCreate()
        settings.addWeekPage()
        updateLook()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_USER_PRESENT) {
                    clockClosedAt = LONG_AGO
                    return
                }
                val off = intent.action == Intent.ACTION_SCREEN_OFF
                val pending = goAsync() // Keeps the phone awake until both jobs are done.
                val jobs = AtomicInteger(2)
                val done = { if (jobs.decrementAndGet() == 0) pending.finish() }
                if (off) {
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
    private fun askToLogOn(clockClosed: Boolean = false) {
        days.endIfOver()
        if (settings.today == null && !settings.asksToLogOn) return
        if (isScreenOn() && !clockClosed) return
        val time = days.nextAsk()
        if (System.currentTimeMillis() < time) {
            val alarms = getSystemService(AlarmManager::class.java)
            alarms.cancel(askLater)
            alarms.setExact(AlarmManager.RTC_WAKEUP, time, "log on", askLater, null)
        } else if (settings.asksToLogOn) {
            startActivity(
                Intent(this, WakeActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
            )
        }
    }

    private val askLater = AlarmManager.OnAlarmListener { askToLogOn() }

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
}
