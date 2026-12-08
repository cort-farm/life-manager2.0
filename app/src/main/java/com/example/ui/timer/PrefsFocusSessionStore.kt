package com.example.ui.timer

import android.content.Context
import android.content.SharedPreferences

/**
 * Keeps the running session on disk, so it survives the activity, the process being killed and
 * a phone restart. The timer screen and the foreground service both go through the same file,
 * which is why the session keeps counting while neither of them is alive.
 */
class PrefsFocusSessionStore(context: Context) : FocusSessionStore {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun read(): FocusSession? {
        if (!prefs.getBoolean(KEY_ACTIVE, false)) return null
        val typeName = prefs.getString(KEY_TYPE, null) ?: return null
        val segmentStart = prefs.getLong(KEY_SEGMENT_START, 0L)
        // Absent keys read as 0 / null, so a session saved by an older build still restores.
        val restStart = prefs.getLong(KEY_REST_START, 0L)
        return FocusSession(
            typeName = typeName,
            goalMinutes = prefs.getInt(KEY_GOAL_MINUTES, 0),
            startedAt = prefs.getLong(KEY_STARTED_AT, 0L),
            accumulatedMs = prefs.getLong(KEY_ACCUMULATED_MS, 0L),
            segmentStartedAt = if (segmentStart > 0L) segmentStart else null,
            accumulatedRestMs = prefs.getLong(KEY_ACCUMULATED_REST_MS, 0L),
            restStartedAt = if (restStart > 0L) restStart else null,
            pauseCount = prefs.getInt(KEY_PAUSE_COUNT, 0)
        )
    }

    override fun write(session: FocusSession?) {
        val editor = prefs.edit()
        if (session == null) {
            editor.clear()
        } else {
            editor.putBoolean(KEY_ACTIVE, true)
                .putString(KEY_TYPE, session.typeName)
                .putInt(KEY_GOAL_MINUTES, session.goalMinutes)
                .putLong(KEY_STARTED_AT, session.startedAt)
                .putLong(KEY_ACCUMULATED_MS, session.accumulatedMs)
                .putLong(KEY_SEGMENT_START, session.segmentStartedAt ?: 0L)
                .putLong(KEY_ACCUMULATED_REST_MS, session.accumulatedRestMs)
                .putLong(KEY_REST_START, session.restStartedAt ?: 0L)
                .putInt(KEY_PAUSE_COUNT, session.pauseCount)
        }
        editor.apply()
    }

    private companion object {
        const val PREFS_NAME = "focus_session"
        const val KEY_ACTIVE = "active"
        const val KEY_TYPE = "type"
        const val KEY_GOAL_MINUTES = "goal_minutes"
        const val KEY_STARTED_AT = "started_at"
        const val KEY_ACCUMULATED_MS = "accumulated_ms"
        const val KEY_SEGMENT_START = "segment_start"
        const val KEY_ACCUMULATED_REST_MS = "accumulated_rest_ms"
        const val KEY_REST_START = "rest_start"
        const val KEY_PAUSE_COUNT = "pause_count"
    }
}
