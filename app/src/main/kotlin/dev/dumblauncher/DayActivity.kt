package dev.dumblauncher

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.format.DateFormat
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One day from waking up to logging off: how much of it was used, what got done, and where the phone time went. */
class DayActivity : PlainActivity(R.layout.day) {
    private var days: List<DayLog> = emptyList()
    private var index = 0
    private val list by lazy { findViewById<LinearLayout>(R.id.dayLists) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        findViewById<View>(R.id.dayDone).setOnClickListener { finish() }
        findViewById<View>(R.id.dayBack).setOnClickListener { index--; show() }
        findViewById<View>(R.id.dayNext).setOnClickListener { index++; show() }
        findViewById<View>(R.id.dayLogOff).setOnClickListener { askToLogOff { load() } }
        findViewById<TextView>(R.id.dayQuote).typeface = Typeface.create("serif", Typeface.ITALIC)
        findViewById<View>(R.id.dayAllow).setOnClickListener {
            try {
                startActivity(Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS))
            } catch (e: ActivityNotFoundException) {
                startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
            }
        }
    }

    override fun onStart() {
        super.onStart()
        app.days.endIfOver()
        load()
    }

    private fun load() {
        days = settings.days() + listOfNotNull(settings.today)
        index = days.lastIndex
        show()
    }

    private fun show() {
        val log = days.getOrNull(index)
        findViewById<View>(R.id.dayNone).visibility = if (log == null) View.VISIBLE else View.GONE
        findViewById<View>(R.id.dayContent).visibility = if (log == null) View.GONE else View.VISIBLE
        if (log == null) return
        fill(log)
        app.background.execute {
            val known = app.days.saveApps(log)
            runOnUiThread {
                if (known != log && days.getOrNull(index) == log) {
                    if (!known.isRunning) days = days.map { if (it == log) known else it }
                    fill(known)
                }
            }
        }
    }

    private fun fill(log: DayLog) {
        fun text(id: Int, text: String) = findViewById<TextView>(id).apply { this.text = text }
        fun visible(id: Int, shown: Boolean, otherwise: Int = View.GONE) {
            findViewById<View>(id).visibility = if (shown) View.VISIBLE else otherwise
        }
        val now = System.currentTimeMillis()
        val length = (log.length(now) / 60_000).toInt()
        val date = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMM"))
        text(
            R.id.dayName,
            if (log.isRunning) getString(R.string.your_day_so_far)
            else Instant.ofEpochMilli(log.start).atZone(ZoneId.systemDefault()).format(date),
        )
        visible(R.id.dayBack, index > 0, View.INVISIBLE)
        visible(R.id.dayNext, index < days.lastIndex, View.INVISIBLE)
        text(R.id.dayPercent, getString(R.string.battery, log.percent(now)))
        findViewById<DayBarView>(R.id.dayLine).percent = log.percent(now)
        text(
            R.id.daySpan,
            if (log.isRunning) getString(R.string.up_since, clockTime(log.start), minutesText(length))
            else getString(R.string.up_from_to, clockTime(log.start), clockTime(log.end), minutesText(length)),
        )
        text(R.id.dayPhone, log.phone?.let(::minutesText) ?: "–")
        text(R.id.dayFocus, minutesText(log.focused))
        text(R.id.dayQuote, getString(R.string.quoted, log.quote))
        visible(R.id.dayQuote, log.quote.isNotEmpty())
        visible(R.id.dayLogOff, log.isRunning)
        val blocked = log.phone == null && !app.days.canSeeApps
        visible(R.id.dayAllow, blocked)
        visible(R.id.dayAllowHint, blocked)

        list.removeAllViews()
        heading(R.string.what_you_did)
        for (name in log.todos) row(name, getString(R.string.kind_todo))
        for (name in log.habits) row(name, getString(R.string.kind_habit))
        if (log.todos.isEmpty() && log.habits.isEmpty()) row(getString(R.string.nothing_ticked), "")
        if (log.phone == null) return
        heading(R.string.top_apps)
        for (app in log.apps) {
            row(app.name, minutesText(app.minutes))
            val bar = layoutInflater.inflate(R.layout.day_app_bar, list, false) as DayBarView
            bar.percent = app.minutes * 100 / log.apps.first().minutes
            list.addView(bar)
        }
        if (log.apps.isEmpty()) row(getString(R.string.no_apps), "")
    }

    private fun heading(text: Int) {
        val view = layoutInflater.build(R.layout.option_heading, list) as TextView
        view.setText(text)
        list.addView(view)
    }

    private fun row(name: String, value: String) {
        val view = layoutInflater.build(R.layout.day_row, list)
        view.findViewById<TextView>(R.id.dayRowName).text = name
        view.findViewById<TextView>(R.id.dayRowValue).text = value
        list.addView(view)
    }
}

/** Asks first: a day can't be picked up again. */
fun android.app.Activity.askToLogOff(then: () -> Unit) {
    AlertDialog.Builder(this)
        .setMessage(R.string.log_off_question)
        .setPositiveButton(R.string.log_off_yes) { _, _ ->
            (application as LauncherApplication).days.logOff()
            then()
        }
        .setNegativeButton(R.string.cancel, null)
        .show()
}
