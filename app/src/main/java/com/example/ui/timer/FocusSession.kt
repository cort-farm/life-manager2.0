package com.example.ui.timer

/**
 * A focus session that outlives the screen, the activity and the process.
 *
 * Every time in here is wall clock ([System.currentTimeMillis]), never elapsedRealtime, so the
 * elapsed time stays right after the process is killed or the phone is restarted. Nothing in
 * this file touches Android, so the arithmetic can be tested on its own.
 */
data class FocusSession(
    /** SessionType enum name: STUDY / LEARNING / WORK. */
    val typeName: String,
    val goalMinutes: Int,
    /** Wall clock of the first start, kept so the saved history row has the real start time. */
    val startedAt: Long,
    /** Time already counted by finished run segments. */
    val accumulatedMs: Long = 0L,
    /** Wall clock when the current run segment began, or null while the session is paused. */
    val segmentStartedAt: Long? = null
) {
    val isRunning: Boolean get() = segmentStartedAt != null

    /** Total time focused so far, pauses excluded. */
    fun elapsedMs(now: Long): Long {
        val segment = segmentStartedAt?.let { (now - it).coerceAtLeast(0L) } ?: 0L
        return (accumulatedMs + segment).coerceAtLeast(0L)
    }

    fun paused(now: Long): FocusSession =
        copy(accumulatedMs = elapsedMs(now), segmentStartedAt = null)

    fun resumed(now: Long): FocusSession = copy(segmentStartedAt = now)

    /** What to save when the session ends, or null when it was too short to count. */
    fun finished(now: Long, minimumMs: Long = MINIMUM_MS): FinishedSession? {
        val total = elapsedMs(now)
        if (total < minimumMs) return null
        return FinishedSession(
            typeName = typeName,
            goalMinutes = goalMinutes,
            durationMs = total,
            startedAt = startedAt
        )
    }

    companion object {
        /** Sessions shorter than this are an accidental tap and are not saved. */
        const val MINIMUM_MS = 1_000L
    }
}

/** A finished session, ready to go into the history. */
data class FinishedSession(
    val typeName: String,
    val goalMinutes: Int,
    val durationMs: Long,
    val startedAt: Long
)
