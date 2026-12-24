package dev.dumblauncher

import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.SystemClock
import android.text.InputType
import android.text.format.DateFormat
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import androidx.activity.addCallback
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

private const val WAIT_SECONDS = 10

class MainActivity : ComponentActivity() {
    private lateinit var settings: Settings
    private lateinit var apps: Apps
    private lateinit var watcher: LauncherApps.Callback
    private val background = Executors.newSingleThreadExecutor()

    private lateinit var home: View
    private lateinit var drawer: View
    private lateinit var arrange: View
    private lateinit var pause: View
    private lateinit var today: View
    private lateinit var tracker: View
    private lateinit var homeScroll: ScrollView
    private lateinit var homeApps: LinearLayout
    private lateinit var search: EditText
    private lateinit var drawerList: RecyclerView

    private var installed: List<App>? = null
    private var showHidden = false
    private var countdown: CountDownTimer? = null

    private val drawerAdapter = DrawerAdapter(::open, ::showMenu) {
        showHidden = !showHidden
        refreshDrawer()
    }
    private val arrangeAdapter = ArrangeAdapter { chosen ->
        settings.home = chosen.map { it.key }
        refreshHome()
    }

    private val askForHomeRole = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            findViewById<TextView>(R.id.battery).text = getString(R.string.battery, level * 100 / scale)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        setContentView(R.layout.main)
        settings = Settings(this)
        apps = Apps(this, settings)

        home = findViewById(R.id.home)
        drawer = findViewById(R.id.drawer)
        arrange = findViewById(R.id.arrange)
        pause = findViewById(R.id.pause)
        today = findViewById(R.id.today)
        tracker = findViewById(R.id.tracker)
        homeScroll = findViewById(R.id.homeScroll)
        homeApps = findViewById(R.id.homeApps)
        search = findViewById(R.id.search)
        drawerList = findViewById(R.id.drawerList)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { view, insets ->
            val space = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime(),
            )
            view.setPadding(space.left, space.top, space.right, space.bottom)
            WindowInsetsCompat.CONSUMED
        }

        val dateFormat = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMM")
        findViewById<TextClock>(R.id.date).apply {
            format12Hour = dateFormat
            format24Hour = dateFormat
        }

        drawerList.layoutManager = LinearLayoutManager(this)
        drawerList.adapter = drawerAdapter
        findViewById<RecyclerView>(R.id.arrangeList).let {
            it.layoutManager = LinearLayoutManager(this)
            arrangeAdapter.attachTo(it)
        }

        findViewById<View>(R.id.allApps).setOnClickListener { show(drawer) }
        findViewById<View>(R.id.todayLink).setOnClickListener { show(today) }
        findViewById<View>(R.id.trackerLink).setOnClickListener { show(tracker) }
        findViewById<EditText>(R.id.addWork).setOnEditorActionListener { input, _, _ ->
            val name = input.text.trim().toString()
            if (name.isNotEmpty()) {
                settings.work += Work(System.currentTimeMillis().toString(), name)
                input.text = ""
                refreshToday()
            }
            true
        }
        findViewById<View>(R.id.arrangeLink).setOnClickListener { show(arrange) }
        findViewById<View>(R.id.arrangeDone).setOnClickListener { show(home) }
        findViewById<View>(R.id.pauseCancel).setOnClickListener { show(home) }
        findViewById<View>(R.id.setDefault).setOnClickListener { requestDefault() }
        search.doAfterTextChanged { refreshDrawer() }
        search.setOnEditorActionListener { _, _, _ ->
            drawerAdapter.apps.firstOrNull()?.let(::open)
            true
        }
        // Back returns to the home screen, and does nothing once there.
        onBackPressedDispatcher.addCallback(this) { show(home) }

        watcher = apps.watch(::reload)
        reload()
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        findViewById<View>(R.id.setDefault).visibility = if (isDefault()) View.GONE else View.VISIBLE
    }

    override fun onStop() {
        super.onStop()
        unregisterReceiver(batteryReceiver)
        show(home)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        show(home) // The home button was pressed.
    }

    override fun onDestroy() {
        super.onDestroy()
        apps.unwatch(watcher)
        background.shutdown()
    }

    private fun reload() {
        background.execute {
            val loaded = apps.load()
            runOnUiThread {
                installed = loaded
                refreshHome()
                refreshDrawer()
                if (arrange.visibility == View.VISIBLE) refreshArrange()
            }
        }
    }

    // --- Screens ---

    private fun show(screen: View) {
        countdown?.cancel()
        if (screen.visibility == View.VISIBLE) return
        currentFocus?.let {
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0)
            it.clearFocus()
        }
        // The side pages slide in from their own side, and home slides back the other way.
        val slide = when {
            screen === today || tracker.visibility == View.VISIBLE -> -1
            screen === tracker || today.visibility == View.VISIBLE -> 1
            else -> 0
        }
        when (screen) {
            drawer -> {
                showHidden = false
                search.text.clear()
                refreshDrawer()
                drawerList.scrollToPosition(0)
            }
            arrange -> refreshArrange()
            today -> refreshToday()
            tracker -> refreshTracker()
        }
        for (other in listOf(home, today, tracker, drawer, arrange, pause)) {
            other.visibility = if (other === screen) View.VISIBLE else View.GONE
        }
        screen.alpha = 0f
        screen.translationX = slide * 48 * resources.displayMetrics.density
        screen.animate().alpha(1f).translationX(0f).setDuration(160)
    }

    private fun refreshHome() {
        val installed = installed ?: return
        homeApps.removeAllViews()
        val chosen = pickInOrder(installed, settings.home)
        for (app in chosen) addHomeLine(app.label) { open(app) }
        if (chosen.isEmpty()) addHomeLine(getString(R.string.choose_apps)) { show(arrange) }
    }

    private fun addHomeLine(label: String, onClick: () -> Unit) {
        val line = layoutInflater.inflate(R.layout.home_line, homeApps, false) as TextView
        line.text = label
        line.setOnClickListener { onClick() }
        homeApps.addView(line)
    }

    private fun refreshDrawer() {
        val installed = installed ?: return
        val hidden = settings.hidden
        val query = search.text.toString()
        val footer = when {
            query.isNotBlank() || installed.none { it.key in hidden } -> null
            showHidden -> getString(R.string.hide_hidden)
            else -> getString(R.string.show_hidden)
        }
        drawerAdapter.show(searchApps(installed, query, hidden, showHidden), hidden, footer)
    }

    private fun refreshArrange() {
        val installed = installed ?: return
        val chosen = pickInOrder(installed, settings.home)
        arrangeAdapter.show(chosen, searchApps(installed - chosen.toSet(), "", settings.hidden, false))
    }

    // --- Daily work ---

    private fun refreshToday() {
        val date = LocalDate.now()
        val day = date.toEpochDay()
        findViewById<TextView>(R.id.todayDate).text = date.format(
            DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMM")),
        )
        val list = findViewById<LinearLayout>(R.id.todayList)
        list.removeAllViews()
        for (item in settings.work) {
            val row = layoutInflater.inflate(R.layout.work_row, list, false) as TextView
            val done = day in settings.daysDone(item.id)
            row.text = item.name
            row.setTextColor(getColor(if (done) R.color.soft else R.color.light))
            row.setCompoundDrawablesRelativeWithIntrinsicBounds(dot(done), 0, 0, 0)
            row.contentDescription = "${item.name}, ${doneText(done)}"
            row.setOnClickListener {
                settings.toggleDay(item.id, day)
                refreshToday()
            }
            row.setOnLongClickListener { showWorkMenu(item); true }
            list.addView(row)
        }
    }

    private fun refreshTracker() {
        val today = LocalDate.now()
        val list = findViewById<LinearLayout>(R.id.trackerList)
        list.removeAllViews()
        val work = settings.work
        if (work.isEmpty()) {
            val hint = layoutInflater.inflate(R.layout.work_row, list, false) as TextView
            hint.setText(R.string.no_work)
            hint.textSize = 16f
            hint.setTextColor(getColor(R.color.soft))
            list.addView(hint)
        }
        for (item in work) {
            val view = layoutInflater.inflate(R.layout.tracker_item, list, false)
            val done = settings.daysDone(item.id)
            view.findViewById<TextView>(R.id.workName).text = item.name
            view.findViewById<TextView>(R.id.workStats).text = getString(
                R.string.stats, streak(done, today.toEpochDay()), doneInLast(30, done, today.toEpochDay()),
            )
            val days = view.findViewById<LinearLayout>(R.id.days)
            for (ago in 6L downTo 0L) {
                val date = today.minusDays(ago)
                val isDone = date.toEpochDay() in done
                val dayView = layoutInflater.inflate(R.layout.day, days, false) as TextView
                dayView.text = date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
                if (ago == 0L) dayView.setTextColor(getColor(R.color.light))
                dayView.setCompoundDrawablesRelativeWithIntrinsicBounds(0, dot(isDone), 0, 0)
                val dayName = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
                dayView.contentDescription = "${item.name}, $dayName, ${doneText(isDone)}"
                dayView.setOnClickListener {
                    settings.toggleDay(item.id, date.toEpochDay())
                    refreshTracker()
                }
                days.addView(dayView)
            }
            list.addView(view)
        }
    }

    private fun dot(done: Boolean) = if (done) R.drawable.dot_done else R.drawable.dot_open

    private fun doneText(done: Boolean) = getString(if (done) R.string.done_state else R.string.not_done_state)

    private fun showWorkMenu(item: Work) {
        AlertDialog.Builder(this)
            .setTitle(item.name)
            .setItems(arrayOf(getString(R.string.rename), getString(R.string.delete))) { _, choice ->
                if (choice == 0) askName(item.name) { name ->
                    if (name.isNotBlank()) {
                        settings.work = settings.work.map { if (it.id == item.id) it.copy(name = name.trim()) else it }
                        refreshToday()
                    }
                } else confirmDelete(item)
            }
            .show()
    }

    private fun confirmDelete(item: Work) {
        AlertDialog.Builder(this)
            .setTitle(item.name)
            .setMessage(R.string.delete_work)
            .setPositiveButton(R.string.delete) { _, _ ->
                settings.deleteWork(item)
                refreshToday()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // --- Opening apps ---

    private fun open(app: App) {
        if (app.key in settings.slow) startWait(app) else launch(app)
    }

    private fun launch(app: App) = report(apps.open(app))

    private fun report(worked: Boolean) {
        if (!worked) Toast.makeText(this, R.string.cannot_open, Toast.LENGTH_SHORT).show()
    }

    private fun startWait(app: App) {
        show(pause)
        findViewById<TextView>(R.id.pauseName).text = app.label
        val openButton = findViewById<TextView>(R.id.pauseOpen)
        openButton.setOnClickListener(null)
        openButton.isClickable = false
        openButton.setTextColor(getColor(R.color.soft))
        countdown = object : CountDownTimer(WAIT_SECONDS * 1000L, 200) {
            override fun onTick(left: Long) {
                openButton.text = String.format(Locale.getDefault(), "%d", (left + 999) / 1000)
            }

            override fun onFinish() {
                openButton.setText(R.string.open)
                openButton.setTextColor(getColor(R.color.light))
                openButton.setOnClickListener { launch(app) }
            }
        }.start()
    }

    // --- Long-press menu ---

    private fun showMenu(app: App) {
        val onHome = app.key in settings.home
        val choices = listOf<Pair<Int, () -> Unit>>(
            (if (onHome) R.string.remove else R.string.add) to {
                settings.home = if (onHome) settings.home - app.key else settings.home + app.key
                refreshHome()
            },
            R.string.rename to {
                askName(app.label) { name ->
                    settings.rename(app.key, name)
                    reload()
                }
            },
            (if (app.key in settings.slow) R.string.unslow else R.string.slow) to { settings.toggleSlow(app.key) },
            (if (app.key in settings.hidden) R.string.unhide else R.string.hide) to {
                settings.toggleHidden(app.key)
                refreshDrawer()
            },
            R.string.info to { report(apps.showInfo(app)) },
            R.string.uninstall to { report(apps.uninstall(app)) },
        )
        AlertDialog.Builder(this)
            .setTitle(app.label)
            .setItems(choices.map { getString(it.first) }.toTypedArray()) { _, i -> choices[i].second() }
            .show()
    }

    private fun askName(current: String, onSave: (String) -> Unit) {
        val input = EditText(this).apply {
            setText(current)
            selectAll()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        val margin = (20 * resources.displayMetrics.density).toInt()
        val frame = FrameLayout(this).apply {
            setPadding(margin, margin / 2, margin, 0)
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.rename)
            .setView(frame)
            .setPositiveButton(R.string.save) { _, _ -> onSave(input.text.toString()) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // --- Default home app ---

    private fun isDefault(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
        }
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val current = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return current?.activityInfo?.packageName == packageName
    }

    private fun requestDefault() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roles = getSystemService(RoleManager::class.java)
            askForHomeRole.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME))
        } else {
            startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS))
        }
    }

    // --- Gestures: hold home to arrange, swipe up for all apps, sideways for today and tracker ---

    private var swallowTouch = false
    private var canSwipe = false

    private val gestures by lazy {
        GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onLongPress(event: MotionEvent) {
                if (home.visibility != View.VISIBLE) return
                cancelTouch()
                home.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                show(arrange)
            }

            override fun onFling(start: MotionEvent?, end: MotionEvent, vx: Float, vy: Float): Boolean {
                val next = if (abs(vx) > abs(vy)) {
                    when {
                        home.visibility == View.VISIBLE -> if (vx > 0) today else tracker
                        today.visibility == View.VISIBLE && vx < 0 -> home
                        tracker.visibility == View.VISIBLE && vx > 0 -> home
                        else -> null
                    }
                } else {
                    when {
                        !canSwipe -> null
                        home.visibility == View.VISIBLE && vy < 0 -> drawer
                        drawer.visibility == View.VISIBLE && vy > 0 -> home
                        else -> null
                    }
                }
                if (next != null) {
                    cancelTouch()
                    show(next)
                }
                return false
            }

            override fun onScroll(start: MotionEvent?, now: MotionEvent, dx: Float, dy: Float): Boolean {
                // A sideways drag must not tick or open whatever is under the finger.
                val onPages = listOf(home, today, tracker).any { it.visibility == View.VISIBLE }
                if (start != null && onPages && !swallowTouch) {
                    val x = abs(now.x - start.x)
                    if (x > 24 * resources.displayMetrics.density && x > abs(now.y - start.y)) cancelTouch()
                }
                return false
            }
        })
    }

    /** Drops the rest of this touch, so lifting the finger doesn't also press something. */
    private fun cancelTouch() {
        swallowTouch = true
        val now = SystemClock.uptimeMillis()
        val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            swallowTouch = false
            // A swipe only changes screens if the list under it has nowhere left to scroll.
            canSwipe = when {
                home.visibility == View.VISIBLE -> !homeScroll.canScrollVertically(1)
                drawer.visibility == View.VISIBLE -> !drawerList.canScrollVertically(-1)
                else -> false
            }
        }
        gestures.onTouchEvent(event)
        return if (swallowTouch) true else super.dispatchTouchEvent(event)
    }
}
