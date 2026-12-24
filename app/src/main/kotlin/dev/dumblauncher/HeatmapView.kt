package dev.dumblauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/** A GitHub-style grid: one column per week, one square per day, stronger shade for more done. */
class HeatmapView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val gap = 3 * density
    private val labelHeight = 20 * density
    private val square = Paint(Paint.ANTI_ALIAS_FLAG)
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.soft)
        textSize = 11 * density
    }
    private var shadeOf: (Long) -> Int = { 0 }
    private var color = 0

    fun show(color: Int, shadeOf: (Long) -> Int) {
        this.color = color
        this.shadeOf = shadeOf
        invalidate()
    }

    private fun weeks(width: Int) = ((width + gap) / (15 * density)).toInt().coerceAtLeast(1)

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val width = MeasureSpec.getSize(widthSpec)
        val pitch = (width + gap) / weeks(width)
        setMeasuredDimension(width, (labelHeight + 7 * pitch - gap).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val weeks = weeks(width)
        val pitch = (width + gap) / weeks
        val size = pitch - gap
        val today = LocalDate.now()
        val start = gridStart(today, weeks, WeekFields.of(Locale.getDefault()).firstDayOfWeek)
        var labelEnd = 0f
        for (week in 0 until weeks) {
            val x = week * pitch
            val firstOfMonth = (0L..6L).map { start.plusDays(week * 7L + it) }.firstOrNull { it.dayOfMonth == 1 }
            if (firstOfMonth != null && x >= labelEnd) {
                val name = firstOfMonth.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                if (x + label.measureText(name) <= width) canvas.drawText(name, x, 11 * density, label)
                labelEnd = x + label.measureText(name) + 4 * density
            }
            for (day in 0 until 7) {
                val date = start.plusDays(week * 7L + day)
                if (date > today) break
                val shade = shadeOf(date.toEpochDay())
                square.color = if (shade == 0) context.getColor(R.color.empty) else color
                if (shade > 0) square.alpha = intArrayOf(0, 80, 135, 195, 255)[shade]
                val y = labelHeight + day * pitch
                canvas.drawRoundRect(x, y, x + size, y + size, 2.5f * density, 2.5f * density, square)
            }
        }
    }
}
