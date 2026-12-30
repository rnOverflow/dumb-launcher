package dev.dumblauncher

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.text.format.DateFormat
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private const val DAY_MINUTES = 24 * 60

/** Days are drawn, and averaged, from 4 in the morning: hardly anyone gets up or goes to bed around then. */
private const val TOP = 4 * 60

fun DayLog.date(zone: ZoneId): LocalDate = Instant.ofEpochMilli(start).atZone(zone).toLocalDate()

/** Minutes from 4 in the morning until this day began. */
private fun DayLog.startMinute(zone: ZoneId): Int =
    (Instant.ofEpochMilli(start).atZone(zone).toLocalTime().toSecondOfDay() / 60 - TOP).mod(DAY_MINUTES)

/** Averages of some days: the minute of the day they began, and their length and app time in minutes. */
data class DaysSummary(val woke: Int?, val length: Int?, val inApps: Int?, val goalsDone: Int, val goals: Int)

/** Days that began on the same date count as one. A running day has no length yet, so it is left out. */
fun summarize(logs: List<DayLog>, zone: ZoneId): DaysSummary {
    val dates = logs.filter { !it.isRunning }.sortedBy { it.start }.groupBy { it.date(zone) }.values
    val timed = dates.filter { date -> date.all { it.phone != null } }
    fun List<Int>.average() = if (isEmpty()) null else sum() / size
    return DaysSummary(
        dates.map { it.first().startMinute(zone) }.average()?.let { (it + TOP) % DAY_MINUTES },
        dates.map { date -> date.sumOf { (it.length(0) / 60_000).toInt() } }.average(),
        timed.map { date -> date.sumOf { it.phone!! } }.average(),
        dates.flatten().count { it.isGoalDone },
        dates.flatten().count { it.goal.isNotEmpty() },
    )
}

/** The user's days in a week or a month: when they were up, and how long they spent in apps. */
class DaysBlock(private val activity: MainActivity, private val settings: Settings, parent: ViewGroup) {
    val view: View = activity.layoutInflater.build(R.layout.block_days, parent)
    private val chart: DaysChart = view.findViewById(R.id.daysChart)
    private val next: View = view.findViewById(R.id.daysNext)
    private var isMonth = false
    private var back = 0L

    init {
        view.findViewById<View>(R.id.daysBack).setOnClickListener { back++; refresh() }
        next.setOnClickListener { back--; refresh() }
        for ((id, month) in listOf(R.id.daysWeek to false, R.id.daysMonth to true)) {
            view.findViewById<View>(id).setOnClickListener { isMonth = month; back = 0; refresh() }
        }
    }

    fun refresh() {
        val today = LocalDate.now()
        val first = if (isMonth) today.withDayOfMonth(1).minusMonths(back) else mondayOf(today).minusWeeks(back)
        val last = if (isMonth) first.plusMonths(1).minusDays(1) else first.plusDays(6)
        val zone = ZoneId.systemDefault()
        val logs = (settings.days() + listOfNotNull(settings.today)).filter { it.date(zone) in first..last }
        fun text(id: Int, text: String) = view.findViewById<TextView>(id).apply { this.text = text }
        fun format(skeleton: String) =
            DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton))

        text(
            R.id.daysName,
            when {
                isMonth -> first.format(format("MMMMyyyy"))
                back == 0L -> activity.getString(R.string.this_week)
                else -> "${first.format(format("dMMM"))} – ${last.format(format("dMMM"))}"
            },
        )
        next.visibility = if (back == 0L) View.INVISIBLE else View.VISIBLE
        for ((id, isPicked) in listOf(R.id.daysWeek to !isMonth, R.id.daysMonth to isMonth)) {
            view.findViewById<TextView>(id).setTextColor(tint(if (isPicked) R.color.light else R.color.soft))
        }

        chart.show(first, last.dayOfMonth.takeIf { isMonth } ?: 7, logs) { date ->
            val log = logs.lastOrNull { it.date(zone) == date } ?: return@show
            activity.startActivity(Intent(activity, DayActivity::class.java).putExtra(SHOW_DAY, log.start))
        }

        val summary = summarize(logs, zone)
        val none = "–"
        text(R.id.daysWoke, summary.woke?.let { woke ->
            val time = today.atTime(LocalTime.ofSecondOfDay(woke * 60L)).atZone(zone).toInstant().toEpochMilli()
            activity.clockTime(time)
        } ?: none)
        text(R.id.daysLength, summary.length?.let(::minutesText) ?: none)
        text(R.id.daysApps, summary.inApps?.let(::minutesText) ?: none)
        text(R.id.daysGoals, activity.getString(R.string.goals_done, summary.goalsDone, summary.goals)).visibility =
            if (summary.goals == 0) View.GONE else View.VISIBLE
    }
}

/** A column for each date: a bar from getting up to logging off, and below it one for the time in apps. */
class DaysChart(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11 * resources.displayMetrics.scaledDensity
        typeface = lettering
    }
    private val upHeight = 180 * density
    private val appsHeight = 48 * density
    private val gap = 16 * density
    private val lettersHeight = 24 * density
    private val hours = listOf(6, 12, 18, 0).map { hour ->
        val format = DateFormat.getBestDateTimePattern(Locale.getDefault(), if (DateFormat.is24HourFormat(context)) "H" else "ha")
        (hour * 60 - TOP).mod(DAY_MINUTES) to LocalTime.of(hour, 0).format(DateTimeFormatter.ofPattern(format))
    }
    private val appsName = context.getString(R.string.chart_apps)
    private val left = (hours.map { it.second } + appsName).maxOf(label::measureText) + 10 * density

    private var first = LocalDate.now()
    private var count = 7
    private var logs: List<DayLog> = emptyList()
    private var touchX = 0f

    fun show(first: LocalDate, count: Int, logs: List<DayLog>, onPick: (LocalDate) -> Unit) {
        this.first = first
        this.count = count
        this.logs = logs
        setOnClickListener {
            val column = ((touchX - left) / ((width - left) / count)).toInt()
            if (touchX >= left && column < count) onPick(first.plusDays(column.toLong()))
        }
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        touchX = event.x
        return super.onTouchEvent(event)
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) =
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), (upHeight + gap + appsHeight + lettersHeight).toInt())

    override fun onDraw(canvas: Canvas) {
        val pitch = (width - left) / count
        val bar = minOf(pitch * 0.6f, 14 * density)
        fun y(minute: Int) = minute.coerceAtMost(DAY_MINUTES) * upHeight / DAY_MINUTES
        fun column(date: LocalDate) = left + (date.toEpochDay() - first.toEpochDay() + 0.5f) * pitch

        label.color = tint(R.color.soft)
        label.textAlign = Paint.Align.LEFT
        paint.color = tint(R.color.line)
        paint.strokeWidth = density
        for ((minute, name) in hours) {
            canvas.drawLine(left, y(minute), width.toFloat(), y(minute), paint)
            canvas.drawText(name, 0f, y(minute) - (label.ascent() + label.descent()) / 2, label)
        }

        canvas.drawText(appsName, 0f, upHeight + gap + appsHeight, label)

        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val floor = upHeight + gap + appsHeight
        val dates = logs.groupBy { it.date(zone) }
        val most = dates.values.maxOfOrNull { date -> date.sumOf { it.phone ?: 0 } } ?: 0
        for ((date, itsLogs) in dates) {
            val x = column(date)
            paint.color = tint(R.color.accent)
            for (log in itsLogs) {
                val from = log.startMinute(zone)
                val top = y(from)
                val bottom = maxOf(y(from + (log.length(now) / 60_000).toInt()), top + bar / 2)
                canvas.drawRoundRect(x - bar / 2, top, x + bar / 2, bottom, bar / 2, bar / 2, paint)
            }
            val inApps = itsLogs.sumOf { it.phone ?: 0 }
            if (inApps == 0) continue
            paint.color = tint(R.color.soft)
            val height = maxOf(inApps * appsHeight / most, 2 * density)
            canvas.drawRoundRect(x - bar / 2, floor - height, x + bar / 2, floor, 2 * density, 2 * density, paint)
        }

        label.textAlign = Paint.Align.CENTER
        val today = LocalDate.now()
        for (i in 0 until count) {
            if (count > 7 && i % 7 != 0) continue
            val date = first.plusDays(i.toLong())
            label.color = tint(if (date == today) R.color.light else R.color.soft)
            val name = if (count > 7) "${i + 1}" else date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
            canvas.drawText(name, column(date), height - 6 * density, label)
        }
    }
}
