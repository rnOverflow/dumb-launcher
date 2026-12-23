package dev.dumblauncher

import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.time.LocalDate
import kotlin.math.abs

/** Days left until things that matter, soonest first. Tap one to change it. */
class CountdownBlock(private val activity: MainActivity, private val settings: Settings, private val id: String, parent: ViewGroup) {
    val view: View = activity.layoutInflater.build(R.layout.block_countdown, parent)
    private val list: LinearLayout = view.findViewById(R.id.countdowns)

    init {
        view.findViewById<EditText>(R.id.addCountdown).onSubmit { name ->
            activity.askDate(LocalDate.now()) { date ->
                val item = Item(newId(), name)
                settings.setDue(item.id, date.toEpochDay())
                settings.setCountdowns(id, settings.countdownsOf(id) + item)
                refresh()
            }
        }
    }

    fun refresh() {
        val today = LocalDate.now().toEpochDay()
        list.removeAllViews()
        // Coming ones first; what has passed goes to the end.
        val sorted = settings.countdownsOf(id).sortedBy { item ->
            val left = settings.dueOf(item.id)!! - today
            if (left < 0) Int.MAX_VALUE - left else left
        }
        for (item in sorted) {
            val left = (settings.dueOf(item.id)!! - today).toInt()
            val row = activity.layoutInflater.build(R.layout.countdown_row, list)
            row.findViewById<TextView>(R.id.countdownName).text = item.name
            row.findViewById<TextView>(R.id.countdownDate).text = activity.dayName(LocalDate.ofEpochDay(today + left))
            row.findViewById<TextView>(R.id.countdownDays).text = String.format("%d", abs(left))
            row.findViewById<TextView>(R.id.countdownUnit).text =
                activity.resources.getQuantityString(if (left < 0) R.plurals.days_ago else R.plurals.days_left, abs(left))
            row.setOnClickListener { showMenu(item, LocalDate.ofEpochDay(today + left)) }
            list.addView(row)
        }
    }

    private fun showMenu(item: Item, date: LocalDate) = activity.menu(
        item.name,
        R.string.set_date to {
            activity.askDate(date) {
                settings.setDue(item.id, it.toEpochDay())
                refresh()
            }
        },
        R.string.delete to {
            settings.setCountdowns(id, settings.countdownsOf(id) - item)
            settings.setDue(item.id, null)
            refresh()
        },
    )
}
