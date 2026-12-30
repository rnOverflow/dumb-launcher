package dev.dumblauncher

import android.graphics.Typeface
import android.os.Bundle
import android.text.format.DateFormat
import android.view.View
import android.widget.TextClock
import android.widget.TextView
import java.time.LocalTime
import java.util.Locale

private const val STEP = 5 * 60_000L
private const val SNOOZE = 60 * 60_000L

/** Asks over the lock screen whether the user is up, then from when, and starts their day. */
class WakeActivity : PlainActivity(R.layout.wake) {
    private val question by lazy { findViewById<TextView>(R.id.wakeQuestion) }
    private val yes by lazy { findViewById<TextView>(R.id.wakeYes) }
    private val earlier by lazy { findViewById<View>(R.id.wakeEarlier) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val format = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM")
        findViewById<TextClock>(R.id.wakeDate).apply {
            format12Hour = format
            format24Hour = format
        }
        findViewById<View>(R.id.wakeNotYet).setOnClickListener {
            settings.snoozedUntil = System.currentTimeMillis() + SNOOZE
            finish()
        }
    }

    override fun onStart() {
        super.onStart()
        app.days.endIfOver()
        if (settings.today != null) return finish() // Logged on somewhere else.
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
    }

    private fun confirm(at: Long) {
        question.text = getString(R.string.up_since_question, clockTime(at))
        yes.setText(R.string.start_my_day)
        yes.setOnClickListener {
            app.days.logOn(at)
            finish()
        }
        earlier.visibility = View.VISIBLE
        earlier.setOnClickListener { confirm(maxOf(at - STEP, settings.days().lastOrNull()?.end ?: 0)) }
    }
}
