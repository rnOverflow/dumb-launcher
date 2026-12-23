package dev.dumblauncher

import android.app.DatePickerDialog
import android.content.DialogInterface
import android.graphics.Paint
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.time.LocalDate

class TodoPage(private val activity: MainActivity, private val settings: Settings, page: View) {
    private val list: LinearLayout = page.findViewById(R.id.todoList)
    private val count: TextView = page.findViewById(R.id.todoCount)
    private val clear: View = page.findViewById(R.id.clearDone)

    init {
        page.findViewById<EditText>(R.id.addTodo).onSubmit { settings.todos += Item(newId(), it); refresh() }
        clear.setOnClickListener {
            settings.deleteTodos(settings.todosDone)
            refresh()
        }
    }

    fun refresh() {
        val done = settings.todosDone
        val (finished, open) = settings.todos.partition { it.id in done }
        count.text = if (open.isEmpty()) activity.getString(R.string.all_clear)
        else activity.getString(R.string.left_to_do, open.size)
        clear.visibility = if (finished.isEmpty()) View.INVISIBLE else View.VISIBLE
        list.removeAllViews()
        for (todo in sortByDue(open, LocalDate.now().toEpochDay(), settings::dueOf) + finished) {
            list.addView(row(todo, list, showDate = true))
        }
        activity.refreshSummary()
        activity.refreshPages()
    }

    /** One to-do, also used by the calendar. Tap to tick it, hold for more. */
    fun row(todo: Item, parent: ViewGroup, showDate: Boolean): View {
        val isDone = todo.id in settings.todosDone
        val row = activity.layoutInflater.inflate(R.layout.todo_row, parent, false) as TextView
        val due = settings.dueOf(todo.id)?.let(LocalDate::ofEpochDay)
        row.text = if (due == null || !showDate) todo.name else SpannableStringBuilder(todo.name).apply {
            val late = due < LocalDate.now() && !isDone
            val label = activity.dayName(due) + if (late) "  ·  " + activity.getString(R.string.overdue) else ""
            append("\n$label")
            val from = todo.name.length + 1
            setSpan(RelativeSizeSpan(0.68f), from, length, 0)
            setSpan(ForegroundColorSpan(activity.getColor(if (late) R.color.rose else R.color.soft)), from, length, 0)
        }
        row.setTextColor(activity.getColor(if (isDone) R.color.soft else R.color.light))
        if (isDone) row.paintFlags = row.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        row.setCompoundDrawablesRelative(activity.circle(activity.getColor(R.color.light), isDone), null, null, null)
        row.contentDescription = activity.describe(todo.name, isDone)
        row.setOnClickListener {
            settings.toggleTodo(todo.id)
            refresh()
        }
        row.setOnLongClickListener { showMenu(todo); true }
        return row
    }

    private fun pickDate(todo: Item) {
        val start = settings.dueOf(todo.id)?.let(LocalDate::ofEpochDay) ?: LocalDate.now()
        val dialog = DatePickerDialog(activity, { _, year, month, day ->
            settings.setDue(todo.id, LocalDate.of(year, month + 1, day).toEpochDay())
            refresh()
        }, start.year, start.monthValue - 1, start.dayOfMonth)
        if (settings.dueOf(todo.id) != null) {
            dialog.setButton(DialogInterface.BUTTON_NEUTRAL, activity.getString(R.string.no_date)) { _, _ ->
                settings.setDue(todo.id, null)
                refresh()
            }
        }
        dialog.show()
    }

    private fun showMenu(todo: Item) = activity.menu(
        todo.name,
        R.string.edit to {
            activity.askName(R.string.edit, todo.name) { name ->
                if (name.isNotBlank()) {
                    settings.todos = settings.todos.map { if (it.id == todo.id) it.copy(name = name.trim()) else it }
                    refresh()
                }
            }
        },
        R.string.set_date to { pickDate(todo) },
        R.string.delete to {
            settings.deleteTodos(setOf(todo.id))
            refresh()
        },
    )
}
