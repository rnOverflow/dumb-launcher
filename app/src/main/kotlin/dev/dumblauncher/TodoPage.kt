package dev.dumblauncher

import android.graphics.Paint
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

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
        for (todo in open + finished) {
            val isDone = todo.id in done
            val row = activity.layoutInflater.inflate(R.layout.todo_row, list, false) as TextView
            row.text = todo.name
            row.setTextColor(activity.getColor(if (isDone) R.color.soft else R.color.light))
            if (isDone) row.paintFlags = row.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            row.setCompoundDrawablesRelative(activity.circle(activity.getColor(R.color.light), isDone), null, null, null)
            row.contentDescription = activity.describe(todo.name, isDone)
            row.setOnClickListener {
                settings.toggleTodo(todo.id)
                refresh()
            }
            row.setOnLongClickListener { showMenu(todo); true }
            list.addView(row)
        }
        activity.refreshSummary()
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
        R.string.delete to {
            settings.deleteTodos(setOf(todo.id))
            refresh()
        },
    )
}
