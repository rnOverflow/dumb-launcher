package dev.dumblauncher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

/** The A–Z strip beside the app list. Slide along it to jump. It reaches the screen's edge, for thumbs. */
class LetterRail(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var onPick: (index: Int) -> Unit = {}
    var letters: List<String> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        if (palette.look.serif) typeface = lettering
    }
    private var picked = -1

    /** Letters sit close together in the middle, and only spread out to fit. */
    private val step get() = min(18 * density, height / letters.size.coerceAtLeast(1).toFloat())
    private val start get() = (height - step * letters.size) / 2

    override fun onDraw(canvas: Canvas) {
        letters.forEachIndexed { i, letter ->
            paint.color = tint(if (i == picked) R.color.accent else R.color.soft)
            paint.textSize = min(12 * density, step * 0.85f) * if (i == picked) 1.5f else 1f
            canvas.drawText(letter, width - 38 * density, start + step * (i + 0.8f), paint)
        }
    }

    @SuppressLint("ClickableViewAccessibility") // The list itself scrolls and has a search box.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (letters.isEmpty()) return false
        val before = picked
        picked = when (event.actionMasked) {
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> -1
            else -> ((event.y - start) / step).toInt().coerceIn(letters.indices)
        }
        if (picked != before) {
            invalidate()
            if (picked >= 0) {
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onPick(picked)
            }
        }
        return true
    }
}
