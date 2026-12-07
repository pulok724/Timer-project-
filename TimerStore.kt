package com.example.focustimer

import android.content.Context

/** Where the home-screen widget's timer currently is. */
enum class WidgetState { IDLE, RUNNING, PAUSED, DONE }

/**
 * The widget's timer state.
 * [endAt] is a wall-clock time in milliseconds, used only while RUNNING.
 * [remainingMs] is used for every other state.
 */
data class Snapshot(val state: WidgetState, val remainingMs: Long, val endAt: Long)

/** Saves the widget timer to SharedPreferences so it survives widget refreshes and reboots. */
object TimerStore {

    private const val PREFS = "focus_timer_widget"
    private const val KEY_STATE = "state"
    private const val KEY_REMAINING = "remaining"
    private const val KEY_END_AT = "endAt"

    fun load(context: Context): Snapshot {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val state = try {
            WidgetState.valueOf(prefs.getString(KEY_STATE, WidgetState.IDLE.name)!!)
        } catch (e: Exception) {
            WidgetState.IDLE
        }
        return Snapshot(
            state = state,
            remainingMs = prefs.getLong(KEY_REMAINING, TOTAL_MS),
            endAt = prefs.getLong(KEY_END_AT, 0L)
        )
    }

    fun save(context: Context, snapshot: Snapshot) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_STATE, snapshot.state.name)
            .putLong(KEY_REMAINING, snapshot.remainingMs)
            .putLong(KEY_END_AT, snapshot.endAt)
            .apply()
    }
}
