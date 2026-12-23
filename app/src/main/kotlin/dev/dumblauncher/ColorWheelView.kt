package dev.dumblauncher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** Around the wheel is the colour, outwards is how strong it is. */
class ColorWheelView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var onPick: (hue: Float, strength: Float) -> Unit = { _, _ -> }

    private val density = resources.displayMetrics.density
    private val margin = 16 * density
    private val colors = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3 * density
    }
    private var hue = 0f
    private var strength = 0f

    fun show(hue: Float, strength: Float, ringColor: Int) {
        this.hue = hue
        this.strength = strength
        ring.color = ringColor
        invalidate()
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val size = min(MeasureSpec.getSize(widthSpec), (280 * density).toInt())
        setMeasuredDimension(size, size)
    }

    private val radius get() = width / 2f - margin

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) {
        if (radius <= 0) return
        colors.shader = SweepGradient(w / 2f, h / 2f, IntArray(13) { hsv(it * 30f, 0.85f, 1f) }, null)
        fade.shader = RadialGradient(w / 2f, h / 2f, radius, Color.WHITE, 0x00FFFFFF, Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        val center = width / 2f
        canvas.drawCircle(center, center, radius, colors)
        canvas.drawCircle(center, center, radius, fade)
        val angle = Math.toRadians(hue.toDouble())
        val x = center + (cos(angle) * strength * radius).toFloat()
        val y = center + (sin(angle) * strength * radius).toFloat()
        knob.color = hsv(hue, strength, 1f)
        canvas.drawCircle(x, y, 13 * density, knob)
        canvas.drawCircle(x, y, 13 * density, ring)
    }

    @SuppressLint("ClickableViewAccessibility") // The named moods do the same without the wheel.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_CANCEL) return true
        parent.requestDisallowInterceptTouchEvent(true)
        val dx = event.x - width / 2f
        val dy = event.y - height / 2f
        val angle = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat().mod(360f)
        val out = (hypot(dx, dy) / radius).coerceAtMost(1f)
        // The middle is a target of its own, so plain is easy to get back to.
        onPick(angle, if (out < 0.1f) 0f else out)
        return true
    }
}
