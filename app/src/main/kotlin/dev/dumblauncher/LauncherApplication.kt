package dev.dumblauncher

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import java.util.concurrent.Executors

/** Puts a new quote on the lock screen each time the screen turns off, ready for the next look. */
class LauncherApplication : Application() {
    val settings by lazy { Settings(this) }
    val quotes by lazy { Quotes(this, settings) }
    val background = Executors.newSingleThreadExecutor()

    override fun onCreate() {
        super.onCreate()
        val screenOff = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (!settings.lockQuotes) return
                val pending = goAsync() // Keeps the phone awake until the quote is drawn.
                background.execute {
                    quotes.next()
                    quotes.showOnLockScreen()
                    pending.finish()
                }
            }
        }
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }
}
