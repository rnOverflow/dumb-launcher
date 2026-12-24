package dev.dumblauncher

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs
import kotlin.math.min

private const val GAP = 0.08f // Between the cards, as a share of a card's size.

/** Two cards of digits whose top half falls over when they change, like an old station clock. */
class FlipView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val card = Paint(Paint.ANTI_ALIAS_FLAG)
    private val digits = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = if (palette.look.serif) Typeface.create("serif", Typeface.BOLD) else Typeface.create("sans-serif-medium", Typeface.NORMAL)
        color = palette.accent
    }
    private val split = Paint().apply { color = palette.back }
    private var top = mix(palette.back, palette.text, 0.13f)
    private var bottom = mix(palette.back, palette.text, 0.1f)
    private val box = RectF()

    private var old = listOf("", "")
    private var new = listOf("", "")
    private var turn = 1f
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 420
        addUpdateListener {
            turn = it.animatedValue as Float
            invalidate()
        }
    }

    fun paint(back: Int, card: Int, text: Int) {
        split.color = back
        top = card
        bottom = mix(back, card, 0.8f)
        digits.color = text
        invalidate()
    }

    fun show(left: String, right: String) {
        val next = listOf(left, right)
        if (next == new) return
        old = new
        new = next
        contentDescription = "$left:$right"
        animator.cancel()
        // The first time there is nothing to turn over from.
        if (old[0].isEmpty() || !isShown) {
            turn = 1f
            invalidate()
        } else animator.start()
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val width = MeasureSpec.getSize(widthSpec)
        val wanted = (width / (2 + GAP)).toInt()
        setMeasuredDimension(width, resolveSize(wanted, heightSpec))
    }

    override fun onDraw(canvas: Canvas) {
        val size = min(width / (2 + GAP), height.toFloat())
        val left = (width - size * (2 + GAP)) / 2
        val y = (height - size) / 2
        digits.textSize = size * 0.68f
        for (i in 0..1) drawCard(canvas, left + i * size * (1 + GAP), y, size, old[i], new[i])
    }

    private fun drawCard(canvas: Canvas, x: Float, y: Float, size: Float, from: String, to: String) {
        val turning = turn < 1f && from != to
        drawHalf(canvas, x, y, size, to, true, 1f)
        drawHalf(canvas, x, y, size, if (turning) from else to, false, 1f)
        if (turning) {
            // The flap: the old top half folds down, then the new bottom half opens.
            val open = abs(1 - turn * 2)
            if (turn < 0.5f) drawHalf(canvas, x, y, size, from, true, open) else drawHalf(canvas, x, y, size, to, false, open)
        }
        canvas.drawRect(x, y + size / 2 - size * 0.006f, x + size, y + size / 2 + size * 0.006f, split)
    }

    private fun drawHalf(canvas: Canvas, x: Float, y: Float, size: Float, text: String, isTop: Boolean, open: Float) {
        val middle = y + size / 2
        canvas.save()
        canvas.scale(1f, open, x, middle)
        if (isTop) canvas.clipRect(x, y, x + size, middle) else canvas.clipRect(x, middle, x + size, y + size)
        card.color = if (isTop) top else bottom
        box.set(x, y, x + size, y + size)
        canvas.drawRoundRect(box, size * 0.12f, size * 0.12f, card)
        val baseline = middle - (digits.ascent() + digits.descent()) / 2
        canvas.drawText(text, x + size / 2, baseline, digits)
        canvas.restore()
    }
}
