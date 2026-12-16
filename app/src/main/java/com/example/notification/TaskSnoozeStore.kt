package com.example.notification

import android.content.Context

/**
 * Which snoozes are waiting for a task, kept on the device so a snooze survives the app being
 * killed. A snooze is a reminder, not a change to the entry: the time on the grid never moves.
 */
object TaskSnoozeStore {

    /** How far a snooze pushes the reminder. */
    const val SNOOZE_MINUTES = 15
    private const val PREFS = "task_snoozes"
    private const val PREFIX = "snoozes_"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Every snooze still waiting for this task, soonest first. */
    fun pending(context: Context, taskId: String): List<Long> =
        prefs(context).getString(PREFIX + taskId, null)
            ?.split(',')
            ?.mapNotNull { it.toLongOrNull() }
            ?.sorted()
            .orEmpty()

    /**
     * The moment the next snooze should fire: fifteen minutes after the last one already queued,
     * or fifteen minutes from now when none is queued, so pressing twice stacks two snoozes.
     */
    fun nextAt(context: Context, taskId: String, now: Long): Long {
        val last = pending(context, taskId).lastOrNull() ?: now
        return maxOf(now, last) + SNOOZE_MINUTES * 60_000L
    }

    fun add(context: Context, taskId: String, at: Long) {
        val all = (pending(context, taskId) + at).sorted()
        prefs(context).edit().putString(PREFIX + taskId, all.joinToString(",")).apply()
    }

    fun remove(context: Context, taskId: String, at: Long) {
        val left = pending(context, taskId).filterNot { it == at }
        prefs(context).edit().apply {
            if (left.isEmpty()) remove(PREFIX + taskId) else putString(PREFIX + taskId, left.joinToString(","))
        }.apply()
    }

    fun clear(context: Context, taskId: String) {
        prefs(context).edit().remove(PREFIX + taskId).apply()
    }
}
