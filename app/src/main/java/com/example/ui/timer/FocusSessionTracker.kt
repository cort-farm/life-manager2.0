package com.example.ui.timer

/** Where the running session is kept between process starts. */
interface FocusSessionStore {
    fun read(): FocusSession?
    fun write(session: FocusSession?)
}

/**
 * Owns the single running session.
 *
 * It reads the session back from [store] the moment it is created, and writes every change
 * straight back, so nothing depends on a screen (or a ViewModel) staying alive. The clock is
 * injectable so the arithmetic can be tested without waiting.
 */
class FocusSessionTracker(
    private val store: FocusSessionStore,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    /** The session in progress, restored from storage if the process was killed. */
    var session: FocusSession? = sanitize(store.read())
        private set

    fun start(typeName: String, goalMinutes: Int): FocusSession {
        val now = clock()
        val fresh = FocusSession(
            typeName = typeName,
            goalMinutes = goalMinutes.coerceAtLeast(0),
            startedAt = now,
            accumulatedMs = 0L,
            segmentStartedAt = now
        )
        set(fresh)
        return fresh
    }

    fun pause(): FocusSession? {
        val current = session ?: return null
        if (!current.isRunning) return current
        val paused = current.paused(clock())
        set(paused)
        return paused
    }

    fun resume(): FocusSession? {
        val current = session ?: return null
        if (current.isRunning) return current
        val resumed = current.resumed(clock())
        set(resumed)
        return resumed
    }

    /** Pauses a running session, resumes a paused one. */
    fun toggle(): FocusSession? {
        val current = session ?: return null
        return if (current.isRunning) pause() else resume()
    }

    /**
     * Ends the session and clears it from storage.
     * Returns what to save; the second call returns null, so a session can never be saved twice.
     */
    fun finish(): FinishedSession? {
        val current = session ?: return null
        val finished = current.finished(clock())
        set(null)
        return finished
    }

    /** Time focused so far, pauses excluded. */
    fun elapsedMs(): Long = session?.elapsedMs(clock()) ?: 0L

    /** Time rested so far, including the pause still open. */
    fun restMs(): Long = session?.restMs(clock()) ?: 0L

    private fun set(next: FocusSession?) {
        session = next
        store.write(next)
    }

    /** Drops a stored session that no longer makes sense instead of showing a broken timer. */
    private fun sanitize(stored: FocusSession?): FocusSession? {
        if (stored == null) return null
        if (stored.typeName.isBlank()) return null
        if (stored.startedAt <= 0L) return null
        return stored.copy(
            goalMinutes = stored.goalMinutes.coerceAtLeast(0),
            accumulatedMs = stored.accumulatedMs.coerceAtLeast(0L),
            segmentStartedAt = stored.segmentStartedAt?.takeIf { it > 0L },
            accumulatedRestMs = stored.accumulatedRestMs.coerceAtLeast(0L),
            restStartedAt = stored.restStartedAt?.takeIf { it > 0L },
            pauseCount = stored.pauseCount.coerceAtLeast(0)
        )
    }
}
