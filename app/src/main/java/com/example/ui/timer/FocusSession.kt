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
    val segmentStartedAt: Long? = null,
    /** Rest already counted by pauses that ended when the session resumed. */
    val accumulatedRestMs: Long = 0L,
    /** Wall clock when the current pause began, or null while the session is running. */
    val restStartedAt: Long? = null,
    /** How many times he paused. A pause counts once, on the way into it. */
    val pauseCount: Int = 0
) {
    val isRunning: Boolean get() = segmentStartedAt != null

    /** Total time focused so far, pauses excluded. */
    fun elapsedMs(now: Long): Long {
        val segment = segmentStartedAt?.let { (now - it).coerceAtLeast(0L) } ?: 0L
        return (accumulatedMs + segment).coerceAtLeast(0L)
    }

    /**
     * Total rest so far, including the pause still open right now.
     *
     * The open span is measured from the wall clock rather than counted by a ticker, so a pause
     * that outlives the screen, the process or a phone restart is still measured correctly when
     * the session comes back.
     */
    fun restMs(now: Long): Long {
        val open = restStartedAt?.let { (now - it).coerceAtLeast(0L) } ?: 0L
        return (accumulatedRestMs + open).coerceAtLeast(0L)
    }

    fun paused(now: Long): FocusSession {
        // Pausing a session that is already paused must not start a second rest span or count
        // a second pause: the notification and the screen can both be tapped.
        if (!isRunning) return this
        return copy(
            accumulatedMs = elapsedMs(now),
            segmentStartedAt = null,
            restStartedAt = now,
            pauseCount = pauseCount + 1
        )
    }

    fun resumed(now: Long): FocusSession {
        if (isRunning) return this
        return copy(
            accumulatedMs = elapsedMs(now),
            segmentStartedAt = now,
            // Close the open rest span so the rest he already took is kept.
            accumulatedRestMs = restMs(now),
            restStartedAt = null
        )
    }

    /** What to save when the session ends, or null when it was too short to count. */
    fun finished(now: Long, minimumMs: Long = MINIMUM_MS): FinishedSession? {
        val total = elapsedMs(now)
        if (total < minimumMs) return null
        return FinishedSession(
            typeName = typeName,
            goalMinutes = goalMinutes,
            durationMs = total,
            startedAt = startedAt,
            // Finishing while paused closes the open rest span instead of dropping it.
            restMs = restMs(now),
            pauseCount = pauseCount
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
    /** Focus only: paused spans are excluded. */
    val durationMs: Long,
    val startedAt: Long,
    /** Total time spent paused, including a pause that was still open at the end. */
    val restMs: Long = 0L,
    val pauseCount: Int = 0
)
