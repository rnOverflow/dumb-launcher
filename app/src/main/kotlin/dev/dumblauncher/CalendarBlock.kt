package dev.dumblauncher

import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A month with a dot under every day that has work, and the chosen day's work below it. */
class CalendarBlock(private val activity: MainActivity, private val settings: Settings, parent: ViewGroup) {
    val view: View = activity.layoutInflater.build(R.layout.block_calendar, parent)
    private val add: EditText = view.findViewById(R.id.addForDay)
    private var day = LocalDate.now()
    private var month = YearMonth.now()

    init {
        view.findViewById<LinearLayout>(R.id.calendarPanes).splitWhenWide(activity.isWide, stretch = false)
        view.findViewById<View>(R.id.dayDivider).visibility = if (activity.isWide) View.GONE else View.VISIBLE
        view.findViewById<View>(R.id.monthBack).setOnClickListener { month = month.minusMonths(1); refresh() }
        view.findViewById<View>(R.id.monthNext).setOnClickListener { month = month.plusMonths(1); refresh() }
        add.onSubmit { typed ->
            val todo = Item(newId(), typed)
            settings.todos += todo
            settings.setDue(todo.id, day.toEpochDay())
            activity.todoPage.refresh()
        }
    }

    fun refresh() {
        val today = LocalDate.now()
        val finished = settings.todosDone
        val todos = settings.todos
        val busy = todos.filter { it.id !in finished }.mapNotNull { settings.dueOf(it.id) }.toSet()
        view.findViewById<TextView>(R.id.monthName).text =
            month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault()))

        activity.showMonth(view.findViewById(R.id.calendarDays), month) { cell, date ->
            val hasWork = date.toEpochDay() in busy
            val picked = date == day
            cell.setTextColor(
                tint(if (picked) R.color.black else if (date < today) R.color.soft else R.color.light),
            )
            if (picked) cell.background = activity.circle(tint(R.color.accent), true)
            else if (date == today) cell.background = activity.circle(tint(R.color.soft), false)
            if (hasWork) {
                val dot = activity.circle(tint(if (picked) R.color.black else R.color.accent), true, 4)
                cell.setCompoundDrawablesRelative(null, activity.space(4), null, dot)
                cell.setPadding(0, activity.dp(4), 0, activity.dp(4))
            }
            val name = activity.dayName(date)
            cell.contentDescription = if (hasWork) activity.getString(R.string.day_with_work, name) else name
            cell.isSelected = picked
            cell.setOnClickListener { day = date; refresh() }
        }

        view.findViewById<TextView>(R.id.dayTitle).text = activity.dayName(day)
        val habits = settings.habits
        view.findViewById<TextView>(R.id.dayHabits).apply {
            visibility = if (habits.isEmpty() || day > today) View.GONE else View.VISIBLE
            val done = habits.count { day.toEpochDay() in settings.daysDone(it.id) }
            text = activity.getString(R.string.summary_habits, done, habits.size)
        }
        val list = view.findViewById<LinearLayout>(R.id.dayWork)
        list.removeAllViews()
        val work = todos.filter { settings.dueOf(it.id) == day.toEpochDay() }.sortedBy { it.id in finished }
        for (todo in work) list.addView(activity.todoPage.row(todo, list, showDate = false))
        view.findViewById<View>(R.id.noWork).visibility = if (work.isEmpty()) View.VISIBLE else View.GONE
        add.hint = activity.getString(R.string.add_for_day, activity.dayName(day))
    }
}
