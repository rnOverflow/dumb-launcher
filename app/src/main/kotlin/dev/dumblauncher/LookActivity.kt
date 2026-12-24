package dev.dumblauncher

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private class Mood(val name: Int, val hue: Float, val strength: Float, val serif: Boolean = false)

private val MOODS = listOf(
    Mood(R.string.mood_plain, 0f, 0f),
    Mood(R.string.mood_paper, 0f, 0f, serif = true),
    Mood(R.string.mood_calm, 208f, 0.6f),
    Mood(R.string.mood_focused, 150f, 0.55f),
    Mood(R.string.mood_energetic, 16f, 0.9f),
    Mood(R.string.mood_cosy, 36f, 0.7f),
    Mood(R.string.mood_dreamy, 265f, 0.55f),
    Mood(R.string.mood_loving, 340f, 0.6f),
)

/** Light or dark and a colour, for the whole day or for each part of it. This screen is its own preview. */
class LookActivity : ComponentActivity() {
    private val app by lazy { application as LauncherApplication }
    private val settings by lazy { app.settings }
    private lateinit var wheel: ColorWheelView
    private lateinit var root: View

    /** The part being changed, or null for the whole day. */
    private var part: DayPart? = null
    private var look = Look()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.look)
        root = findViewById(R.id.lookRoot)
        wheel = findViewById(R.id.wheel)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val space = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(space.left, space.top, space.right, space.bottom)
            WindowInsetsCompat.CONSUMED
        }

        val parts = findViewById<LinearLayout>(R.id.lookParts)
        for (choice in listOf<DayPart?>(null) + DayPart.entries) {
            addChoice(parts, choice?.label ?: R.string.all_day, choice) {
                settings.lookByDay = choice != null
                open(choice)
            }
        }
        val moods = findViewById<LinearLayout>(R.id.lookMoods)
        for (mood in MOODS) {
            addChoice(moods, mood.name, mood) { change(look.copy(hue = mood.hue, strength = mood.strength, serif = mood.serif)) }
        }
        findViewById<View>(R.id.lookDark).setOnClickListener { change(look.copy(dark = true)) }
        findViewById<View>(R.id.lookLight).setOnClickListener { change(look.copy(dark = false)) }
        findViewById<View>(R.id.lookDone).setOnClickListener { finish() }
        findViewById<View>(R.id.clockNow).setOnClickListener { startActivity(Intent(this, ClockActivity::class.java)) }
        findViewById<View>(R.id.moreOptions).setOnClickListener { startActivity(Intent(this, OptionsActivity::class.java)) }
        findViewById<View>(R.id.clockToggle).setOnClickListener {
            settings.sidewaysClock = !settings.sidewaysClock
            repaint()
        }
        wheel.onPick = { hue, strength -> change(look.copy(hue = hue, strength = strength)) }

        arrange(resources.configuration)
        open(if (settings.lookByDay) DayPart.at(LocalTime.now().hour) else null)
    }

    override fun onConfigurationChanged(config: Configuration) {
        super.onConfigurationChanged(config)
        arrange(config)
    }

    /** The launcher behind redraws itself while this screen is still in front of it. */
    override fun onPause() {
        super.onPause()
        app.updateLook()
    }

    private fun arrange(config: Configuration) = findViewById<LinearLayout>(R.id.lookPanes)
        .splitWhenWide(config.orientation == Configuration.ORIENTATION_LANDSCAPE, stretch = false)

    private fun addChoice(into: LinearLayout, label: Int, value: Any?, onClick: () -> Unit) {
        val choice = layoutInflater.inflate(R.layout.choice, into, false) as TextView
        choice.setText(label)
        choice.textSize = 18f
        choice.tag = value
        choice.setOnClickListener { onClick() }
        into.addView(choice)
    }

    private fun open(part: DayPart?) {
        this.part = part
        look = settings.lookOf(part)
        repaint()
    }

    private fun change(look: Look) {
        this.look = look
        settings.setLook(part, look)
        repaint()
    }

    private fun repaint() {
        val colors = Palette(look)
        window.decorView.setBackgroundColor(colors.back)
        val bars = if (look.dark) SystemBarStyle.dark(Color.TRANSPARENT)
        else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)

        fun mark(row: Int, isPicked: (Any?) -> Boolean) {
            val choices = findViewById<ViewGroup>(row)
            for (i in 0 until choices.childCount) choices.getChildAt(i).let { it.isSelected = isPicked(it.tag) }
        }
        mark(R.id.lookParts) { it == part }
        mark(R.id.lookMoods) { it is Mood && it.strength == look.strength && it.hue == look.hue && it.serif == look.serif }
        findViewById<View>(R.id.lookDark).isSelected = look.dark
        findViewById<View>(R.id.lookLight).isSelected = !look.dark
        findViewById<TextView>(R.id.clockToggle).setText(
            if (settings.sidewaysClock) R.string.sideways_on else R.string.sideways_off,
        )

        fun hour(hour: Int) = LocalTime.of(hour, 0).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
        findViewById<TextView>(R.id.lookHours).text = part?.let {
            val next = DayPart.entries[(it.ordinal + 1) % DayPart.entries.size]
            getString(R.string.part_hours, getString(it.label), hour(it.from), hour(next.from))
        } ?: getString(R.string.all_day_hint)

        fun paint(view: View) {
            if (view is TextView) {
                view.typeface = when {
                    look.serif -> Typeface.SERIF
                    view.id == R.id.lookTitle -> Typeface.create("sans-serif-thin", Typeface.NORMAL)
                    else -> Typeface.create("sans-serif-light", Typeface.NORMAL)
                }
                view.setTextColor(
                    if (view.isSelected || view.id == R.id.lookTitle) colors.accent
                    else if (view.id == R.id.lookDone || view.id == R.id.lookQuestion) colors.text
                    else colors.soft,
                )
            }
            if (view is ViewGroup) for (i in 0 until view.childCount) paint(view.getChildAt(i))
        }
        paint(root)
        wheel.show(look.hue, look.strength, colors.text)
    }
}
