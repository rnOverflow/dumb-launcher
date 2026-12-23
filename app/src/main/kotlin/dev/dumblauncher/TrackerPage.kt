package dev.dumblauncher

import android.app.AlertDialog
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

private val COLORS = listOf(R.color.light, R.color.sage, R.color.sky, R.color.lilac, R.color.rose, R.color.sand)

/** The habit list with its grids. */
class TrackerPage(
    private val activity: MainActivity,
    private val settings: Settings,
    page: View,
    private val onEdit: (Item) -> Unit,
) {
    private val list: LinearLayout = page.findViewById(R.id.habitList)
    private val count: TextView = page.findViewById(R.id.habitCount)

    init {
        page.findViewById<EditText>(R.id.addHabit).onSubmit { settings.habits += Item(newId(), it); refresh() }
    }

    fun refresh() {
        val today = LocalDate.now().toEpochDay()
        val habits = settings.habits
        val logs = habits.map { settings.daysDone(it.id) }
        count.text = if (habits.isEmpty()) activity.getString(R.string.no_habits)
        else activity.getString(R.string.done_today, logs.count { today in it }, habits.size)

        list.removeAllViews()
        // With one habit the overall grid would only repeat it.
        if (habits.size > 1) {
            val activeDays = logs.flatten().toSet()
            addCard(
                activity.getString(R.string.all_habits),
                activity.getString(R.string.active_days, activeDays.size, bestStreak(activeDays)),
                activity.getColor(R.color.light),
            ) { day -> shade(logs.count { day in it }, habits.size) }
        }
        habits.forEachIndexed { i, habit ->
            val done = logs[i]
            val color = habitColor(habit)
            val card = addCard(habit.name, streaks(done, today), color) { if (it in done) 4 else 0 }
            card.setBackgroundResource(R.drawable.press)
            card.setOnClickListener { onEdit(habit) }
            card.findViewById<ImageView>(R.id.check).apply {
                visibility = View.VISIBLE
                setImageDrawable(activity.circle(color, today in done))
                contentDescription = activity.describe(habit.name, today in done)
                setOnClickListener {
                    settings.toggleDay(habit.id, today)
                    refresh()
                }
            }
        }
        activity.refreshSummary()
    }

    private fun addCard(name: String, stats: String, color: Int, shadeOf: (Long) -> Int): View {
        val card = activity.layoutInflater.inflate(R.layout.habit_card, list, false)
        card.findViewById<TextView>(R.id.habitName).text = name
        card.findViewById<TextView>(R.id.habitStats).text = stats
        card.findViewById<HeatmapView>(R.id.heatmap).show(color, shadeOf)
        list.addView(card)
        return card
    }

    private fun streaks(done: Set<Long>, today: Long) =
        activity.getString(R.string.streaks, streak(done, today), bestStreak(done))

    private fun habitColor(habit: Item) = activity.getColor(COLORS[settings.colorOf(habit.id)])
}

/** One habit: rename it, recolour it, log or fix any past day, or delete it. */
class HabitEditor(
    private val activity: MainActivity,
    private val settings: Settings,
    private val page: View,
    private val onClose: () -> Unit,
) {
    private val name: EditText = page.findViewById(R.id.editName)
    private val colors: LinearLayout = page.findViewById(R.id.editColors)
    private val calendar: LinearLayout = page.findViewById(R.id.editCalendar)
    private lateinit var habit: Item
    private var month = YearMonth.now()

    init {
        page.findViewById<View>(R.id.editDone).setOnClickListener { onClose() }
        page.findViewById<View>(R.id.editDelete).setOnClickListener { confirmDelete() }
        page.findViewById<View>(R.id.monthBack).setOnClickListener { month = month.minusMonths(1); refresh() }
        page.findViewById<View>(R.id.monthNext).setOnClickListener { month = month.plusMonths(1); refresh() }
    }

    fun open(habit: Item) {
        this.habit = habit
        month = YearMonth.now()
        name.setText(habit.name)
        refresh()
    }

    /** Called whenever the editor closes, however it was closed. */
    fun saveName() {
        val typed = name.text.toString().trim()
        if (typed.isEmpty()) return
        settings.habits = settings.habits.map { if (it.id == habit.id) it.copy(name = typed) else it }
    }

    private fun refresh() {
        val today = LocalDate.now()
        val done = settings.daysDone(habit.id)
        val picked = settings.colorOf(habit.id)
        val color = activity.getColor(COLORS[picked])

        page.findViewById<TextView>(R.id.editStreak).text = streak(done, today.toEpochDay()).toString()
        page.findViewById<TextView>(R.id.editBest).text = bestStreak(done).toString()
        page.findViewById<TextView>(R.id.editTotal).text = done.size.toString()

        colors.removeAllViews()
        COLORS.forEachIndexed { i, id ->
            val swatch = ImageView(activity)
            val size = activity.dp(44)
            swatch.scaleType = ImageView.ScaleType.CENTER
            swatch.setImageDrawable(activity.circle(activity.getColor(id), i == picked))
            swatch.contentDescription = activity.resources.getStringArray(R.array.colors)[i]
            swatch.isSelected = i == picked
            swatch.setOnClickListener { settings.setColor(habit.id, i); refresh() }
            colors.addView(swatch, LinearLayout.LayoutParams(size, size))
        }

        page.findViewById<TextView>(R.id.monthName).text =
            month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault()))
        page.findViewById<View>(R.id.monthNext).visibility =
            if (month < YearMonth.from(today)) View.VISIBLE else View.INVISIBLE
        showCalendar(today, done, color)
    }

    private fun showCalendar(today: LocalDate, done: Set<Long>, color: Int) {
        val firstDay = WeekFields.of(Locale.getDefault()).firstDayOfWeek
        calendar.removeAllViews()
        val names = newWeek()
        for (i in 0L..6L) {
            newDay(names).text = firstDay.plus(i).getDisplayName(TextStyle.NARROW, Locale.getDefault())
        }
        var date = gridStart(month.atDay(1), 1, firstDay)
        while (date <= month.atEndOfMonth()) {
            val week = newWeek()
            repeat(7) {
                val day = date
                val cell = newDay(week)
                if (YearMonth.from(day) == month) {
                    val isDone = day.toEpochDay() in done
                    cell.text = String.format(Locale.getDefault(), "%d", day.dayOfMonth)
                    if (isDone) {
                        cell.background = activity.circle(color, true)
                        cell.setTextColor(activity.getColor(R.color.black))
                    } else if (day <= today) {
                        cell.setTextColor(activity.getColor(R.color.light))
                    } else {
                        cell.setTextColor(activity.getColor(R.color.line))
                    }
                    if (day <= today) {
                        val fullDate = day.format(DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault()))
                        cell.contentDescription = activity.describe(fullDate, isDone)
                        cell.setOnClickListener {
                            settings.toggleDay(habit.id, day.toEpochDay())
                            refresh()
                        }
                    }
                }
                date = date.plusDays(1)
            }
        }
    }

    private fun newWeek() = LinearLayout(activity).also {
        calendar.addView(it, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    /** A day, centred in its share of the row so its circle stays round. */
    private fun newDay(week: LinearLayout): TextView {
        val slot = activity.layoutInflater.inflate(R.layout.calendar_day, week, false)
        week.addView(slot)
        return slot.findViewById(R.id.dayNumber)
    }

    private fun confirmDelete() {
        AlertDialog.Builder(activity)
            .setTitle(habit.name)
            .setMessage(R.string.delete_habit)
            .setPositiveButton(R.string.delete) { _, _ ->
                settings.deleteHabit(habit.id)
                onClose()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
