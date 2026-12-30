package dev.dumblauncher

import android.graphics.Typeface
import android.os.Bundle
import android.text.format.DateFormat
import android.view.View
import android.widget.EditText
import android.widget.TextClock
import android.widget.TextView
import java.time.LocalTime
import java.util.Locale

private const val STEP = 5 * 60_000L
private const val SNOOZE = 60 * 60_000L

/** Asks over the lock screen whether the user is up, then from when, starts their day, and asks for its main goal. */
class WakeActivity : PlainActivity(R.layout.wake) {
    private val question by lazy { findViewById<TextView>(R.id.wakeQuestion) }
    private val goal by lazy { findViewById<EditText>(R.id.wakeGoal) }
    private val yes by lazy { findViewById<TextView>(R.id.wakeYes) }
    private val earlier by lazy { findViewById<View>(R.id.wakeEarlier) }
    private val no by lazy { findViewById<TextView>(R.id.wakeNotYet) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val format = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM")
        findViewById<TextClock>(R.id.wakeDate).apply {
            format12Hour = format
            format24Hour = format
        }
    }

    override fun onStart() {
        super.onStart()
        app.days.endIfOver()
        if (settings.today != null && settings.sleptAt == 0L) return finish() // Logged on already.
        app.quotes.startDay()
        findViewById<TextView>(R.id.wakeQuote).apply {
            typeface = Typeface.create("serif", Typeface.ITALIC) // As on the lock screen.
            text = getString(R.string.quoted, app.quotes.current)
        }
        ask()
    }

    private fun ask() {
        question.setText(DayPart.at(LocalTime.now().hour).greeting)
        yes.setText(R.string.log_on)
        yes.setOnClickListener { confirm(System.currentTimeMillis()) }
        earlier.visibility = View.INVISIBLE
        no.setText(if (settings.sleptAt == 0L) R.string.not_yet else R.string.my_day_isnt_over)
        no.setOnClickListener {
            settings.sleptAt = 0
            settings.snoozedUntil = System.currentTimeMillis() + SNOOZE
            finish()
        }
    }

    private fun confirm(at: Long) {
        val sleptAt = settings.sleptAt
        question.text = getString(R.string.up_since_question, clockTime(at)) +
            if (sleptAt == 0L) "" else "\n" + getString(R.string.yesterday_ends, clockTime(sleptAt))
        yes.setText(R.string.start_my_day)
        yes.setOnClickListener {
            app.days.logOn(at)
            if (settings.shows(HomeExtra.GOAL)) askGoal() else finish()
        }
        val earliest = if (sleptAt != 0L) sleptAt else settings.days().lastOrNull()?.end ?: 0
        earlier.visibility = View.VISIBLE
        earlier.setOnClickListener { confirm(maxOf(at - STEP, earliest)) }
    }

    private fun askGoal() {
        question.setText(R.string.goal_question)
        goal.visibility = View.VISIBLE
        goal.onSubmit(::setGoal)
        yes.setText(R.string.set_goal)
        yes.setOnClickListener { setGoal(goal.text.toString()) }
        earlier.visibility = View.GONE
        no.setText(R.string.skip)
        no.setOnClickListener { finish() }
        goal.requestFocus()
    }

    private fun setGoal(text: String) {
        settings.updateToday { it.withGoal(text) }
        finish()
    }
}
