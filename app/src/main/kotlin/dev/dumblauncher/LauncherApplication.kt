package dev.dumblauncher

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
 * Each time the screen turns off: puts a new quote on the lock screen, moves to the look for this part of the
 * day, and shows the flip clock if the phone is on its side.
 */
class LauncherApplication : Application() {
    val settings by lazy { Settings(this) }
    val quotes by lazy { Quotes(this, settings) }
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
                if (off) updateLook()
                if (off && settings.lockQuotes) {
                    background.execute {
                        quotes.next()
                        quotes.showOnLockScreen()
                        done()
                    }
                } else done()
                showClockIfSideways(done)
            }
        }
        val events = IntentFilter(Intent.ACTION_SCREEN_OFF).apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_POWER_CONNECTED)
        }
        registerReceiver(receiver, events)
    }

    /** Applies the look for now. The launcher is redrawn out of sight when possible. */
    fun updateLook() {
        val look = settings.lookOf(if (settings.lookByDay) DayPart.at(LocalTime.now().hour) else null)
        if (look != palette.look) palette = Palette(look)
        main?.redrawIfLookChanged()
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
        if (closed.isAutomatic) clockClosedAt = SystemClock.elapsedRealtime()
    }

    private fun isScreenOn() = getSystemService(PowerManager::class.java).isInteractive
}
