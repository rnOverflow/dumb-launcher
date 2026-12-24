package dev.dumblauncher

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** What the user picks: light or dark, a place on the colour wheel, and book lettering. No strength means plain. */
data class Look(val dark: Boolean = true, val hue: Float = 0f, val strength: Float = 0f, val serif: Boolean = false) {
    fun encode() = "$dark|$hue|$strength|$serif"

    companion object {
        fun decode(text: String): Look {
            val parts = text.split("|") // Looks saved before version 3.2 have no fourth part.
            return Look(parts[0].toBoolean(), parts[1].toFloat(), parts[2].toFloat(), parts.getOrNull(3).toBoolean())
        }
    }
}

/** Parts of the day that can each have their own look, with the hour they start. */
enum class DayPart(val label: Int, val greeting: Int, val from: Int) {
    MORNING(R.string.morning, R.string.good_morning, 5),
    AFTERNOON(R.string.afternoon, R.string.good_afternoon, 12),
    EVENING(R.string.evening, R.string.good_evening, 17),
    NIGHT(R.string.night, R.string.good_night, 21);

    companion object {
        /** Before the morning starts it is still night. */
        fun at(hour: Int): DayPart = entries.lastOrNull { hour >= it.from } ?: NIGHT
    }
}

/** Every colour of the app, worked out from one [look] so that text stays readable on any of them. */
class Palette(val look: Look) {
    private val seed = hsv(look.hue, look.strength, 1f)
    val back =
        if (look.dark) hsv(look.hue, look.strength * 0.75f, look.strength * 0.13f)
        else mix(0xFFF4F1EA.toInt(), seed, look.strength * 0.2f)
    val text =
        if (look.dark) mix(0xFFEDEBE6.toInt(), seed, look.strength * 0.15f)
        else mix(0xFF1B1A18.toInt(), hsv(look.hue, look.strength, 0.25f), look.strength * 0.6f)
    val soft = readable(mix(back, text, 0.63f))
    val accent =
        if (look.strength < 0.05f) text
        else readable(if (look.dark) mix(0xFFFFFFFF.toInt(), seed, 0.4f + look.strength * 0.5f) else hsv(look.hue, 0.5f + look.strength / 2, 0.75f))

    operator fun get(id: Int): Int = when (id) {
        R.color.black -> back
        R.color.surface -> mix(back, text, 0.08f)
        R.color.light -> text
        R.color.accent -> accent
        R.color.soft -> soft
        R.color.line -> mix(back, text, 0.16f)
        R.color.empty -> mix(back, text, 0.11f)
        R.color.dot -> mix(back, text, 0.3f)
        R.color.press -> (text and 0xFFFFFF) or 0x1A000000
        R.color.sage -> habit(0xFF8FC79A.toInt())
        R.color.sky -> habit(0xFF8DB8DE.toInt())
        R.color.lilac -> habit(0xFFB7A5DE.toInt())
        R.color.rose -> habit(0xFFDE9FA8.toInt())
        else -> habit(0xFFDDBE8A.toInt())
    }

    private fun habit(color: Int) = if (look.dark) color else mix(color, 0xFF000000.toInt(), 0.42f)

    /** Moves a colour towards the text colour until it can be read on the background. */
    private fun readable(color: Int): Int =
        (0..20).map { mix(color, text, it / 20f) }.first { it == text || contrast(it, back) >= 4.5 }
}

fun hsv(hue: Float, saturation: Float, value: Float): Int {
    val chroma = value * saturation
    val sector = (hue.mod(360f)) / 60f
    val x = chroma * (1 - abs(sector % 2 - 1))
    val (r, g, b) = when (sector.toInt()) {
        0 -> Triple(chroma, x, 0f)
        1 -> Triple(x, chroma, 0f)
        2 -> Triple(0f, chroma, x)
        3 -> Triple(0f, x, chroma)
        4 -> Triple(x, 0f, chroma)
        else -> Triple(chroma, 0f, x)
    }
    fun channel(c: Float) = ((c + value - chroma) * 255 + 0.5f).toInt()
    return (0xFF shl 24) or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
}

/** [amount] 0 gives [a], 1 gives [b]. */
fun mix(a: Int, b: Int, amount: Float): Int {
    fun channel(shift: Int): Int {
        val from = a shr shift and 0xFF
        return (from + ((b shr shift and 0xFF) - from) * amount + 0.5f).toInt() shl shift
    }
    return (0xFF shl 24) or channel(16) or channel(8) or channel(0)
}

/** The WCAG contrast ratio, from 1 to 21. Body text needs 4.5. */
fun contrast(a: Int, b: Int): Double {
    fun light(color: Int): Double {
        fun channel(shift: Int): Double {
            val c = (color shr shift and 0xFF) / 255.0
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
    val la = light(a)
    val lb = light(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

/** The colours in use now. LauncherApplication keeps it up to date. */
var palette = Palette(Look())

/** The current look's version of a colour resource. */
fun tint(id: Int): Int = palette[id]

/** The current look's typeface, for views that draw their own text. */
val lettering: Typeface get() = if (palette.look.serif) Typeface.SERIF else Typeface.create("sans-serif-light", Typeface.NORMAL)

/** Inflates a layout and gives it the current look. */
fun LayoutInflater.build(layout: Int, parent: ViewGroup): View =
    inflate(layout, parent, false).also { applyLook(it) }

private val LAYOUT_COLORS =
    listOf(R.color.black, R.color.surface, R.color.light, R.color.accent, R.color.soft, R.color.line)

/** Layouts name the plain dark colours; this swaps each for the current look's version. */
fun applyLook(view: View, colors: Map<Int, Int> = layoutColors(view.context)) {
    when (val background = view.background) {
        is ColorDrawable -> colors[background.color]?.let(view::setBackgroundColor)
        is RippleDrawable -> (background.mutate() as RippleDrawable).setColor(ColorStateList.valueOf(tint(R.color.press)))
    }
    if (view is TextView) {
        if (palette.look.serif) view.typeface = Typeface.SERIF
        colors[view.currentTextColor]?.let(view::setTextColor)
        colors[view.currentHintTextColor]?.let(view::setHintTextColor)
    }
    if (view is ViewGroup) for (i in 0 until view.childCount) applyLook(view.getChildAt(i), colors)
}

private fun layoutColors(context: Context) = LAYOUT_COLORS.associate { context.getColor(it) to tint(it) }
