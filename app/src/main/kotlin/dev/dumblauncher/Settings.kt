package dev.dumblauncher

import android.content.Context
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/** Everything the user has chosen or logged, kept on the phone only. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    // --- Apps ---

    var home: List<String>
        get() = prefs.getString("home", "")!!.split("\n").filter { it.isNotEmpty() }
        set(value) = prefs.edit().putString("home", value.joinToString("\n")).apply()

    val hidden: Set<String> get() = strings("hidden")
    val slow: Set<String> get() = strings("slow")

    fun toggleHidden(key: String) = toggle("hidden", key)
    fun toggleSlow(key: String) = toggle("slow", key)

    /** Minutes a day the user wants to spend in an app, or null for no limit. */
    fun limitOf(key: String): Int? = prefs.getInt("limit:$key", 0).takeIf { it > 0 }
    fun setLimit(key: String, minutes: Int?) =
        prefs.edit().apply { if (minutes == null) remove("limit:$key") else putInt("limit:$key", minutes) }.apply()

    fun nameOf(key: String): String? = prefs.getString("name:$key", null)

    /** A blank name goes back to the app's own name. */
    fun rename(key: String, name: String) =
        prefs.edit().putString("name:$key", name.trim().ifEmpty { null }).apply()

    // --- Habits (saved as "work" since version 1.1, so older lists carry over) ---

    var habits: List<Item>
        get() = decodeItems(prefs.getString("work", "")!!)
        set(value) = prefs.edit().putString("work", encodeItems(value)).apply()

    fun daysDone(id: String): Set<Long> = strings("log:$id").map { it.toLong() }.toSet()

    fun toggleDay(id: String, day: Long) {
        val isDone = day !in daysDone(id)
        toggle("log:$id", day.toString())
        val name = habits.find { it.id == id }?.name
        if (name != null && day == LocalDate.now().toEpochDay()) {
            updateToday { it.copy(habits = if (isDone) it.habits + name else it.habits - name) }
        }
    }

    fun colorOf(id: String): Int = prefs.getInt("color:$id", 0)
    fun setColor(id: String, color: Int) = prefs.edit().putInt("color:$id", color).apply()

    fun deleteHabit(id: String) {
        habits = habits.filter { it.id != id }
        prefs.edit().remove("log:$id").remove("color:$id").apply()
    }

    // --- To-dos ---

    var todos: List<Item>
        get() = decodeItems(prefs.getString("todos", "")!!)
        set(value) = prefs.edit().putString("todos", encodeItems(value)).apply()

    val todosDone: Set<String> get() = strings("todosDone")

    /** Also counts it for the day it was finished, which outlives the to-do itself. */
    fun toggleTodo(id: String) {
        val isDone = id !in todosDone
        toggle("todosDone", id)
        val day = if (isDone) LocalDate.now().toEpochDay() else prefs.getLong("doneOn:$id", -1)
        val edit = prefs.edit()
        if (isDone) edit.putLong("doneOn:$id", day) else edit.remove("doneOn:$id")
        if (day >= 0) edit.putInt("finished:$day", (prefs.getInt("finished:$day", 0) + if (isDone) 1 else -1).coerceAtLeast(0))
        edit.apply()
        val name = todos.find { it.id == id }?.name ?: return
        updateToday { it.copy(todos = if (isDone) it.todos + name else it.todos - name) }
    }

    fun finishedOn(day: LocalDate): Int = prefs.getInt("finished:${day.toEpochDay()}", 0)

    fun deleteTodos(ids: Set<String>) {
        todos = todos.filter { it.id !in ids }
        val edit = prefs.edit().putStringSet("todosDone", todosDone - ids)
        ids.forEach { edit.remove("due:$it").remove("doneOn:$it") }
        edit.apply()
    }

    /** The day a to-do is for, or null for any day. */
    fun dueOf(id: String): Long? = if (prefs.contains("due:$id")) prefs.getLong("due:$id", 0) else null

    fun setDue(id: String, day: Long?) =
        prefs.edit().apply { if (day == null) remove("due:$id") else putLong("due:$id", day) }.apply()

    // --- Days, from waking up to logging off ---

    /** The running day, or null while the user is logged off. */
    var today: DayLog?
        get() = prefs.getString("today", null)?.let(DayLog::decode)
        set(value) = prefs.edit().putString("today", value?.encode()).apply()

    fun updateToday(change: (DayLog) -> DayLog) {
        today = change(today ?: return)
    }

    /** The days that are over, oldest first. */
    fun days(): List<DayLog> =
        prefs.all.filterKeys { it.startsWith("day:") }.values.map { DayLog.decode(it as String) }.sortedBy { it.start }

    fun saveDay(log: DayLog) = prefs.edit().putString("day:${log.start}", log.encode()).apply()

    /** Whether to ask on the lock screen if the user is up. */
    var asksToLogOn: Boolean
        get() = prefs.getBoolean("asksToLogOn", true)
        set(value) = prefs.edit().putBoolean("asksToLogOn", value).apply()

    /** "Not yet" puts the question off until then. */
    var snoozedUntil: Long
        get() = prefs.getLong("snoozedUntil", 0)
        set(value) = prefs.edit().putLong("snoozedUntil", value).apply()

    /** When the phone was last put down after being unlocked. */
    var lastUsed: Long
        get() = prefs.getLong("lastUsed", 0)
        set(value) = prefs.edit().putLong("lastUsed", value).apply()

    /** When the user seems to have fallen asleep with the day still running, or 0. */
    var sleptAt: Long
        get() = prefs.getLong("sleptAt", 0)
        set(value) = prefs.edit().putLong("sleptAt", value).apply()

    // --- Countdowns: each block keeps its own list, with the dates saved like those of to-dos ---

    fun countdownsOf(block: String): List<Item> = decodeItems(prefs.getString("countdowns:$block", "")!!)

    fun setCountdowns(block: String, items: List<Item>) =
        prefs.edit().putString("countdowns:$block", encodeItems(items).ifEmpty { null }).apply()

    // --- Look ---

    var lookByDay: Boolean
        get() = prefs.getBoolean("lookByDay", false)
        set(value) = prefs.edit().putBoolean("lookByDay", value).apply()

    /** The look for a part of the day, or for the whole day. A part starts out like the whole day. */
    fun lookOf(part: DayPart?): Look =
        (part?.let { prefs.getString("look:$it", null) } ?: prefs.getString("look", null))?.let(Look::decode) ?: Look()

    fun setLook(part: DayPart?, look: Look) =
        prefs.edit().putString(if (part == null) "look" else "look:$part", look.encode()).apply()

    var sidewaysClock: Boolean
        get() = prefs.getBoolean("sidewaysClock", true)
        set(value) = prefs.edit().putBoolean("sidewaysClock", value).apply()

    // --- Home page ---

    fun appFor(gesture: Gesture): String? = prefs.getString("gesture:$gesture", null)
    fun setAppFor(gesture: Gesture, key: String?) = prefs.edit().putString("gesture:$gesture", key).apply()

    fun shows(extra: HomeExtra): Boolean = prefs.getBoolean("extra:$extra", extra.isShownAtFirst)
    fun setShown(extra: HomeExtra, shown: Boolean) = prefs.edit().putBoolean("extra:$extra", shown).apply()

    // --- Backup ---

    /** Leaves out what only means something on this phone right now. */
    fun backup(): String = encodeBackup(prefs.all - setOf("focusEnd", "calendar", "lastUsed", "sleptAt"))

    /** Replaces everything. */
    fun restore(saved: Map<String, Any>) {
        val edit = prefs.edit().clear()
        for ((key, value) in saved) when (value) {
            is String -> edit.putString(key, value)
            is Boolean -> edit.putBoolean(key, value)
            is Int -> edit.putInt(key, value)
            is Long -> edit.putLong(key, value)
            is Set<*> -> edit.putStringSet(key, value.map { "$it" }.toSet())
        }
        edit.apply()
    }

    // --- Phone calendar ---

    /** Whether the calendar page adds events rather than to-dos. */
    var addEvents: Boolean
        get() = prefs.getBoolean("addEvents", true)
        set(value) = prefs.edit().putBoolean("addEvents", value).apply()

    /** The calendar new events go to, or -1 for the main one. */
    var calendar: Long
        get() = prefs.getLong("calendar", -1)
        set(value) = prefs.edit().putLong("calendar", value).apply()

    // --- Quotes ---

    var lockQuotes: Boolean
        get() = prefs.getBoolean("lockQuotes", true)
        set(value) = prefs.edit().putBoolean("lockQuotes", value).apply()

    var quoteIndex: Int
        get() = prefs.getInt("quoteIndex", 0)
        set(value) = prefs.edit().putInt("quoteIndex", value).apply()

    /** The day the current quote was picked for. */
    var quoteDay: Long
        get() = prefs.getLong("quoteDay", -1)
        set(value) = prefs.edit().putLong("quoteDay", value).apply()

    /** The running day remembers the quote the user chose for it. */
    fun noteQuote(quote: String) = updateToday { it.copy(quote = quote) }

    /** Fixes this phone's own shuffled order. */
    val quoteSeed: Int
        get() {
            if (!prefs.contains("quoteSeed")) prefs.edit().putInt("quoteSeed", Random.nextInt(1_000_000)).apply()
            return prefs.getInt("quoteSeed", 0)
        }

    /** The user's own quotes and the ones they kept. */
    var keptQuotes: List<Item>
        get() = decodeItems(prefs.getString("keptQuotes", "")!!)
        set(value) = prefs.edit().putString("keptQuotes", encodeItems(value)).apply()

    var quoteTurn: Int
        get() = prefs.getInt("quoteTurn", 0)
        set(value) = prefs.edit().putInt("quoteTurn", value).apply()

    /** The kept quote being shown, or null while it is one from the book. */
    var keptQuoteShown: String?
        get() = prefs.getString("keptQuoteShown", null)
        set(value) = prefs.edit().putString("keptQuoteShown", value).apply()

    // --- Weekly review ---

    fun reviewOf(monday: LocalDate): String = prefs.getString("review:${monday.toEpochDay()}", "")!!

    fun setReview(monday: LocalDate, text: String) =
        prefs.edit().putString("review:${monday.toEpochDay()}", text.ifEmpty { null }).apply()

    /** Gives everyone the weekly review page once. It can be deleted like any other. */
    fun addWeekPage() {
        if (prefs.getBoolean("weekPageAdded", false)) return
        if (pages.size < MAX_CUSTOM_PAGES) pages += Item("week", "week")
        prefs.edit().putBoolean("weekPageAdded", true).apply()
    }

    /** Puts the user's days under the weekly review once, if they still have that page. */
    fun addDaysBlock() {
        if (prefs.getBoolean("daysBlockAdded", false)) return
        if (pages.any { it.id == "week" }) setBlocks("week", blocksOf("week") + Item("days", "days"))
        prefs.edit().putBoolean("daysBlockAdded", true).apply()
    }

    // --- Pages the user adds. Everyone starts with a calendar and a quote page. ---

    var pages: List<Item>
        get() = decodeItems(prefs.getString("pages", "calendar\tcalendar\nquotes\tquotes")!!)
        set(value) = prefs.edit().putString("pages", encodeItems(value)).apply()

    /** The blocks on a page. A block's name is its type. */
    fun blocksOf(page: String): List<Item> {
        val first = when (page) {
            "calendar" -> "calendar\tcalendar"
            "quotes" -> "quotes\tquote"
            "week" -> "week\treview"
            else -> ""
        }
        return decodeItems(prefs.getString("page:$page", first)!!)
    }

    fun setBlocks(page: String, blocks: List<Item>) =
        prefs.edit().putString("page:$page", encodeItems(blocks)).apply()

    fun blockNote(id: String): String = prefs.getString("note:$id", "")!!

    fun setBlockNote(id: String, text: String) =
        prefs.edit().putString("note:$id", text.ifEmpty { null }).apply()

    // --- Notes ---

    var notes: String
        get() = prefs.getString("notes", "")!!
        set(value) = prefs.edit().putString("notes", value).apply()

    // --- Focus timer ---

    var focusLength: Int
        get() = prefs.getInt("focusLength", 25)
        set(value) = prefs.edit().putInt("focusLength", value).apply()

    /** When the running session ends, in epoch milliseconds, or 0 when none is running. */
    val focusEnd: Long get() = prefs.getLong("focusEnd", 0)

    fun startFocus(end: Long) = prefs.edit().putLong("focusEnd", end).apply()
    fun stopFocus() = prefs.edit().remove("focusEnd").apply()

    /** Logs the session if its time is up. Safe to call from both the screen and the alarm. */
    fun finishFocus() {
        val end = focusEnd
        if (end == 0L || System.currentTimeMillis() < end) return
        val day = Instant.ofEpochMilli(end).atZone(ZoneId.systemDefault()).toLocalDate()
        prefs.edit().putInt("focus:${day.toEpochDay()}", focusOn(day) + focusLength).remove("focusEnd").apply()
        updateToday { if (end in it.start..it.start + DAY) it.copy(focused = it.focused + focusLength) else it }
    }

    fun focusOn(day: LocalDate): Int = prefs.getInt("focus:${day.toEpochDay()}", 0)

    private fun strings(pref: String): Set<String> = prefs.getStringSet(pref, emptySet())!!

    private fun toggle(pref: String, value: String) {
        val current = strings(pref)
        prefs.edit().putStringSet(pref, if (value in current) current - value else current + value).apply()
    }
}
