package dev.dumblauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.roundToInt

/** How much of the day has passed, in percent. */
fun dayPercent(time: LocalTime): Int = time.toSecondOfDay() * 100 / (24 * 60 * 60)

/** Rows of small dots, filled or hollow: the battery, or the days of a habit. */
class DotsView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val pitch = 8 * density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = density * 0.8f }
    private var rows = 1
    private var dots: List<Boolean> = emptyList()

    fun show(rows: Int, dots: List<Boolean>) {
        if (rows == this.rows && dots == this.dots) return
        this.rows = rows
        this.dots = dots
        requestLayout()
        invalidate()
    }

    /** Fills column by column, like a bar. */
    fun showPercent(percent: Int) {
        val filled = (percent * 30 / 100f).roundToInt()
        show(3, List(30) { it / 10 + it % 10 * 3 < filled })
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) =
        setMeasuredDimension((dots.size / rows * pitch).toInt(), (rows * pitch).toInt())

    override fun onDraw(canvas: Canvas) {
        val columns = dots.size / rows
        dots.forEachIndexed { i, filled ->
            paint.style = if (filled) Paint.Style.FILL else Paint.Style.STROKE
            paint.color = tint(if (filled) R.color.accent else R.color.soft)
            canvas.drawCircle((i % columns + 0.5f) * pitch, (i / columns + 0.5f) * pitch, density * if (filled) 2.4f else 2f, paint)
        }
    }
}

/** The letters of the week, with today in a small box. */
class WeekView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 15 * resources.displayMetrics.scaledDensity
        typeface = lettering
    }

    override fun onDraw(canvas: Canvas) {
        val today = LocalDate.now().dayOfWeek
        val first = WeekFields.of(Locale.getDefault()).firstDayOfWeek
        val box = height.toFloat()
        // The first and last boxes touch the edges, in line with the text above and below.
        val step = (width - box) / 6
        for (i in 0..6) {
            val day = first.plus(i.toLong())
            val x = box / 2 + i * step
            if (day == today) {
                paint.color = tint(R.color.accent)
                canvas.drawRoundRect(x - box / 2, 0f, x + box / 2, box, 8 * density, 8 * density, paint)
            }
            paint.color = tint(if (day == today) R.color.black else R.color.soft)
            val baseline = box / 2 - (paint.ascent() + paint.descent()) / 2
            canvas.drawText(day.getDisplayName(TextStyle.NARROW, Locale.getDefault()), x, baseline, paint)
        }
    }
}

/** A line for the part of the day that has gone, and dots for what is left. */
class DayBarView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var percent = 0
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val end = width * percent / 100f
        val middle = height / 2f
        paint.color = tint(R.color.accent)
        canvas.drawRoundRect(0f, middle - density, end, middle + density, density, density, paint)
        paint.color = tint(R.color.soft)
        var x = end + 6 * density
        while (x < width) {
            canvas.drawCircle(x, middle, density * 0.8f, paint)
            x += 5 * density
        }
    }
}
