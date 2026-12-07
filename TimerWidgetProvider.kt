package com.example.focustimer

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews

/**
 * The home-screen widget. Buttons send broadcasts back to this class, which
 * updates the saved timer, schedules or cancels the end-of-timer alarm, and redraws.
 */
class TimerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        render(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TOGGLE -> toggle(context)
            ACTION_RESET -> reset(context)
            ACTION_TIME_UP -> {
                if (TimerStore.load(context).state == WidgetState.RUNNING) timeUp(context)
            }
            else -> return
        }
        render(context)
    }

    private fun toggle(context: Context) {
        val s = TimerStore.load(context)
        if (s.state == WidgetState.RUNNING) pause(context, s) else start(context, s)
    }

    private fun start(context: Context, s: Snapshot) {
        val remaining = if (s.state == WidgetState.DONE) TOTAL_MS else s.remainingMs
        val endAt = System.currentTimeMillis() + remaining
        TimerStore.save(context, Snapshot(WidgetState.RUNNING, remaining, endAt))
        scheduleAlarm(context, remaining)
    }

    private fun pause(context: Context, s: Snapshot) {
        val remaining = (s.endAt - System.currentTimeMillis()).coerceAtLeast(0L)
        cancelAlarm(context)
        TimerStore.save(context, Snapshot(WidgetState.PAUSED, remaining, 0L))
    }

    private fun reset(context: Context) {
        cancelAlarm(context)
        TimerStore.save(context, Snapshot(WidgetState.IDLE, TOTAL_MS, 0L))
    }

    private fun timeUp(context: Context) {
        TimerStore.save(context, Snapshot(WidgetState.DONE, 0L, 0L))
        Notifier.timeUp(context)
    }

    private fun render(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, TimerWidgetProvider::class.java))
        if (ids.isEmpty()) return

        val s = TimerStore.load(context)
        val views = RemoteViews(context.packageName, R.layout.widget_timer)

        if (s.state == WidgetState.RUNNING) {
            // The system counts down by itself, so the widget stays live without refreshes.
            val base = SystemClock.elapsedRealtime() + (s.endAt - System.currentTimeMillis())
            views.setChronometerCountDown(R.id.widget_chronometer, true)
            views.setChronometer(R.id.widget_chronometer, base, null, true)
            views.setViewVisibility(R.id.widget_chronometer, View.VISIBLE)
            views.setViewVisibility(R.id.widget_static, View.GONE)
        } else {
            views.setViewVisibility(R.id.widget_chronometer, View.GONE)
            views.setViewVisibility(R.id.widget_static, View.VISIBLE)
            views.setTextViewText(R.id.widget_static, formatWidgetMs(s.remainingMs))
        }

        views.setTextViewText(R.id.widget_status, statusText(s.state))
        views.setTextViewText(R.id.widget_toggle, toggleLabel(s.state))
        views.setOnClickPendingIntent(R.id.widget_toggle, broadcast(context, ACTION_TOGGLE, 1))
        views.setOnClickPendingIntent(R.id.widget_reset, broadcast(context, ACTION_RESET, 2))

        manager.updateAppWidget(ids, views)
    }

    private fun scheduleAlarm(context: Context, delayMs: Long) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        alarms.setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + delayMs,
            broadcast(context, ACTION_TIME_UP, 3)
        )
    }

    private fun cancelAlarm(context: Context) {
        context.getSystemService(AlarmManager::class.java)
            .cancel(broadcast(context, ACTION_TIME_UP, 3))
    }

    private fun broadcast(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, TimerWidgetProvider::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun statusText(state: WidgetState): String = when (state) {
        WidgetState.IDLE -> "Ready when you are"
        WidgetState.RUNNING -> "Focus time"
        WidgetState.PAUSED -> "Paused"
        WidgetState.DONE -> "Time is up. Well done."
    }

    private fun toggleLabel(state: WidgetState): String = when (state) {
        WidgetState.RUNNING -> "Pause"
        WidgetState.PAUSED -> "Resume"
        WidgetState.DONE -> "Restart"
        WidgetState.IDLE -> "Start"
    }

    private fun formatWidgetMs(ms: Long): String {
        val totalSec = (ms + 999L) / 1000L
        return "%02d:%02d".format(totalSec / 60L, totalSec % 60L)
    }

    companion object {
        const val ACTION_TOGGLE = "com.example.focustimer.widget.TOGGLE"
        const val ACTION_RESET = "com.example.focustimer.widget.RESET"
        const val ACTION_TIME_UP = "com.example.focustimer.widget.TIME_UP"
    }
}
