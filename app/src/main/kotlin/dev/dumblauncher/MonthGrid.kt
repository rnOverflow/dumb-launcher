package dev.dumblauncher

import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/** Fills [into] with one month, letting [style] dress each day of it. */
fun MainActivity.showMonth(into: LinearLayout, month: YearMonth, style: (TextView, LocalDate) -> Unit) {
    fun newWeek() = LinearLayout(this).also {
        into.addView(it, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }
    // Each day is centred in its share of the row, so its circle stays round.
    fun newDay(week: LinearLayout): TextView {
        val slot = layoutInflater.inflate(R.layout.calendar_day, week, false)
        week.addView(slot)
        return slot.findViewById(R.id.dayNumber)
    }

    val firstDay = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    into.removeAllViews()
    val names = newWeek()
    for (i in 0L..6L) {
        newDay(names).text = firstDay.plus(i).getDisplayName(TextStyle.NARROW, Locale.getDefault())
    }
    var date = gridStart(month.atDay(1), 1, firstDay)
    while (date <= month.atEndOfMonth()) {
        val week = newWeek()
        repeat(7) {
            val cell = newDay(week)
            if (YearMonth.from(date) == month) {
                cell.text = String.format(Locale.getDefault(), "%d", date.dayOfMonth)
                style(cell, date)
            }
            date = date.plusDays(1)
        }
    }
}
