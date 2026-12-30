package dev.dumblauncher

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/** A full screen of its own, in the current look and clear of the system bars. */
abstract class PlainActivity(private val layout: Int) : ComponentActivity() {
    protected val app by lazy { application as LauncherApplication }
    protected val settings by lazy { app.settings }

    override fun onCreate(savedInstanceState: Bundle?) {
        val dark = palette.look.dark
        setTheme(if (dark) R.style.Theme_Dumb else R.style.Theme_Dumb_Light)
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(ColorDrawable(tint(R.color.black)))
        val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
        else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        setContentView(layout)
        val root = findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        applyLook(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view: View, insets ->
            val space = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime(),
            )
            view.setPadding(space.left, space.top, space.right, space.bottom)
            WindowInsetsCompat.CONSUMED
        }
    }
}
