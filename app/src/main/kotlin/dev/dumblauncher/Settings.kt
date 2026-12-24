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

    fun nameOf(key: String): String? = prefs.getString("name:$key", null)

    /** A blank name goes back to the app's own name. */
    fun rename(key: String, name: String) =
        prefs.edit().putString("name:$key", name.trim().ifEmpty { null }).apply()

    // --- Habits (saved as "work" since version 1.1, so older lists carry over) ---

    var habits: List<Item>
        get() = decodeItems(prefs.getString("work", "")!!)
        set(value) = prefs.edit().putString("work", encodeItems(value)).apply()

    fun daysDone(id: String): Set<Long> = strings("log:$id").map { it.toLong() }.toSet()
    fun toggleDay(id: String, day: Long) = toggle("log:$id", day.toString())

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
    fun toggleTodo(id: String) = toggle("todosDone", id)

    fun deleteTodos(ids: Set<String>) {
        todos = todos.filter { it.id !in ids }
        val edit = prefs.edit().putStringSet("todosDone", todosDone - ids)
        ids.forEach { edit.remove("due:$it") }
        edit.apply()
    }

    /** The day a to-do is for, or null for any day. */
    fun dueOf(id: String): Long? = if (prefs.contains("due:$id")) prefs.getLong("due:$id", 0) else null

    fun setDue(id: String, day: Long?) =
        prefs.edit().apply { if (day == null) remove("due:$id") else putLong("due:$id", day) }.apply()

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

    /** Fixes this phone's own shuffled order. */
    val quoteSeed: Int
        get() {
            if (!prefs.contains("quoteSeed")) prefs.edit().putInt("quoteSeed", Random.nextInt(1_000_000)).apply()
            return prefs.getInt("quoteSeed", 0)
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
    }

    fun focusOn(day: LocalDate): Int = prefs.getInt("focus:${day.toEpochDay()}", 0)

    private fun strings(pref: String): Set<String> = prefs.getStringSet(pref, emptySet())!!

    private fun toggle(pref: String, value: String) {
        val current = strings(pref)
        prefs.edit().putStringSet(pref, if (value in current) current - value else current + value).apply()
    }
}
