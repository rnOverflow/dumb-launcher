package dev.dumblauncher

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import java.time.LocalDate
import java.time.ZoneId

private const val HOUR = 60 * 60_000L
const val DAY = 24 * HOUR
private const val REST = 4 * HOUR
private const val LONG_DAY = 12 * HOUR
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
    val goal: String = "",
    val isGoalDone: Boolean = false,
) {
    val isRunning get() = end == 0L

    fun length(now: Long): Long = ((if (isRunning) now else end) - start).coerceIn(0, DAY)

    /** A changed goal starts out not done. */
    fun withGoal(text: String): DayLog = text.trim().let { if (it == goal) this else copy(goal = it, isGoalDone = false) }

    /** How much of the 24 hours has been used. */
    fun percent(now: Long): Int = (length(now) * 100 / DAY).toInt()

    fun encode(): String = encodeItems(
        listOf(Item("start", "$start"), Item("end", "$end"), Item("quote", quote), Item("focused", "$focused")) +
            todos.map { Item("todo", it) } + habits.map { Item("habit", it) } +
            listOfNotNull(phone?.let { Item("phone", "$it") }) + apps.map { Item("app", "${it.minutes} ${it.name}") } +
            (if (goal.isEmpty()) emptyList() else listOf(Item("goal", goal), Item("goalDone", "$isGoalDone"))),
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
                one("goal").orEmpty(), one("goalDone").toBoolean(),
            )
        }
    }
}

/**
 * When to ask whether the user is up. After logging off, that takes a few hours of rest, so that a look at the phone
 * in bed doesn't start a new day. If they forgot to, a long day followed by hours without using the phone counts as
 * a night's sleep, if the phone was used that day at all. Otherwise it waits until the 24 hours have passed.
 */
fun nextAsk(today: DayLog?, last: DayLog?, snoozedUntil: Long, lastUsed: Long = 0): Long {
    if (today != null) {
        val over = today.start + DAY
        return if (lastUsed <= today.start) over else minOf(over, maxOf(today.start + LONG_DAY, lastUsed + REST, snoozedUntil))
    }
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

    fun nextAsk(): Long =
        if (settings.sleptAt != 0L) 0
        else nextAsk(settings.today, settings.days().lastOrNull(), settings.snoozedUntil, settings.lastUsed)

    /** Remembers when the user seems to have gone to sleep without logging off, until they log on or say they didn't. */
    fun noticeSleep() {
        if (settings.today != null && settings.sleptAt == 0L) settings.sleptAt = settings.lastUsed
    }

    /** Also ends the day before, if that is still running. */
    fun logOn(at: Long) {
        logOff()
        app.quotes.startDay()
        settings.today = DayLog(at, quote = app.quotes.current)
    }

    /** A day the user slept through the end of is over since then. */
    fun logOff() = end(if (settings.sleptAt != 0L) settings.sleptAt else System.currentTimeMillis())

    /** Ends a day the user forgot to log off from. */
    fun endIfOver() {
        val limit = (settings.today ?: return).start + DAY
        if (System.currentTimeMillis() >= limit) end(if (settings.sleptAt != 0L) settings.sleptAt else limit)
    }

    private fun end(at: Long) {
        val today = settings.today ?: return
        val log = today.copy(end = at.coerceIn(today.start + 1, today.start + DAY))
        settings.saveDay(log)
        settings.today = null
        settings.sleptAt = 0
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
        val apps = Apps(app, settings)
        val names = apps.load().filter { apps.isTimed(it) }.associate { it.key.substringBefore('/') to it.label }
        val times = timePerApp(events(log.start, end), log.start, end).filterKeys { it in names }
        return log.copy(
            phone = minutes(times.values.sum()),
            apps = times.map { (name, time) -> AppTime(names.getValue(name), minutes(time)) }
                .filter { it.minutes > 0 }.sortedByDescending { it.minutes }.take(APPS_SHOWN),
        )
    }

    /** How long an app was used since waking up, or since midnight while logged off. Slow, like the above. */
    fun minutesToday(used: App): Int? {
        if (!canSeeApps || !Apps(app, settings).isTimed(used)) return null
        val now = System.currentTimeMillis()
        val midnight = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val from = settings.today?.start?.takeIf { settings.sleptAt == 0L } ?: midnight
        return minutes(timePerApp(events(from, now), from, now)[used.key.substringBefore('/')] ?: 0)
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
