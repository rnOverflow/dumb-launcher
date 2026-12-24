package dev.dumblauncher

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import java.time.LocalDate
import java.util.Locale

private const val CHANNEL = "focus"

/** Rings when a focus session ends, even if the phone is locked. */
class FocusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Settings(context).finishFocus()
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(focusChannel(context))
        manager.notify(
            1,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_foreground)
                .setContentTitle(context.getString(R.string.focus_over))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }
}

private fun focusChannel(context: Context) = NotificationChannel(
    CHANNEL, context.getString(R.string.focus), NotificationManager.IMPORTANCE_HIGH,
).apply { enableVibration(true) }

class FocusPage(private val activity: MainActivity, private val settings: Settings, private val page: View) {
    private val time: FlipView = page.findViewById(R.id.focusTime)
    private val button: TextView = page.findViewById(R.id.focusButton)
    private val lengths: LinearLayout = page.findViewById(R.id.focusLengths)
    private val alarms = activity.getSystemService(AlarmManager::class.java)
    private val tick = Runnable { refresh() }

    init {
        for (minutes in listOf(15, 25, 45, 60)) {
            val choice = activity.layoutInflater.build(R.layout.choice, lengths) as TextView
            choice.text = String.format(Locale.getDefault(), "%d", minutes)
            choice.contentDescription = minutesText(minutes)
            choice.setOnClickListener {
                settings.focusLength = minutes
                refresh()
            }
            lengths.addView(choice)
        }
        button.setOnClickListener { if (settings.focusEnd == 0L) start() else stop() }
    }

    /** Redraws, and keeps redrawing every second while a session runs. */
    fun refresh() {
        page.removeCallbacks(tick)
        settings.finishFocus()
        val left = settings.focusEnd - System.currentTimeMillis()
        val running = settings.focusEnd != 0L
        val seconds = if (running) (left + 999) / 1000 else settings.focusLength * 60L
        time.show(
            String.format(Locale.getDefault(), "%d", seconds / 60),
            String.format(Locale.getDefault(), "%02d", seconds % 60),
        )
        button.setText(if (running) R.string.stop else R.string.start)
        lengths.visibility = if (running) View.INVISIBLE else View.VISIBLE
        for (i in 0 until lengths.childCount) {
            val choice = lengths.getChildAt(i) as TextView
            val picked = choice.contentDescription == minutesText(settings.focusLength)
            choice.isSelected = picked
            choice.setTextColor(tint(if (picked) R.color.light else R.color.soft))
        }
        val today = LocalDate.now()
        page.findViewById<TextView>(R.id.focusToday).text = minutesText(settings.focusOn(today))
        page.findViewById<TextView>(R.id.focusWeek).text =
            minutesText((0L..6L).sumOf { settings.focusOn(today.minusDays(it)) })
        if (running) page.postDelayed(tick, left % 1000 + 20)
    }

    fun pause() {
        page.removeCallbacks(tick)
    }

    private fun start() {
        if (Build.VERSION.SDK_INT >= 33 &&
            activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        }
        val end = System.currentTimeMillis() + settings.focusLength * 60_000L
        settings.startFocus(end)
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, ring())
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, ring())
        }
        refresh()
    }

    private fun stop() {
        alarms.cancel(ring())
        settings.stopFocus()
        refresh()
    }

    private fun ring() = PendingIntent.getBroadcast(
        activity, 0, Intent(activity, FocusReceiver::class.java), PendingIntent.FLAG_IMMUTABLE,
    )
}
