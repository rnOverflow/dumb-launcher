package dev.dumblauncher

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process

private const val HOUR = 60 * 60_000L
const val DAY = 24 * HOUR
private const val REST = 4 * HOUR
private const val APPS_SHOWN = 5

data class AppTime(val name: String, val minutes: Int)

/**
 * A day as the user lives it: from logging on after waking up to logging off, 24 hours at most.
 * The running day has no [end] yet. [phone] is null while the user hasn't let the app see app times.
 */
data class DayLog(
    val start: Long,
    val end: Long = 0,
    val quote: String = "",
    val todos: List<String> = emptyList(),
    val habits: List<String> = emptyList(),
    val focused: Int = 0,
    val phone: Int? = null,
    val apps: List<AppTime> = emptyList(),
) {
    val isRunning get() = end == 0L

    fun length(now: Long): Long = ((if (isRunning) now else end) - start).coerceIn(0, DAY)

    /** How much of the 24 hours has been used. */
    fun percent(now: Long): Int = (length(now) * 100 / DAY).toInt()

    fun encode(): String = encodeItems(
        listOf(Item("start", "$start"), Item("end", "$end"), Item("quote", quote), Item("focused", "$focused")) +
            todos.map { Item("todo", it) } + habits.map { Item("habit", it) } +
            listOfNotNull(phone?.let { Item("phone", "$it") }) + apps.map { Item("app", "${it.minutes} ${it.name}") },
    )

    companion object {
        fun decode(text: String): DayLog {
            val lines = decodeItems(text).groupBy({ it.id }, { it.name })
            fun one(id: String) = lines[id]?.first()
            fun all(id: String) = lines[id].orEmpty()
            return DayLog(
                one("start")!!.toLong(), one("end")!!.toLong(), one("quote")!!, all("todo"), all("habit"),
                one("focused")!!.toInt(), one("phone")?.toInt(),
                all("app").map { AppTime(it.substringAfter(' '), it.substringBefore(' ').toInt()) },
            )
        }
    }
}

/**
 * When to ask whether the user is up: once 24 hours have passed, or after a few hours of rest if they logged off
 * themselves, so that a look at the phone in bed doesn't start a new day.
 */
fun nextAsk(today: DayLog?, last: DayLog?, snoozedUntil: Long): Long {
    if (today != null) return today.start + DAY
    val rested = if (last == null) 0 else last.end + if (last.length(0) == DAY) 0 else REST
    return maxOf(rested, snoozedUntil)
}

/** At [time], [app] came to the front, or, when null, whatever was there left it. */
data class AppEvent(val time: Long, val app: String?)

/** Milliseconds each app was in front between [from] and [to]. */
fun timePerApp(events: List<AppEvent>, from: Long, to: Long): Map<String, Long> {
    val total = mutableMapOf<String, Long>()
    (events + AppEvent(to, null)).zipWithNext { event, next ->
        val time = minOf(next.time, to) - maxOf(event.time, from)
        if (event.app != null && time > 0) total.merge(event.app, time, Long::plus)
    }
    return total
}

/** Starts and ends the user's days, and adds up what they did in them. */
class Days(private val app: LauncherApplication, private val settings: Settings) {
    val canSeeApps: Boolean
        get() {
            @Suppress("DEPRECATION")
            val mode = app.getSystemService(AppOpsManager::class.java)
                .checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName)
            return mode == AppOpsManager.MODE_ALLOWED
        }

    fun nextAsk() = nextAsk(settings.today, settings.days().lastOrNull(), settings.snoozedUntil)

    fun logOn(at: Long) {
        app.quotes.startDay()
        settings.today = DayLog(at, quote = app.quotes.current)
    }

    fun logOff() = end(System.currentTimeMillis())

    /** Ends a day the user forgot to log off from. */
    fun endIfOver() {
        val limit = (settings.today ?: return).start + DAY
        if (System.currentTimeMillis() >= limit) end(limit)
    }

    private fun end(at: Long) {
        val today = settings.today ?: return
        val log = today.copy(end = at.coerceIn(today.start + 1, today.start + DAY))
        settings.saveDay(log)
        settings.today = null
        app.background.execute { saveApps(log) }
    }

    /** Android forgets app times after some days, so they are kept with the day. */
    fun saveApps(log: DayLog): DayLog {
        val known = withApps(log)
        if (known != log && !known.isRunning) settings.saveDay(known)
        return known
    }

    /** Adds the app times if they can be known. Slow, so keep it off the main thread. */
    private fun withApps(log: DayLog): DayLog {
        val now = System.currentTimeMillis()
        val isOld = !log.isRunning && now - log.end > 3 * DAY
        if (log.phone != null || isOld || !canSeeApps) return log
        val end = if (log.isRunning) now else log.end
        val names = Apps(app, settings).load().associate { it.key.substringBefore('/') to it.label }
        val times = timePerApp(events(log.start, end), log.start, end).filterKeys { it in names }
        return log.copy(
            phone = minutes(times.values.sum()),
            apps = times.map { (name, time) -> AppTime(names.getValue(name), minutes(time)) }
                .filter { it.minutes > 0 }.sortedByDescending { it.minutes }.take(APPS_SHOWN),
        )
    }

    private fun minutes(time: Long) = ((time + 30_000) / 60_000).toInt()

    /** Starts a little early, to catch an app that was already open. */
    private fun events(from: Long, to: Long): List<AppEvent> {
        val found = mutableListOf<AppEvent>()
        val events = app.getSystemService(UsageStatsManager::class.java).queryEvents(from - 3 * HOUR, to) ?: return found
        val event = UsageEvents.Event()
        var front: String? = null
        while (events.getNextEvent(event)) when (event.eventType) {
            UsageEvents.Event.ACTIVITY_RESUMED -> {
                front = event.className
                found += AppEvent(event.timeStamp, event.packageName)
            }
            UsageEvents.Event.ACTIVITY_PAUSED -> if (event.className == front) found += AppEvent(event.timeStamp, null)
            UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.DEVICE_SHUTDOWN ->
                found += AppEvent(event.timeStamp, null)
        }
        return found
    }
}

/** The time of day in the phone's own style. */
fun Context.clockTime(time: Long): String =
    android.text.format.DateFormat.getTimeFormat(this).format(java.util.Date(time))
