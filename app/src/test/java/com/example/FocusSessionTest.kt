package com.example

import com.example.ui.timer.FocusSession
import com.example.ui.timer.FocusSessionStore
import com.example.ui.timer.FocusSessionTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The running focus session: the arithmetic, what survives the process being killed, and the
 * promise that one session is saved exactly once.
 */
class FocusSessionTest {

    /** Stands in for the SharedPreferences file. */
    private class FakeStore : FocusSessionStore {
        var saved: FocusSession? = null
        var writes = 0

        override fun read(): FocusSession? = saved

        override fun write(session: FocusSession?) {
            saved = session
            writes++
        }
    }

    private var now = 1_000_000_000_000L
    private val minute = 60_000L

    private fun tracker(store: FocusSessionStore = FakeStore()) =
        FocusSessionTracker(store, clock = { now })

    @Test
    fun elapsedCountsOnlyRunningTime() {
        val tracker = tracker()
        tracker.start("STUDY", 60)

        now += 10 * minute
        assertEquals(10 * minute, tracker.elapsedMs())

        tracker.pause()
        now += 30 * minute
        // Paused time is not focus time.
        assertEquals(10 * minute, tracker.elapsedMs())

        tracker.resume()
        now += 5 * minute
        assertEquals(15 * minute, tracker.elapsedMs())
    }

    @Test
    fun aRunningSessionSurvivesTheProcessBeingKilled() {
        val store = FakeStore()
        tracker(store).start("WORK", 90)

        now += 12 * minute
        // A new process: a brand new tracker that only has the stored session to go on.
        val revived = tracker(store)

        val session = revived.session
        assertNotNull(session)
        assertTrue(session!!.isRunning)
        assertEquals("WORK", session.typeName)
        assertEquals(90, session.goalMinutes)
        assertEquals(12 * minute, revived.elapsedMs())

        // And it keeps counting, so the time spent while the process was dead is not lost.
        now += 3 * minute
        assertEquals(15 * minute, revived.elapsedMs())
    }

    @Test
    fun aPausedSessionSurvivesTheProcessBeingKilled() {
        val store = FakeStore()
        val first = tracker(store)
        first.start("LEARNING", 30)
        now += 8 * minute
        first.pause()

        now += 60 * minute
        val revived = tracker(store)
        assertNotNull(revived.session)
        assertFalse(revived.session!!.isRunning)
        // A paused session stays exactly where it was paused.
        assertEquals(8 * minute, revived.elapsedMs())
    }

    @Test
    fun finishingSavesOnceAndOnlyOnce() {
        val store = FakeStore()
        val tracker = tracker(store)
        tracker.start("STUDY", 60)
        now += 25 * minute

        val finished = tracker.finish()
        assertNotNull(finished)
        assertEquals(25 * minute, finished!!.durationMs)
        assertEquals("STUDY", finished.typeName)
        assertEquals(60, finished.goalMinutes)

        // Tapping Finish again, or the notification stopping the same session, must not save a copy.
        assertNull(tracker.finish())
        assertNull(tracker.session)
        assertNull(store.saved)
    }

    @Test
    fun aSessionUnderOneSecondIsNotSaved() {
        val store = FakeStore()
        val tracker = tracker(store)
        tracker.start("STUDY", 60)
        now += 500

        assertNull(tracker.finish())
        assertNull(tracker.session)
    }

    @Test
    fun theSavedSessionKeepsItsRealStartTime() {
        val startedAt = now
        val tracker = tracker()
        tracker.start("STUDY", 60)
        now += 5 * minute
        tracker.pause()
        now += 10 * minute
        tracker.resume()
        now += 5 * minute

        val finished = tracker.finish()
        assertNotNull(finished)
        assertEquals(startedAt, finished!!.startedAt)
        assertEquals(10 * minute, finished.durationMs)
    }

    @Test
    fun pauseAndResumeToggle() {
        val tracker = tracker()
        tracker.start("STUDY", 60)
        now += minute

        assertFalse(tracker.toggle()!!.isRunning)
        now += 5 * minute
        assertTrue(tracker.toggle()!!.isRunning)
        now += 2 * minute
        assertEquals(3 * minute, tracker.elapsedMs())
    }

    @Test
    fun aStoredSessionThatMakesNoSenseIsDropped() {
        val blankType = FakeStore().apply {
            saved = FocusSession(typeName = "  ", goalMinutes = 60, startedAt = 1L, segmentStartedAt = 1L)
        }
        assertNull(tracker(blankType).session)

        val noStart = FakeStore().apply {
            saved = FocusSession(typeName = "STUDY", goalMinutes = 60, startedAt = 0L, segmentStartedAt = 0L)
        }
        assertNull(tracker(noStart).session)
    }

    @Test
    fun aClockThatJumpsBackwardsNeverShowsNegativeTime() {
        val tracker = tracker()
        tracker.start("STUDY", 60)

        // The user moved the phone clock back: the timer shows zero, never a negative number.
        now -= 60 * minute
        assertEquals(0L, tracker.elapsedMs())
    }
}
