package dev.dumblauncher

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged

private const val CALENDAR = "calendar"
private const val QUOTE = "quote"
private const val NOTE = "note"
private const val COUNTDOWN = "countdown"
private const val REVIEW = "review"
private const val DAYS = "days"
private const val APP_WIDGET = "app:"
private const val REQUEST_BIND = 1
private const val REQUEST_SET_UP = 2

/** The pages the user adds, each a list of blocks: a calendar, quotes, a note, or another app's widget. */
class CustomPages(
    private val activity: MainActivity,
    private val settings: Settings,
    private val quotes: Quotes,
    private val onPagesChanged: (show: String?) -> Unit,
) {
    private val manager = AppWidgetManager.getInstance(activity)
    private val host = AppWidgetHost(activity, 1)
    private val views = mutableMapOf<String, View>()
    private val refreshers = mutableMapOf<String, List<() -> Unit>>()
    private var editing: String? = null

    // The widget being added while Android asks the user about it.
    private var pendingPage: String? = null
    private var pendingWidget = 0

    fun startListening() = host.startListening()
    fun stopListening() = host.stopListening()

    fun refresh() = refreshers.values.flatten().forEach { it() }

    fun view(page: Item, parent: ViewGroup): View = views.getOrPut(page.id) {
        val view = activity.layoutInflater.build(R.layout.page_custom, parent)
        view.findViewById<View>(R.id.addBlock).setOnClickListener { showAddMenu(page.id) }
        view.findViewById<View>(R.id.editPage).setOnClickListener {
            editing = if (editing == page.id) null else page.id
            fill(page.id)
        }
        view.findViewById<View>(R.id.renamePage).setOnClickListener { rename(page.id) }
        view.findViewById<View>(R.id.deletePage).setOnClickListener { confirmDelete(page.id) }
        view
    }.also { fill(page.id) }

    /** Lays the pages out again after the phone was turned. */
    fun refit() = views.keys.forEach(::fill)

    /** Leaving a page ends editing it. */
    fun stopEditing() {
        val page = editing ?: return
        editing = null
        fill(page)
    }

    fun addPage() = activity.askName(R.string.new_page, "") { name ->
        if (name.isNotBlank()) {
            val page = Item(newId(), name.trim())
            settings.pages += page
            onPagesChanged(page.id)
        }
    }

    private fun fill(pageId: String) {
        val page = views[pageId] ?: return
        activity.fitPage(page)
        val isEditing = editing == pageId
        val blocks = settings.blocksOf(pageId)
        page.findViewById<TextView>(R.id.pageName).text = settings.pages.first { it.id == pageId }.name
        page.findViewById<TextView>(R.id.editPage).setText(if (isEditing) R.string.done else R.string.edit_page)
        page.findViewById<View>(R.id.pageActions).visibility = if (isEditing) View.VISIBLE else View.GONE
        page.findViewById<View>(R.id.addBlock).visibility =
            if (isEditing || blocks.isEmpty()) View.VISIBLE else View.GONE
        val list = page.findViewById<LinearLayout>(R.id.blocks)
        list.removeAllViews()
        val refreshes = mutableListOf<() -> Unit>()
        blocks.forEachIndexed { i, block ->
            if (isEditing) list.addView(editBar(pageId, blocks, i, list))
            list.addView(blockView(block, list, refreshes))
        }
        refreshers[pageId] = refreshes
        refreshes.forEach { it() }
    }

    private fun editBar(pageId: String, blocks: List<Item>, i: Int, list: ViewGroup): View {
        val bar = activity.layoutInflater.build(R.layout.block_bar, list)
        bar.findViewById<TextView>(R.id.blockName).text = nameOf(blocks[i])
        bar.findViewById<View>(R.id.blockUp).apply {
            visibility = if (i == 0) View.INVISIBLE else View.VISIBLE
            setOnClickListener { settings.setBlocks(pageId, blocks.moved(i, i - 1)); fill(pageId) }
        }
        bar.findViewById<View>(R.id.blockRemove).setOnClickListener {
            val question = when {
                blocks[i].name == NOTE && settings.blockNote(blocks[i].id).isNotBlank() -> R.string.delete_note
                settings.countdownsOf(blocks[i].id).isNotEmpty() -> R.string.delete_countdowns
                else -> null
            }
            if (question != null) {
                confirm(question) { remove(pageId, blocks[i]); fill(pageId) }
            } else {
                remove(pageId, blocks[i])
                fill(pageId)
            }
        }
        return bar
    }

    private fun blockView(block: Item, list: ViewGroup, refreshes: MutableList<() -> Unit>): View = when (block.name) {
        CALENDAR -> CalendarBlock(activity, settings, list).also { refreshes += it::refresh }.view
        QUOTE -> quoteView(list, refreshes)
        COUNTDOWN -> CountdownBlock(activity, settings, block.id, list).also { refreshes += it::refresh }.view
        REVIEW -> ReviewBlock(activity, settings, list).also { refreshes += it::refresh }.view
        DAYS -> DaysBlock(activity, settings, list).also { refreshes += it::refresh }.view
        NOTE -> (activity.layoutInflater.build(R.layout.block_note, list) as EditText).apply {
            setText(settings.blockNote(block.id))
            doAfterTextChanged { settings.setBlockNote(block.id, it.toString()) }
        }
        else -> appWidgetView(block, list)
    }

    private fun quoteView(list: ViewGroup, refreshes: MutableList<() -> Unit>): View {
        val view = activity.layoutInflater.build(R.layout.block_quote, list)
        val text = view.findViewById<TextView>(R.id.quoteText)
        val toggle = view.findViewById<TextView>(R.id.quoteLock)
        val keep = view.findViewById<TextView>(R.id.quoteKeep)
        val mine = view.findViewById<LinearLayout>(R.id.myQuotes)
        text.typeface = Typeface.create("serif", Typeface.ITALIC) // As on the lock screen.
        lateinit var refresh: () -> Unit
        refresh = {
            text.text = activity.getString(R.string.quoted, quotes.current)
            keep.setText(if (quotes.isKept) R.string.quote_kept else R.string.quote_keep)
            mine.removeAllViews()
            for (quote in settings.keptQuotes) {
                val row = activity.layoutInflater.build(R.layout.my_quote, mine) as TextView
                row.text = quote.name
                row.setOnClickListener {
                    activity.menu(quote.name, R.string.delete to { settings.keptQuotes -= quote; refresh() })
                }
                mine.addView(row)
            }
            toggle.setText(if (settings.lockQuotes) R.string.lock_on else R.string.lock_off)
        }
        text.setOnClickListener { quotes.next(); activity.refreshDay(); refresh() }
        keep.setOnClickListener { quotes.toggleKept(); refresh() }
        view.findViewById<EditText>(R.id.addQuote).onSubmit { settings.keptQuotes += Item(newId(), it); refresh() }
        toggle.setOnClickListener {
            activity.setLockQuotes(!settings.lockQuotes)
            refresh()
        }
        refreshes += refresh
        return view
    }

    // --- Changing pages ---

    private fun nameOf(block: Item): String = when (block.name) {
        CALENDAR -> activity.getString(R.string.calendar)
        QUOTE -> activity.getString(R.string.quotes)
        NOTE -> activity.getString(R.string.note)
        COUNTDOWN -> activity.getString(R.string.countdowns)
        REVIEW -> activity.getString(R.string.weekly_review)
        DAYS -> activity.getString(R.string.days_block)
        else -> manager.getAppWidgetInfo(widgetId(block))?.loadLabel(activity.packageManager)
            ?: activity.getString(R.string.widget_gone)
    }

    private fun showAddMenu(pageId: String) = activity.menu(
        activity.getString(R.string.add_to_page),
        R.string.calendar to { add(pageId, CALENDAR) },
        R.string.quotes to { add(pageId, QUOTE) },
        R.string.note to { add(pageId, NOTE) },
        R.string.countdowns to { add(pageId, COUNTDOWN) },
        R.string.weekly_review to { add(pageId, REVIEW) },
        R.string.days_block to { add(pageId, DAYS) },
        R.string.app_widget to { pickAppWidget(pageId) },
    )

    private fun add(pageId: String, type: String) {
        settings.setBlocks(pageId, settings.blocksOf(pageId) + Item(newId(), type))
        editing = null
        fill(pageId)
    }

    private fun remove(pageId: String, block: Item) {
        if (block.name.startsWith(APP_WIDGET)) host.deleteAppWidgetId(widgetId(block))
        settings.setBlocks(pageId, settings.blocksOf(pageId) - block)
        settings.setBlockNote(block.id, "")
        settings.countdownsOf(block.id).forEach { settings.setDue(it.id, null) }
        settings.setCountdowns(block.id, emptyList())
    }

    private fun rename(pageId: String) {
        val current = settings.pages.first { it.id == pageId }.name
        activity.askName(R.string.rename, current) { name ->
            if (name.isNotBlank()) {
                settings.pages = settings.pages.map { if (it.id == pageId) it.copy(name = name.trim()) else it }
                onPagesChanged(pageId)
                fill(pageId)
            }
        }
    }

    private fun confirmDelete(pageId: String) = confirm(R.string.delete_page_question) {
        settings.blocksOf(pageId).forEach { remove(pageId, it) }
        settings.pages = settings.pages.filter { it.id != pageId }
        editing = null
        refreshers.remove(pageId)
        views.remove(pageId)
        onPagesChanged(null)
    }

    private fun confirm(message: Int, action: () -> Unit) {
        AlertDialog.Builder(activity)
            .setMessage(message)
            .setPositiveButton(R.string.delete) { _, _ -> action() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // --- Widgets from other apps ---

    private fun widgetId(block: Item) = block.name.removePrefix(APP_WIDGET).toInt()

    private fun appWidgetView(block: Item, list: ViewGroup): View {
        val id = widgetId(block)
        val info = manager.getAppWidgetInfo(id)
        if (info == null) {
            val gone = activity.layoutInflater.build(R.layout.todo_row, list) as TextView
            gone.setText(R.string.widget_gone)
            gone.setTextColor(tint(R.color.soft))
            return gone
        }
        val density = activity.resources.displayMetrics.density
        val height = maxOf(info.minHeight, activity.dp(72))
        val view = host.createView(activity.applicationContext, id, info)
        view.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height).apply {
            topMargin = activity.dp(8)
            bottomMargin = activity.dp(8)
        }
        val width = (activity.resources.displayMetrics.widthPixels / density).toInt() - 64
        val heightDp = (height / density).toInt()
        @Suppress("DEPRECATION")
        view.updateAppWidgetSize(null, width, heightDp, width, heightDp)
        return view
    }

    private fun pickAppWidget(pageId: String) {
        val packages = activity.packageManager
        val choices = manager.installedProviders
            .map { info ->
                val app = try {
                    packages.getApplicationLabel(packages.getApplicationInfo(info.provider.packageName, 0)).toString()
                } catch (e: android.content.pm.PackageManager.NameNotFoundException) {
                    info.provider.packageName
                }
                val label = info.loadLabel(packages)
                (if (label == app) app else "$app: $label") to info
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.first })
        AlertDialog.Builder(activity)
            .setTitle(R.string.app_widget)
            .setItems(choices.map { it.first }.toTypedArray()) { _, i -> addAppWidget(pageId, choices[i].second) }
            .show()
    }

    private fun addAppWidget(pageId: String, info: AppWidgetProviderInfo) {
        pendingPage = pageId
        pendingWidget = host.allocateAppWidgetId()
        if (manager.bindAppWidgetIdIfAllowed(pendingWidget, info.profile, info.provider, null)) {
            setUp()
        } else {
            val ask = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingWidget)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
            @Suppress("DEPRECATION")
            activity.startActivityForResult(ask, REQUEST_BIND)
        }
    }

    /** Some widgets have their own settings screen that must be shown first. */
    private fun setUp() {
        if (manager.getAppWidgetInfo(pendingWidget)?.configure == null) return finishAdding()
        try {
            host.startAppWidgetConfigureActivityForResult(activity, pendingWidget, 0, REQUEST_SET_UP, null)
        } catch (e: ActivityNotFoundException) {
            finishAdding()
        } catch (e: SecurityException) {
            cancelAdding()
            Toast.makeText(activity, R.string.cannot_open, Toast.LENGTH_SHORT).show()
        }
    }

    fun onResult(request: Int, result: Int) {
        if (pendingPage == null || (request != REQUEST_BIND && request != REQUEST_SET_UP)) return
        when {
            result != Activity.RESULT_OK -> cancelAdding()
            request == REQUEST_BIND -> setUp()
            else -> finishAdding()
        }
    }

    private fun finishAdding() {
        val page = pendingPage ?: return
        pendingPage = null
        add(page, APP_WIDGET + pendingWidget)
        onPagesChanged(page)
    }

    private fun cancelAdding() {
        pendingPage = null
        host.deleteAppWidgetId(pendingWidget)
    }
}
