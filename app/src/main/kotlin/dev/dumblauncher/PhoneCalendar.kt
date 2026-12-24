package dev.dumblauncher

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** One event, or one day's turn of a repeating one. Days are numbers, like those of habits. */
data class Event(
    val id: Long,
    val title: String,
    val start: Long,
    val end: Long,
    val allDay: Boolean,
    val firstDay: Long,
    val lastDay: Long,
    val color: Int,
)

data class CalendarInfo(val id: Long, val name: String, val account: String, val isGoogle: Boolean, val isPrimary: Boolean)

/** All-day events first, then by time. */
fun eventsOn(day: Long, events: List<Event>): List<Event> =
    events.filter { day in it.firstDay..it.lastDay }.sortedWith(compareBy({ !it.allDay }, { it.start }))

/** Where new events go: the user's choice if it still exists, else their main Google calendar. */
fun pickCalendar(calendars: List<CalendarInfo>, chosen: Long): CalendarInfo? =
    calendars.find { it.id == chosen }
        ?: calendars.sortedWith(compareBy({ !it.isGoogle }, { !it.isPrimary })).firstOrNull()

/**
 * The calendars this phone already syncs, Google Calendar included. Nothing here uses the internet: the phone's own
 * sync brings events in and sends new ones out. Every call reads storage, so keep them off the main thread.
 */
class PhoneCalendar(private val context: Context) {
    private val resolver = context.contentResolver

    val isAllowed get() = PERMISSIONS.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    /** Events shown in the user's calendar app, without the ones they declined. */
    fun events(from: LocalDate, to: LocalDate): List<Event> {
        val uri = Instances.CONTENT_BY_DAY_URI.buildUpon()
            .appendPath("${from.toEpochDay() + JULIAN_OFFSET}")
            .appendPath("${to.toEpochDay() + JULIAN_OFFSET}")
            .build()
        val columns = arrayOf(
            Instances.EVENT_ID, Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY,
            Instances.START_DAY, Instances.END_DAY, Instances.DISPLAY_COLOR,
        )
        val shown = "${Instances.VISIBLE} = 1 AND ${Instances.SELF_ATTENDEE_STATUS} != " +
            "${android.provider.CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED}"
        val events = mutableListOf<Event>()
        resolver.query(uri, columns, shown, null, null)?.use {
            while (it.moveToNext()) {
                events += Event(
                    it.getLong(0), it.getString(1).orEmpty(), it.getLong(2), it.getLong(3), it.getInt(4) == 1,
                    it.getLong(5) - JULIAN_OFFSET, it.getLong(6) - JULIAN_OFFSET, it.getInt(7),
                )
            }
        }
        return events
    }

    /** The calendars the user may add events to. */
    fun writable(): List<CalendarInfo> {
        val columns = arrayOf(
            Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME, Calendars.ACCOUNT_TYPE, Calendars.IS_PRIMARY,
        )
        val allowed = "${Calendars.VISIBLE} = 1 AND ${Calendars.CALENDAR_ACCESS_LEVEL} >= ${Calendars.CAL_ACCESS_CONTRIBUTOR}"
        val calendars = mutableListOf<CalendarInfo>()
        resolver.query(Calendars.CONTENT_URI, columns, allowed, null, null)?.use {
            while (it.moveToNext()) {
                calendars += CalendarInfo(
                    it.getLong(0), it.getString(1).orEmpty(), it.getString(2).orEmpty(),
                    it.getString(3) == "com.google", it.getInt(4) == 1,
                )
            }
        }
        return calendars
    }

    /** Adds an hour-long event, or an all-day one if [time] is null. */
    fun add(calendar: Long, title: String, day: LocalDate, time: LocalTime?): Boolean {
        val zone = if (time == null) ZoneOffset.UTC else ZoneId.systemDefault() // All-day events are kept in UTC.
        val start = day.atTime(time ?: LocalTime.MIDNIGHT).atZone(zone)
        val end = if (time == null) start.plusDays(1) else start.plusHours(1)
        val values = ContentValues().apply {
            put(Events.CALENDAR_ID, calendar)
            put(Events.TITLE, title)
            put(Events.DTSTART, start.toInstant().toEpochMilli())
            put(Events.DTEND, end.toInstant().toEpochMilli())
            put(Events.ALL_DAY, if (time == null) 1 else 0)
            put(Events.EVENT_TIMEZONE, if (time == null) "UTC" else zone.id)
        }
        return resolver.insert(Events.CONTENT_URI, values) != null
    }

    companion object {
        val PERMISSIONS = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

        /** Android counts these days from 4713 BC, the rest of the app from 1970. */
        private const val JULIAN_OFFSET = 2_440_588L

        fun uriOf(event: Event): Uri = ContentUris.withAppendedId(Events.CONTENT_URI, event.id)
    }
}

fun timeOf(millis: Long): LocalTime = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime()
