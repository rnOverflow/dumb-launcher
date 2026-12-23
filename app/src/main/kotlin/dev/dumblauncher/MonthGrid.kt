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
        val slot = layoutInflater.build(R.layout.calendar_day, week)
        val day = slot.findViewById<TextView>(R.id.dayNumber)
        if (isWide) { // Lower rows, so a whole month fits.
            slot.layoutParams.height = dp(31)
            day.layoutParams.height = dp(30)
            day.layoutParams.width = dp(30)
        }
        week.addView(slot)
        return day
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
