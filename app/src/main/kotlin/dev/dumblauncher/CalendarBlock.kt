package dev.dumblauncher

import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.DialogInterface
import android.content.Intent
import android.provider.CalendarContract
import android.text.SpannableStringBuilder
import android.text.format.DateFormat
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * A month with a dot under every day that has work, and the chosen day's work below it: events from the phone's
 * calendars (once allowed) and to-dos. New ones of either kind are added right here.
 */
class CalendarBlock(private val activity: MainActivity, private val settings: Settings, parent: ViewGroup) {
    val view: View = activity.layoutInflater.build(R.layout.block_calendar, parent)
    private val add: EditText = view.findViewById(R.id.addForDay)
    private val asEvent: TextView = view.findViewById(R.id.addAsEvent)
    private val asTodo: TextView = view.findViewById(R.id.addAsTodo)
    private val link: TextView = view.findViewById(R.id.calendarLink)
    private val phone = PhoneCalendar(activity)
    private val background = (activity.application as LauncherApplication).background

    private var day = LocalDate.now()
    private var month = YearMonth.now()
    private var events: List<Event> = emptyList()
    private var calendars: List<CalendarInfo>? = null

    /** Null until the calendars are read, or if there are none to add to. */
    private val target get() = pickCalendar(calendars.orEmpty(), settings.calendar)

    init {
        view.findViewById<LinearLayout>(R.id.calendarPanes).splitWhenWide(activity.isWide, stretch = false)
        view.findViewById<View>(R.id.dayDivider).visibility = if (activity.isWide) View.GONE else View.VISIBLE
        view.findViewById<View>(R.id.monthBack).setOnClickListener { month = month.minusMonths(1); refresh() }
        view.findViewById<View>(R.id.monthNext).setOnClickListener { month = month.plusMonths(1); refresh() }
        asEvent.setOnClickListener { settings.addEvents = true; show() }
        asTodo.setOnClickListener { settings.addEvents = false; show() }
        add.onSubmit { typed ->
            val calendar = target
            if (settings.addEvents && calendar != null) askTime(calendar, typed) else addTodo(typed)
        }
    }

    fun refresh() {
        show()
        if (!phone.isAllowed) return
        val wanted = month
        background.execute {
            val found = phone.events(wanted.atDay(1), wanted.atEndOfMonth())
            val writable = phone.writable()
            activity.runOnUiThread {
                if (wanted == month && (found != events || writable != calendars)) {
                    events = found
                    calendars = writable
                    show()
                }
            }
        }
    }

    private fun show() {
        val today = LocalDate.now()
        val finished = settings.todosDone
        val todos = settings.todos
        val busy = todos.filter { it.id !in finished }.mapNotNull { settings.dueOf(it.id) }.toSet() +
            events.flatMap { it.firstDay..it.lastDay }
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
            cell.setOnClickListener { day = date; show() }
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
        for (event in eventsOn(day.toEpochDay(), events)) list.addView(eventRow(event, list))
        val work = todos.filter { settings.dueOf(it.id) == day.toEpochDay() }.sortedBy { it.id in finished }
        for (todo in work) list.addView(activity.todoPage.row(todo, list, showDate = false))
        view.findViewById<View>(R.id.noWork).visibility = if (list.childCount == 0) View.VISIBLE else View.GONE
        showAdding()
    }

    private fun showAdding() {
        val calendar = target
        val events = settings.addEvents && calendar != null
        add.hint = activity.getString(if (events) R.string.add_event_for else R.string.add_for_day, activity.dayName(day))
        view.findViewById<View>(R.id.addKinds).visibility = if (calendar == null) View.GONE else View.VISIBLE
        for ((choice, picked) in listOf(asEvent to events, asTodo to !events)) {
            choice.isSelected = picked
            choice.setTextColor(tint(if (picked) R.color.accent else R.color.soft))
        }
        link.visibility = View.VISIBLE
        when {
            !phone.isAllowed -> {
                link.setText(R.string.connect_calendar)
                link.setOnClickListener { activity.askForCalendar() }
            }
            calendars?.isEmpty() == true -> {
                link.setText(R.string.no_calendars)
                link.setOnClickListener { open(Intent(android.provider.Settings.ACTION_SYNC_SETTINGS)) }
            }
            events && calendars!!.size > 1 -> {
                link.text = activity.getString(R.string.saves_to, calendar!!.name)
                link.setOnClickListener { chooseCalendar() }
            }
            else -> link.visibility = View.GONE
        }
    }

    /** Tap to see or change it in the calendar app. */
    private fun eventRow(event: Event, list: ViewGroup): View {
        val row = activity.layoutInflater.build(R.layout.todo_row, list) as TextView
        val title = event.title.ifBlank { activity.getString(R.string.no_title) }
        val time = timeText(event)
        row.text = SpannableStringBuilder("$title\n$time").apply {
            setSpan(RelativeSizeSpan(0.68f), title.length + 1, length, 0)
            setSpan(ForegroundColorSpan(tint(R.color.soft)), title.length + 1, length, 0)
        }
        // A small dot in the calendar's own colour, as wide as a to-do's circle so the text lines up.
        val dot = activity.circle(event.color or 0xFF000000.toInt(), true, 10)
        row.setCompoundDrawablesRelative(
            android.graphics.drawable.InsetDrawable(dot, activity.dp(6)).apply { setBounds(0, 0, activity.dp(22), activity.dp(22)) },
            null, null, null,
        )
        row.setOnClickListener {
            open(
                Intent(Intent.ACTION_VIEW, PhoneCalendar.uriOf(event))
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.start)
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end),
            )
        }
        return row
    }

    private fun timeText(event: Event): String {
        if (event.allDay) return activity.getString(R.string.all_day)
        val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), if (DateFormat.is24HourFormat(activity)) "Hm" else "hm")
        val format = DateTimeFormatter.ofPattern(pattern)
        // An event that runs past midnight only shows the end that falls on this day.
        val startsToday = event.firstDay == day.toEpochDay()
        val endsToday = event.lastDay == day.toEpochDay()
        val start = timeOf(event.start).format(format)
        val end = timeOf(event.end).format(format)
        return when {
            startsToday && endsToday && event.start != event.end -> "$start – $end"
            startsToday -> start
            endsToday -> activity.getString(R.string.until, end)
            else -> activity.getString(R.string.all_day)
        }
    }

    // --- Adding ---

    private fun addTodo(name: String) {
        val todo = Item(newId(), name)
        settings.todos += todo
        settings.setDue(todo.id, day.toEpochDay())
        activity.todoPage.refresh()
    }

    private fun askTime(calendar: CalendarInfo, title: String) {
        val date = day
        fun save(time: LocalTime?) = background.execute {
            val worked = phone.add(calendar.id, title, date, time)
            activity.runOnUiThread {
                if (!worked) Toast.makeText(activity, R.string.not_added, Toast.LENGTH_SHORT).show()
                activity.refreshPages()
            }
        }
        val next = LocalTime.now().plusHours(1).hour
        val dialog = TimePickerDialog(
            activity, { _, hour, minute -> save(LocalTime.of(hour, minute)) }, next, 0, DateFormat.is24HourFormat(activity),
        )
        dialog.setButton(DialogInterface.BUTTON_NEUTRAL, activity.getString(R.string.all_day)) { _, _ -> save(null) }
        dialog.setOnCancelListener { add.setText(title) } // Changed their mind: keep what was typed.
        dialog.show()
    }

    private fun chooseCalendar() {
        val choices = calendars.orEmpty()
        android.app.AlertDialog.Builder(activity)
            .setTitle(R.string.save_events_to)
            .setItems(choices.map { if (it.name == it.account) it.name else "${it.name}  ·  ${it.account}" }.toTypedArray()) { _, i ->
                settings.calendar = choices[i].id
                activity.refreshPages()
            }
            .show()
    }

    private fun open(intent: Intent) = try {
        activity.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(activity, R.string.cannot_open, Toast.LENGTH_SHORT).show()
    }
}
