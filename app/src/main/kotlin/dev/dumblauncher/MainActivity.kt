package dev.dumblauncher

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.SystemClock
import android.text.InputType
import android.text.SpannableString
import android.text.format.DateFormat
import android.text.style.ForegroundColorSpan
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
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
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager.widget.PagerAdapter
import androidx.viewpager.widget.ViewPager
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.abs

private const val WAIT_SECONDS = 10
private const val WAIT_OVER_LIMIT = 30
private const val HOME = 2
const val MAX_CUSTOM_PAGES = 6
private val FIXED_PAGES = listOf(
    R.id.focus to R.string.focus,
    R.id.tracker to R.string.tracker,
    R.id.home to R.string.home,
    R.id.todo to R.string.todo,
    R.id.notes to R.string.notes,
)

fun newId(): String = UUID.randomUUID().toString()

/** Puts this layout's two parts side by side in landscape, and one above the other in portrait. */
fun LinearLayout.splitWhenWide(wide: Boolean, stretch: Boolean = true) {
    val fill = ViewGroup.LayoutParams.MATCH_PARENT
    val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    val height = if (stretch) fill else wrap
    orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
    getChildAt(0).layoutParams =
        if (wide) LinearLayout.LayoutParams(0, height, 1f) else LinearLayout.LayoutParams(fill, wrap)
    getChildAt(1).layoutParams = when {
        wide -> LinearLayout.LayoutParams(0, height, 1f).apply { marginStart = (48 * resources.displayMetrics.density).toInt() }
        stretch -> LinearLayout.LayoutParams(fill, 0, 1f)
        else -> LinearLayout.LayoutParams(fill, wrap)
    }
}

/** Calls [action] with what was typed when the keyboard's done key is pressed, and clears the field. */
fun EditText.onSubmit(action: (String) -> Unit) = setOnEditorActionListener { _, _, _ ->
    val typed = text.trim().toString()
    if (typed.isNotEmpty()) {
        text.clear()
        action(typed)
    }
    true
}

class MainActivity : ComponentActivity() {
    private lateinit var settings: Settings
    private lateinit var apps: Apps
    private lateinit var watcher: LauncherApps.Callback
    private val background = Executors.newSingleThreadExecutor()

    private lateinit var pages: View
    private lateinit var pager: ViewPager
    private lateinit var dots: LinearLayout
    private lateinit var drawer: View
    private lateinit var arrange: View
    private lateinit var pause: View
    private lateinit var editor: View
    private lateinit var homeScroll: ScrollView
    private lateinit var homeApps: LinearLayout
    private lateinit var search: EditText
    private lateinit var drawerList: RecyclerView
    private val drawerColumns by lazy { GridLayoutManager(this, 1) }
    private val letterRail: LetterRail by lazy { findViewById(R.id.letterRail) }
    private var letterStarts: List<Int> = emptyList()

    private lateinit var focusPage: FocusPage
    private lateinit var trackerPage: TrackerPage
    lateinit var todoPage: TodoPage
        private set
    private lateinit var customPages: CustomPages
    private lateinit var quotes: Quotes
    private lateinit var habitEditor: HabitEditor

    /** The look this screen was drawn with. */
    private val look = palette.look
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

    private val calendarPermission =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
            // After a second "no" Android stops asking, and only its settings can change it.
            val blocked = answers.any { (name, allowed) -> !allowed && !shouldShowRequestPermissionRationale(name) }
            if (answers.isNotEmpty() && blocked) {
                Toast.makeText(this, R.string.allow_calendar, Toast.LENGTH_LONG).show()
                startActivity(
                    Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
                )
            }
            refreshPages()
        }

    fun askForCalendar() = calendarPermission.launch(PhoneCalendar.PERMISSIONS)

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            findViewById<TextView>(R.id.battery).text = getString(R.string.battery, level * 100 / scale)
            findViewById<DotsView>(R.id.batteryDots).showPercent(level * 100 / scale)
        }
    }

    private val minuteReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refreshDay()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val app = application as LauncherApplication
        app.main = this
        val dark = look.dark
        setTheme(if (dark) R.style.Theme_Dumb else R.style.Theme_Dumb_Light)
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(ColorDrawable(tint(R.color.black)))
        val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
        else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        setContentView(R.layout.main)
        applyLook(findViewById(R.id.root))
        settings = app.settings
        quotes = app.quotes
        apps = Apps(this, settings)

        pages = findViewById(R.id.pages)
        pager = findViewById(R.id.pager)
        dots = findViewById(R.id.dots)
        drawer = findViewById(R.id.drawer)
        arrange = findViewById(R.id.arrange)
        pause = findViewById(R.id.pause)
        editor = findViewById(R.id.editor)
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

        drawerList.layoutManager = drawerColumns
        letterRail.onPick = { index ->
            canSwipe = false // Sliding down the strip is not a swipe back to home.
            drawerColumns.scrollToPositionWithOffset(letterStarts[index], 0)
        }
        drawerList.adapter = drawerAdapter
        findViewById<RecyclerView>(R.id.arrangeList).let {
            it.layoutManager = LinearLayoutManager(this)
            arrangeAdapter.attachTo(it)
        }

        findViewById<View>(R.id.allApps).setOnClickListener { show(drawer) }
        findViewById<View>(R.id.arrangeLink).setOnClickListener { show(arrange) }
        findViewById<View>(R.id.arrangeDone).setOnClickListener { show(pages) }
        findViewById<View>(R.id.pauseCancel).setOnClickListener { show(pages) }
        findViewById<View>(R.id.setDefault).setOnClickListener { requestDefault() }
        findViewById<ImageView>(R.id.lookButton).apply {
            setImageDrawable(
                circle(0, true, 14).apply {
                    gradientType = GradientDrawable.SWEEP_GRADIENT
                    colors = IntArray(7) { hsv(it * 60f, 0.6f, 1f) }
                },
            )
            setOnClickListener { startActivity(Intent(this@MainActivity, LookActivity::class.java)) }
        }
        findViewById<View>(R.id.dayGone).setOnClickListener { startActivity(Intent(this, DayActivity::class.java)) }
        findViewById<View>(R.id.dayLink).setOnClickListener {
            if (needsLogOn()) startActivity(Intent(this, WakeActivity::class.java))
            else askToLogOff { startActivity(Intent(this, DayActivity::class.java)) }
        }
        findViewById<View>(R.id.goalCheck).setOnClickListener {
            settings.updateToday { it.copy(isGoalDone = !it.isGoalDone) }
            refreshDay()
        }
        findViewById<View>(R.id.goalText).setOnClickListener {
            askName(R.string.goal_question, settings.today?.goal.orEmpty()) { goal ->
                settings.updateToday { it.withGoal(goal) }
                refreshDay()
            }
        }
        findViewById<TextView>(R.id.homeQuote).typeface = Typeface.create("serif", Typeface.ITALIC) // As on the lock screen.
        findViewById<View>(R.id.homeQuoteRow).setOnClickListener { changeQuote() }
        findViewById<View>(R.id.optionsLink).setOnClickListener { startActivity(Intent(this, OptionsActivity::class.java)) }
        search.doAfterTextChanged { refreshDrawer() }
        search.setOnEditorActionListener { _, _, _ ->
            drawerAdapter.apps.firstOrNull()?.let(::open)
            true
        }
        // Back closes what is open, then returns to the middle page, and does nothing once there.
        onBackPressedDispatcher.addCallback(this) {
            if (pages.visibility == View.VISIBLE) pager.currentItem = HOME else show(pages)
        }
        setUpPages()
        arrangeFor(resources.configuration)

        watcher = apps.watch(::reload)
        reload()
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        registerReceiver(minuteReceiver, IntentFilter(Intent.ACTION_TIME_TICK))
        quotes.startDay()
        refreshExtras()
        findViewById<View>(R.id.setDefault).visibility = if (isDefault()) View.GONE else View.VISIBLE
        // It may be a new day, or a new part of it.
        (application as LauncherApplication).updateLook()
        trackerPage.refresh()
        todoPage.refresh()
        focusPage.refresh()
        customPages.startListening()
    }

    override fun onStop() {
        super.onStop()
        unregisterReceiver(batteryReceiver)
        unregisterReceiver(minuteReceiver)
        focusPage.pause()
        customPages.stopListening()
        // Android rebuilds the screen when the wallpaper's colours change: stay on the same page then.
        if (!isChangingConfigurations) goHome(false)
    }

    override fun onConfigurationChanged(config: Configuration) {
        super.onConfigurationChanged(config)
        arrangeFor(config)
        refreshExtras()
        customPages.refit()
    }

    fun redrawIfLookChanged() {
        if (look != palette.look) recreate()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        goHome(true) // The home button was pressed.
    }

    override fun onDestroy() {
        super.onDestroy()
        val app = application as LauncherApplication
        if (app.main === this) app.main = null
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

    // --- Portrait and landscape ---

    val isWide get() = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    private fun arrangeFor(config: Configuration) {
        val wide = config.orientation == Configuration.ORIENTATION_LANDSCAPE
        for ((id, _) in FIXED_PAGES) fitPage(findViewById(id))
        findViewById<LinearLayout>(R.id.home).splitWhenWide(wide)
        findViewById<LinearLayout>(R.id.focus).splitWhenWide(wide)
        findViewById<TextView>(R.id.allApps).gravity = if (wide) Gravity.CENTER_VERTICAL else Gravity.CENTER
        findViewById<TextView>(R.id.setDefault).gravity = if (wide) Gravity.CENTER_VERTICAL else Gravity.CENTER
        findViewById<LinearLayout>(R.id.trackerHead).orientation =
            if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        drawerColumns.spanCount = if (wide) 2 else 1
    }

    /** Landscape has little height to spare, but plenty of width. */
    fun fitPage(page: View) {
        val side = dp(if (isWide) 48 else 32)
        page.setPadding(side, dp(if (isWide) 2 else 40), side, 0)
    }

    // --- Screens ---

    private fun setUpPages() {
        customPages = CustomPages(this, settings, quotes) { page -> onPagesChanged(page) }
        focusPage = FocusPage(this, settings, findViewById(R.id.focus))
        trackerPage = TrackerPage(this, settings, findViewById(R.id.tracker)) { habit ->
            habitEditor.open(habit)
            show(editor)
        }
        todoPage = TodoPage(this, settings, findViewById(R.id.todo))
        habitEditor = HabitEditor(this, settings, editor) { show(pages) }
        findViewById<EditText>(R.id.notesText).apply {
            setText(settings.notes)
            doAfterTextChanged { settings.notes = it.toString() }
        }

        // The first pages are already in the layout; the user's own come after them.
        pager.offscreenPageLimit = FIXED_PAGES.size + MAX_CUSTOM_PAGES
        pager.adapter = object : PagerAdapter() {
            override fun getCount() = FIXED_PAGES.size + settings.pages.size

            override fun instantiateItem(container: ViewGroup, position: Int): Any {
                if (position < FIXED_PAGES.size) return container.findViewById(FIXED_PAGES[position].first)
                val page = settings.pages[position - FIXED_PAGES.size]
                return customPages.view(page, container).also {
                    it.tag = page.id
                    container.addView(it)
                }
            }

            override fun destroyItem(container: ViewGroup, position: Int, item: Any) {
                if ((item as View).tag != null) container.removeView(item)
            }

            override fun getItemPosition(item: Any): Int {
                val id = (item as View).tag ?: return POSITION_UNCHANGED
                return if (settings.pages.any { it.id == id }) POSITION_UNCHANGED else POSITION_NONE
            }

            override fun isViewFromObject(view: View, item: Any) = view === item
        }
        pager.addOnPageChangeListener(object : ViewPager.SimpleOnPageChangeListener() {
            override fun onPageSelected(position: Int) {
                hideKeyboard()
                customPages.stopEditing()
                showDots(position)
            }
        })
        pager.setCurrentItem(HOME, false)
        showDots(HOME)
    }

    private fun onPagesChanged(show: String?) {
        pager.adapter?.notifyDataSetChanged()
        val index = settings.pages.indexOfFirst { it.id == show }
        if (index >= 0) pager.currentItem = FIXED_PAGES.size + index
        showDots(pager.currentItem)
    }

    private fun showDots(selected: Int) {
        dots.removeAllViews()
        val names = FIXED_PAGES.map { getString(it.second) } + settings.pages.map { it.name }
        names.forEachIndexed { i, name ->
            val color = tint(if (i == selected) R.color.accent else R.color.dot)
            val dot = ImageView(this)
            dot.scaleType = ImageView.ScaleType.CENTER
            dot.setImageDrawable(circle(color, true, if (i == selected) 7 else 5))
            dot.contentDescription = name
            dot.setOnClickListener { pager.currentItem = i }
            dots.addView(dot, LinearLayout.LayoutParams(dp(26), dp(40)))
        }
        if (settings.pages.size < MAX_CUSTOM_PAGES) {
            val add = layoutInflater.build(R.layout.add_page, dots)
            add.setOnClickListener { customPages.addPage() }
            dots.addView(add)
        }
    }

    fun refreshPages() = customPages.refresh()

    fun setLockQuotes(on: Boolean) {
        settings.lockQuotes = on
        (application as LauncherApplication).background.execute {
            if (on) quotes.updateLockScreen() else quotes.clearLockScreen()
        }
    }

    @Deprecated("Widgets can only report back this way")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        customPages.onResult(requestCode, resultCode)
    }

    private fun goHome(animate: Boolean) {
        show(pages)
        pager.setCurrentItem(HOME, animate)
    }

    private fun hideKeyboard() {
        currentFocus?.let {
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0)
            it.clearFocus()
        }
    }

    /** Shows the swipe pages, or one of the screens that open on top of them. */
    private fun show(screen: View) {
        countdown?.cancel()
        if (screen.visibility == View.VISIBLE) return
        hideKeyboard()
        if (editor.visibility == View.VISIBLE) {
            habitEditor.saveName()
            trackerPage.refresh()
        }
        when (screen) {
            drawer -> {
                showHidden = false
                search.text.clear()
                refreshDrawer()
                drawerList.scrollToPosition(0)
            }
            arrange -> refreshArrange()
        }
        for (other in listOf(pages, drawer, arrange, editor, pause)) {
            other.visibility = if (other === screen) View.VISIBLE else View.GONE
        }
        screen.alpha = 0f
        screen.translationY = if (screen === drawer) 48 * resources.displayMetrics.density else 0f
        screen.animate().alpha(1f).translationY(0f).setDuration(160)
    }

    private fun onHome() = pages.visibility == View.VISIBLE && pager.currentItem == HOME

    /** The day in a sentence or two, with what matters standing out. */
    fun refreshSummary() {
        val today = LocalDate.now()
        val day = today.toEpochDay()
        val done = settings.todosDone
        // Work planned for a later day doesn't count yet.
        val due = settings.todos.filter { (settings.dueOf(it.id) ?: day) <= day }
        val todos = due.count { it.id !in done }
        val habits = settings.habits
        val habitsLeft = habits.count { day !in settings.daysDone(it.id) }
        val focused = settings.focusOn(today)

        val left = listOfNotNull(
            if (todos > 0) resources.getQuantityString(R.plurals.tasks, todos, todos) else null,
            if (habitsLeft > 0) resources.getQuantityString(R.plurals.habits, habitsLeft, habitsLeft) else null,
        ).map(::unbroken)
        val focusedFor = unbroken(minutesText(focused))
        val sentences = listOfNotNull(
            getString(DayPart.at(LocalTime.now().hour).greeting),
            when {
                left.size == 2 -> getString(R.string.left_today, getString(R.string.both, left[0], left[1]))
                left.size == 1 -> getString(R.string.left_today, left[0])
                due.isNotEmpty() || habits.isNotEmpty() -> getString(R.string.all_done)
                else -> null
            },
            if (focused > 0) getString(R.string.you_focused, focusedFor) else null,
            if (isReviewDue(today)) getString(R.string.review_time) else null,
        )
        val text = SpannableString(sentences.joinToString(" "))
        for (part in left + if (focused > 0) listOf(focusedFor) else emptyList()) {
            val from = text.indexOf(part)
            text.setSpan(ForegroundColorSpan(tint(R.color.light)), from, from + part.length, 0)
        }
        findViewById<TextView>(R.id.summary).text = text
    }

    /** On Sundays, until the week's line is written. */
    private fun isReviewDue(today: LocalDate) = today.dayOfWeek == DayOfWeek.SUNDAY &&
        settings.pages.any { page -> settings.blocksOf(page.id).any { it.name == "review" } } &&
        settings.reviewOf(mondayOf(today)).isEmpty()

    /** What the user chose in settings: the small extras, and whether the clock and date can be tapped. */
    private fun refreshExtras() {
        // On a small screen or with large text, the greeting and the apps need the room more.
        val room = resources.configuration.run { screenHeightDp / fontScale }
        val fits = room >= if (isWide) 330 else 560
        fun show(id: Int, extra: HomeExtra, fits: Boolean) {
            findViewById<View>(id).visibility = if (fits && settings.shows(extra)) View.VISIBLE else View.GONE
        }
        show(R.id.batteryDots, HomeExtra.BATTERY, fits)
        show(R.id.week, HomeExtra.WEEK, fits && (!isWide || room >= 400))
        show(R.id.summary, HomeExtra.GREETING, true)
        show(R.id.dayGone, HomeExtra.DAY, fits)
        show(R.id.dayLine, HomeExtra.DAY, fits)
        show(R.id.homeQuoteRow, HomeExtra.QUOTE, room >= if (isWide) 400 else 640)
        for ((id, gesture) in listOf(R.id.homeTime to Gesture.CLOCK, R.id.date to Gesture.DATE)) {
            findViewById<View>(id).apply {
                setOnClickListener { openFor(gesture) }
                isClickable = settings.appFor(gesture) != null
            }
        }
        refreshDay()
    }

    fun refreshDay() {
        (application as LauncherApplication).days.endIfOver()
        val today = settings.today
        val percent = today?.percent(System.currentTimeMillis()) ?: dayPercent(LocalTime.now())
        val weekday = LocalDate.now().dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
        findViewById<TextView>(R.id.dayGone).text =
            if (today == null) getString(R.string.day_gone, percent, weekday)
            else getString(R.string.day_used, percent, clockTime(today.start))
        findViewById<TextView>(R.id.dayLink).setText(if (needsLogOn()) R.string.log_on else R.string.log_off)
        refreshGoal(today)
        findViewById<TextView>(R.id.homeQuote).text = getString(R.string.quoted, quotes.current)
        findViewById<DayBarView>(R.id.dayLine).percent = percent
        findViewById<View>(R.id.week).invalidate()
    }

    /** Logged off, or asleep since the last day without logging off. */
    private fun needsLogOn() = settings.today == null || settings.sleptAt != 0L

    private fun refreshGoal(today: DayLog?) {
        findViewById<View>(R.id.goalRow).visibility =
            if (today != null && settings.shows(HomeExtra.GOAL)) View.VISIBLE else View.GONE
        if (today == null) return
        findViewById<TextView>(R.id.goalText).apply {
            text = today.goal.ifEmpty { getString(R.string.goal_question) }
            setTextColor(tint(if (today.goal.isEmpty() || today.isGoalDone) R.color.soft else R.color.light))
        }
        findViewById<ImageView>(R.id.goalCheck).apply {
            visibility = if (today.goal.isEmpty()) View.GONE else View.VISIBLE
            setImageDrawable(circle(tint(if (today.isGoalDone) R.color.accent else R.color.soft), today.isGoalDone))
            contentDescription = describe(today.goal, today.isGoalDone)
        }
    }

    /** Another quote for today, or the user's own words. The lock screen follows the next time the phone is locked. */
    private fun changeQuote() {
        AlertDialog.Builder(this)
            .setMessage(getString(R.string.quoted, quotes.current))
            .setPositiveButton(R.string.keep_it, null)
            .setNegativeButton(R.string.another) { _, _ ->
                quotes.next()
                showQuote()
                changeQuote()
            }
            .setNeutralButton(R.string.write_my_own) { _, _ ->
                askName(R.string.quote_for_today, "") {
                    quotes.write(it)
                    showQuote()
                }
            }
            .show()
    }

    private fun showQuote() {
        refreshDay()
        refreshPages()
    }

    /** Keeps a few words together on one line. */
    private fun unbroken(words: String) = words.replace(' ', '\u00A0')

    private fun refreshHome() {
        val installed = installed ?: return
        homeApps.removeAllViews()
        val chosen = pickInOrder(installed, settings.home)
        for (app in chosen) addHomeLine(app.label) { open(app) }
        if (chosen.isEmpty()) addHomeLine(getString(R.string.choose_apps)) { show(arrange) }
    }

    private fun addHomeLine(label: String, onClick: () -> Unit) {
        val line = layoutInflater.build(R.layout.home_line, homeApps) as TextView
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
        val initials = drawerAdapter.apps.map { it.label.take(1).uppercase() }
        letterStarts = initials.indices.filter { it == 0 || initials[it] != initials[it - 1] }
        letterRail.letters = letterStarts.map { initials[it] }
        letterRail.visibility = if (query.isBlank()) View.VISIBLE else View.GONE
    }

    private fun refreshArrange() {
        val installed = installed ?: return
        val chosen = pickInOrder(installed, settings.home)
        arrangeAdapter.show(chosen, searchApps(installed - chosen.toSet(), "", settings.hidden, false))
    }

    // --- Opening apps ---

    private fun open(app: App) {
        val isSlow = app.key in settings.slow
        val limit = settings.limitOf(app.key)
        if (!isSlow && limit == null) return launch(app)
        background.execute {
            val spent = (application as LauncherApplication).days.minutesToday(app)
            val isOver = limit != null && spent != null && spent >= limit
            runOnUiThread { if (isSlow || isOver) startWait(app, spent, limit, isOver) else launch(app) }
        }
    }

    /** Does nothing if no app was chosen for it, or that app is gone. */
    private fun openFor(gesture: Gesture) {
        installed?.find { it.key == settings.appFor(gesture) }?.let(::open)
    }

    private fun launch(app: App) = report(apps.open(app))

    private fun report(worked: Boolean) {
        if (!worked) Toast.makeText(this, R.string.cannot_open, Toast.LENGTH_SHORT).show()
    }

    /** Longer once the day's limit is reached. */
    private fun startWait(app: App, spent: Int?, limit: Int?, isOver: Boolean) {
        show(pause)
        findViewById<TextView>(R.id.pauseTime).apply {
            visibility = if (spent == null) View.GONE else View.VISIBLE
            if (spent != null) {
                text = if (limit == null) getString(R.string.spent_today, minutesText(spent))
                else getString(R.string.spent_of_limit, minutesText(spent), minutesText(limit))
            }
        }
        findViewById<TextView>(R.id.pauseName).text = app.label
        val openButton = findViewById<TextView>(R.id.pauseOpen)
        openButton.setOnClickListener(null)
        openButton.isClickable = false
        openButton.setTextColor(tint(R.color.soft))
        countdown = object : CountDownTimer((if (isOver) WAIT_OVER_LIMIT else WAIT_SECONDS) * 1000L, 200) {
            override fun onTick(left: Long) {
                openButton.text = String.format(Locale.getDefault(), "%d", (left + 999) / 1000)
            }

            override fun onFinish() {
                openButton.setText(R.string.open)
                openButton.setTextColor(tint(R.color.light))
                openButton.setOnClickListener { launch(app) }
            }
        }.start()
    }

    // --- Long-press menu ---

    private fun showMenu(app: App) {
        val onHome = app.key in settings.home
        menu(
            app.label,
            (if (onHome) R.string.remove else R.string.add) to {
                settings.home = if (onHome) settings.home - app.key else settings.home + app.key
                refreshHome()
            },
            R.string.rename to {
                askName(R.string.rename, app.label) { name ->
                    settings.rename(app.key, name)
                    reload()
                }
            },
            (if (app.key in settings.slow) R.string.unslow else R.string.slow) to { settings.toggleSlow(app.key) },
            *(if (apps.isTimed(app)) arrayOf(R.string.daily_limit to { askLimit(app) }) else emptyArray()),
            (if (app.key in settings.hidden) R.string.unhide else R.string.hide) to {
                settings.toggleHidden(app.key)
                refreshDrawer()
            },
            R.string.info to { report(apps.showInfo(app)) },
            R.string.uninstall to { report(apps.uninstall(app)) },
        )
    }

    private fun askLimit(app: App) {
        val choices = listOf(null, 15, 30, 45, 60, 90, 120)
        val names = choices.map { if (it == null) getString(R.string.no_limit) else minutesText(it) }
        AlertDialog.Builder(this)
            .setTitle(R.string.daily_limit)
            .setSingleChoiceItems(names.toTypedArray(), choices.indexOf(settings.limitOf(app.key))) { dialog, i ->
                settings.setLimit(app.key, choices[i])
                dialog.dismiss()
                if (choices[i] != null && !(application as LauncherApplication).days.canSeeApps) askForAppTimes()
            }
            .show()
    }

    private fun askForAppTimes() {
        AlertDialog.Builder(this)
            .setTitle(R.string.limit_needs_access)
            .setMessage(R.string.allow_app_times_hint)
            .setPositiveButton(R.string.open_settings) { _, _ -> openAppTimeAccess() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun menu(title: String, vararg choices: Pair<Int, () -> Unit>) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(choices.map { getString(it.first) }.toTypedArray()) { _, i -> choices[i].second() }
            .show()
    }

    fun askName(title: Int, current: String, onSave: (String) -> Unit) {
        val input = EditText(this).apply {
            setText(current)
            selectAll()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        val margin = dp(20)
        val frame = FrameLayout(this).apply {
            setPadding(margin, margin / 2, margin, 0)
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(frame)
            .setPositiveButton(R.string.save) { _, _ -> onSave(input.text.toString()) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun askDate(start: LocalDate, onClear: (() -> Unit)? = null, onPick: (LocalDate) -> Unit) {
        val dialog = DatePickerDialog(this, { _, year, month, day ->
            onPick(LocalDate.of(year, month + 1, day))
        }, start.year, start.monthValue - 1, start.dayOfMonth)
        if (onClear != null) {
            dialog.setButton(DialogInterface.BUTTON_NEUTRAL, getString(R.string.no_date)) { _, _ -> onClear() }
        }
        dialog.show()
    }

    // --- Small helpers shared by the pages ---

    fun dp(size: Int): Int = (size * resources.displayMetrics.density).toInt()

    fun describe(name: String, done: Boolean): String =
        "$name, ${getString(if (done) R.string.done_state else R.string.not_done_state)}"

    /** "Sat, Dec 26" in the phone's own style, or "today". */
    fun dayName(date: LocalDate): String = when (date) {
        LocalDate.now() -> getString(R.string.today)
        LocalDate.now().plusDays(1) -> getString(R.string.tomorrow)
        else -> date.format(
            DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMM")),
        )
    }

    /** Invisible, to balance a small dot on the other side of some text. */
    fun space(size: Int) = circle(Color.TRANSPARENT, true, size)

    /** Filled when done, an outline when not. */
    fun circle(color: Int, filled: Boolean, size: Int = 22) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setSize(dp(size), dp(size))
        setBounds(0, 0, dp(size), dp(size))
        if (filled) setColor(color) else setStroke(dp(1), color)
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

    // --- Gestures: hold home to arrange, swipe up for all apps, swipe down to go back ---

    private var swallowTouch = false
    private var canSwipe = false

    private val gestures by lazy {
        GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onLongPress(event: MotionEvent) {
                if (!onHome()) return
                cancelTouch()
                pages.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                show(arrange)
            }

            override fun onDoubleTap(event: MotionEvent): Boolean {
                if (onHome() && !isOnButton(pages, event)) openFor(Gesture.DOUBLE_TAP)
                return false
            }

            override fun onFling(start: MotionEvent?, end: MotionEvent, vx: Float, vy: Float): Boolean {
                if (!canSwipe || abs(vy) < abs(vx)) return false
                val next = when {
                    onHome() && vy < 0 -> drawer
                    drawer.visibility == View.VISIBLE && vy > 0 -> pages
                    else -> return false
                }
                cancelTouch()
                show(next)
                return false
            }
        })
    }

    private val pinches by lazy {
        ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            private var scale = 1f

            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                scale = 1f
                canSwipe = false // Two fingers moving apart are not a swipe up.
                return onHome()
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                scale *= detector.scaleFactor
                val gesture = if (scale < 0.75f) Gesture.PINCH_IN else if (scale > 1.33f) Gesture.PINCH_OUT else return true
                if (!swallowTouch) {
                    cancelTouch()
                    openFor(gesture)
                }
                return true
            }
        }).apply { isQuickScaleEnabled = false } // Else a double tap could count as a pinch.
    }

    /** Whether a touch is on something that reacts to taps itself. */
    private fun isOnButton(view: View, event: MotionEvent): Boolean {
        val area = Rect()
        if (view.visibility != View.VISIBLE || !view.getGlobalVisibleRect(area)) return false
        if (!area.contains(event.rawX.toInt(), event.rawY.toInt())) return false
        if (view.isClickable) return true
        return view is ViewGroup && (0 until view.childCount).any { isOnButton(view.getChildAt(it), event) }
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
                onHome() -> !homeScroll.canScrollVertically(1)
                drawer.visibility == View.VISIBLE -> !drawerList.canScrollVertically(-1)
                else -> false
            }
        }
        gestures.onTouchEvent(event)
        pinches.onTouchEvent(event)
        return if (swallowTouch) true else super.dispatchTouchEvent(event)
    }
}
