package dev.dumblauncher

import android.content.Context

/** Everything the user has chosen, kept on the phone only. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    var home: List<String>
        get() = prefs.getString("home", "")!!.split("\n").filter { it.isNotEmpty() }
        set(value) = prefs.edit().putString("home", value.joinToString("\n")).apply()

    val hidden: Set<String> get() = prefs.getStringSet("hidden", emptySet())!!
    val slow: Set<String> get() = prefs.getStringSet("slow", emptySet())!!

    fun toggleHidden(key: String) = toggle("hidden", hidden, key)
    fun toggleSlow(key: String) = toggle("slow", slow, key)

    fun nameOf(key: String): String? = prefs.getString("name:$key", null)

    /** A blank name goes back to the app's own name. */
    fun rename(key: String, name: String) =
        prefs.edit().putString("name:$key", name.trim().ifEmpty { null }).apply()

    var work: List<Work>
        get() = decodeWork(prefs.getString("work", "")!!)
        set(value) = prefs.edit().putString("work", encodeWork(value)).apply()

    fun daysDone(id: String): Set<Long> =
        prefs.getStringSet("log:$id", emptySet())!!.map { it.toLong() }.toSet()

    fun toggleDay(id: String, day: Long) =
        toggle("log:$id", prefs.getStringSet("log:$id", emptySet())!!, day.toString())

    fun deleteWork(item: Work) {
        work = work - item
        prefs.edit().remove("log:${item.id}").apply()
    }

    private fun toggle(pref: String, current: Set<String>, key: String) =
        prefs.edit().putStringSet(pref, if (key in current) current - key else current + key).apply()
}
