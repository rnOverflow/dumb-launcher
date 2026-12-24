package dev.dumblauncher

import android.text.format.DateFormat
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

fun mondayOf(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/** A week, Monday to Sunday: habits kept, time focused, work finished, and the user's own line about it. */
class ReviewBlock(private val activity: MainActivity, private val settings: Settings, parent: ViewGroup) {
    val view: View = activity.layoutInflater.build(R.layout.block_review, parent)
    private val line: EditText = view.findViewById(R.id.weekLine)
    private val next: View = view.findViewById(R.id.weekNext)
    private var monday = mondayOf(LocalDate.now())
    private var isLatest = true

    init {
        view.findViewById<View>(R.id.weekBack).setOnClickListener { move(-1) }
        next.setOnClickListener { move(1) }
        line.doAfterTextChanged { settings.setReview(monday, it.toString().trim()) }
    }

    private fun move(weeks: Long) {
        monday = monday.plusWeeks(weeks)
        isLatest = monday == mondayOf(LocalDate.now())
        refresh()
    }

    fun refresh() {
        val today = LocalDate.now()
        if (isLatest) monday = mondayOf(today) // A new week may have begun.
        val days = (0L..6L).map { monday.plusDays(it) }
        val format = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "dMMM"))
        view.findViewById<TextView>(R.id.weekName).text =
            if (isLatest) activity.getString(R.string.this_week) else "${monday.format(format)} – ${days.last().format(format)}"
        next.visibility = if (isLatest) View.INVISIBLE else View.VISIBLE

        view.findViewById<TextView>(R.id.weekFocus).text = minutesText(days.sumOf(settings::focusOn))
        view.findViewById<TextView>(R.id.weekWork).text = "${days.sumOf(settings::finishedOn)}"

        val list = view.findViewById<LinearLayout>(R.id.weekHabits)
        list.removeAllViews()
        val passed = days.count { it <= today }
        for (habit in settings.habits) {
            val done = settings.daysDone(habit.id)
            val kept = days.map { it.toEpochDay() in done }
            val row = activity.layoutInflater.build(R.layout.review_habit, list)
            row.findViewById<TextView>(R.id.reviewName).text = habit.name
            row.findViewById<DotsView>(R.id.reviewDots).show(1, kept)
            row.findViewById<TextView>(R.id.reviewCount).text = activity.getString(R.string.kept_of, kept.count { it }, passed)
            list.addView(row)
        }
        val saved = settings.reviewOf(monday)
        if (line.text.trim().toString() != saved) line.setText(saved)
    }
}
