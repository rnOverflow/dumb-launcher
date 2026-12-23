package dev.dumblauncher

import android.content.Context
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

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
        prefs.edit().putStringSet("todosDone", todosDone - ids).apply()
    }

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
