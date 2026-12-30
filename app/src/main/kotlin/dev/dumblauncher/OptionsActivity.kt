package dev.dumblauncher

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.io.IOException
import java.time.LocalDate

/** What the user can do on the home page to open an app of their choice. */
enum class Gesture(val label: Int) {
    DOUBLE_TAP(R.string.double_tap),
    PINCH_IN(R.string.pinch_in),
    PINCH_OUT(R.string.pinch_out),
    CLOCK(R.string.tap_clock),
    DATE(R.string.tap_date),
}

/** What the home page can show besides the clock and the apps. It starts out calm. */
enum class HomeExtra(val label: Int, val isShownAtFirst: Boolean) {
    GOAL(R.string.extra_goal, true),
    DAY(R.string.extra_day, true),
    QUOTE(R.string.extra_quote, true),
    GREETING(R.string.extra_greeting, false),
    WEEK(R.string.extra_week, false),
    BATTERY(R.string.extra_battery, false),
}

/** Gestures, what the home page shows, and backups. */
class OptionsActivity : ComponentActivity() {
    private val app by lazy { application as LauncherApplication }
    private val settings by lazy { app.settings }
    private val list by lazy { findViewById<LinearLayout>(R.id.options) }
    private var installed: List<App> = emptyList()

    private val saveTo = registerForActivityResult(CreateDocument("text/plain")) { it?.let(::save) }
    private val openFrom = registerForActivityResult(OpenDocument()) { it?.let(::load) }

    override fun onCreate(savedInstanceState: Bundle?) {
        val dark = palette.look.dark
        setTheme(if (dark) R.style.Theme_Dumb else R.style.Theme_Dumb_Light)
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(ColorDrawable(tint(R.color.black)))
        val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
        else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        setContentView(R.layout.options)
        val root = findViewById<View>(R.id.optionsRoot)
        applyLook(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val space = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(space.left, space.top, space.right, space.bottom)
            WindowInsetsCompat.CONSUMED
        }
        findViewById<View>(R.id.optionsDone).setOnClickListener { finish() }
        refresh()
        app.background.execute {
            val loaded = searchApps(Apps(this, settings).load(), "", emptySet(), true)
            runOnUiThread {
                installed = loaded
                refresh()
            }
        }
    }

    private fun refresh() {
        list.removeAllViews()
        heading(R.string.gestures)
        for (gesture in Gesture.entries) {
            val chosen = installed.find { it.key == settings.appFor(gesture) }
            row(gesture.label, chosen?.label ?: getString(R.string.nothing)) { pickApp(gesture) }
        }
        heading(R.string.on_home)
        for (extra in HomeExtra.entries) {
            val shown = settings.shows(extra)
            row(extra.label, getString(if (shown) R.string.on else R.string.off)) {
                settings.setShown(extra, !shown)
                refresh()
            }
        }
        heading(R.string.your_day)
        row(R.string.your_days, "") { startActivity(Intent(this, DayActivity::class.java)) }
        row(R.string.ask_to_log_on, getString(if (settings.asksToLogOn) R.string.on else R.string.off)) {
            settings.asksToLogOn = !settings.asksToLogOn
            refresh()
        }
        heading(R.string.your_data)
        row(R.string.save_backup, "") { launch { saveTo.launch("dumb-launcher-${LocalDate.now()}.txt") } }
        row(R.string.restore_backup, "") { launch { openFrom.launch(arrayOf("*/*")) } }
    }

    private fun heading(text: Int) {
        val view = layoutInflater.build(R.layout.option_heading, list) as TextView
        view.setText(text)
        list.addView(view)
    }

    private fun row(name: Int, value: String, onClick: () -> Unit) {
        val view = layoutInflater.build(R.layout.option_row, list)
        view.findViewById<TextView>(R.id.optionName).setText(name)
        view.findViewById<TextView>(R.id.optionValue).text = value
        view.setOnClickListener { onClick() }
        list.addView(view)
    }

    private fun pickApp(gesture: Gesture) {
        val names = listOf(getString(R.string.nothing)) + installed.map { it.label }
        AlertDialog.Builder(this)
            .setTitle(gesture.label)
            .setItems(names.toTypedArray()) { _, i ->
                settings.setAppFor(gesture, installed.getOrNull(i - 1)?.key)
                refresh()
            }
            .show()
    }

    // --- Backup ---

    /** A phone without a files app can't show the picker. */
    private fun launch(picker: () -> Unit) = try {
        picker()
    } catch (e: ActivityNotFoundException) {
        say(R.string.cannot_open)
    }

    private fun save(file: Uri) = app.background.execute {
        val worked = try {
            contentResolver.openOutputStream(file, "wt")!!.use { it.write(settings.backup().toByteArray()) }
            true
        } catch (e: IOException) {
            false
        }
        runOnUiThread { say(if (worked) R.string.backup_saved else R.string.backup_failed) }
    }

    private fun load(file: Uri) = app.background.execute {
        val saved = try {
            decodeBackup(contentResolver.openInputStream(file)!!.use { it.readBytes() }.decodeToString())
        } catch (e: IOException) {
            null
        }
        runOnUiThread {
            if (saved == null) say(R.string.not_a_backup)
            else AlertDialog.Builder(this)
                .setMessage(R.string.restore_question)
                .setPositiveButton(R.string.restore) { _, _ -> restore(saved) }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    private fun restore(saved: Map<String, Any>) {
        settings.restore(saved)
        settings.addWeekPage() // A backup from an older version lacks the newer pages.
        settings.addDaysBlock()
        app.main = null // The old screen still holds the old notes: start a new one instead of redrawing it.
        app.updateLook()
        say(R.string.backup_restored)
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
    }

    private fun say(text: Int) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
