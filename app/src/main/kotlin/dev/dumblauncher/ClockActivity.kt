package dev.dumblauncher

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.ColorDrawable
import android.os.BatteryManager
import android.os.Bundle
import android.text.format.DateFormat
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

const val AUTOMATIC = "automatic"
private const val MINUTES_ON_BATTERY = 10

/** The flip clock, shown over the lock screen while the phone stands on its side. Tap to close. */
class ClockActivity : Activity() {
    private val app get() = application as LauncherApplication
    private lateinit var flip: FlipView
    val isAutomatic get() = intent.getBooleanExtra(AUTOMATIC, false)
    private var minutesOnBattery = 0
    private var wasSideways = false
    private var steady = 0

    private val everyMinute = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (getSystemService(BatteryManager::class.java).isCharging) minutesOnBattery = 0
            else if (++minutesOnBattery >= MINUTES_ON_BATTERY) return finish()
            refresh()
        }
    }

    private val tilt by lazy {
        Tilt(this) { x, y, _ ->
            if (isSideways(x, y)) wasSideways = true
            steady = if (wasSideways && isUpright(x, y)) steady + 1 else 0
            if (steady >= 5) finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(if (palette.look.dark) R.style.Theme_Dumb else R.style.Theme_Dumb_Light)
        super.onCreate(savedInstanceState)
        app.clock = this
        wasSideways = isAutomatic
        setContentView(R.layout.clock)
        flip = findViewById(R.id.flip)
        window.setBackgroundDrawable(ColorDrawable(tint(R.color.black)))
        val root = findViewById<View>(R.id.clockRoot)
        applyLook(root)
        root.setOnClickListener { finish() }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply {
            screenBrightness = 0.25f
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, root).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(everyMinute, IntentFilter(Intent.ACTION_TIME_TICK))
        tilt.start()
        refresh()
    }

    override fun onStop() {
        super.onStop()
        unregisterReceiver(everyMinute)
        tilt.stop()
    }

    override fun onDestroy() {
        super.onDestroy()
        app.clockClosed(this)
    }

    private fun refresh() {
        val now = LocalDateTime.now()
        val hour = if (DateFormat.is24HourFormat(this)) "HH" else "h"
        flip.show(now.format(DateTimeFormatter.ofPattern(hour)), now.format(DateTimeFormatter.ofPattern("mm")))
        val date = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM")
        findViewById<TextView>(R.id.clockDate).text = now.format(DateTimeFormatter.ofPattern(date))
        findViewById<TextView>(R.id.clockBattery).text = getString(
            R.string.battery,
            getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY),
        )
        // Moves a little every minute, so nothing burns into the screen.
        val step = 3 * resources.displayMetrics.density
        findViewById<View>(R.id.clockRoot).apply {
            translationX = (now.minute % 5 - 2) * step
            translationY = (now.minute / 5 % 5 - 2) * step
        }
    }
}
