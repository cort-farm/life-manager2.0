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
 * Focus against rest.
 *
 * A running session earns focus, a paused one earns rest, and a pause is counted once. The
 * awkward cases are the ones that used to lose data: a pause that outlives the process, a
 * session left paused when the app is closed, and finishing while paused.
 */
class FocusRestTest {

    /** Stands in for the SharedPreferences file, and survives being "killed". */
    private class FakeStore : FocusSessionStore {
        var saved: FocusSession? = null
        override fun read(): FocusSession? = saved
        override fun write(session: FocusSession?) {
            saved = session
        }
    }

    private var now = 1_700_000_000_000L
    private val minute = 60_000L

    private fun tracker(store: FocusSessionStore = FakeStore()) =
        FocusSessionTracker(store, clock = { now })

    @Test
    fun runningEarnsFocusAndPausedEarnsRest() {
        val tracker = tracker()
        tracker.start("STUDY", 60)

        now += 10 * minute
        assertEquals(10 * minute, tracker.elapsedMs())
        assertEquals(0L, tracker.restMs())

        tracker.pause()
        now += 5 * minute
        assertEquals(10 * minute, tracker.elapsedMs())
        assertEquals(5 * minute, tracker.restMs())

        tracker.resume()
        now += 20 * minute
        assertEquals(30 * minute, tracker.elapsedMs())
        assertEquals(5 * minute, tracker.restMs())
    }

    @Test
    fun aPauseIsCountedOnceEvenWhenBothSurfacesTapIt() {
        val tracker = tracker()
        tracker.start("WORK", 0)
        now += minute

        tracker.pause()
        tracker.pause()
        tracker.pause()

        val session = tracker.session!!
        assertEquals(1, session.pauseCount)
        now += 3 * minute
        // Three pause calls must not mean three overlapping rest spans.
        assertEquals(3 * minute, tracker.restMs())
    }

    @Test
    fun resumingClosesTheRestSpanAndKeepsIt() {
        val tracker = tracker()
        tracker.start("STUDY", 0)
        now += 2 * minute
        tracker.pause()
        now += 4 * minute
        tracker.resume()

        now += 6 * minute
        tracker.pause()
        now += minute

        val session = tracker.session!!
        assertEquals(2, session.pauseCount)
        assertEquals(5 * minute, tracker.restMs())
        assertEquals(8 * minute, tracker.elapsedMs())
    }

    @Test
    fun finishingWhilePausedKeepsTheOpenRestSpan() {
        val tracker = tracker()
        tracker.start("STUDY", 0)
        now += 10 * minute
        tracker.pause()
        now += 7 * minute

        val finished = tracker.finish()

        assertNotNull(finished)
        assertEquals(10 * minute, finished!!.durationMs)
        assertEquals(7 * minute, finished.restMs)
        assertEquals(1, finished.pauseCount)
        assertNull("finishing twice must not save twice", tracker.finish())
    }

    @Test
    fun aPauseThatOutlivesTheProcessIsStillMeasured() {
        val store = FakeStore()
        val first = tracker(store)
        first.start("LEARNING", 0)
        now += 5 * minute
        first.pause()
        now += 2 * minute

        // The process is killed here. A new tracker reads the same file back.
        val second = tracker(store)
        assertFalse(second.session!!.isRunning)
        // The pause kept running while the app was gone, and that is rest.
        assertEquals(2 * minute, second.restMs())
        now += 8 * minute
        assertEquals(10 * minute, second.restMs())
        assertEquals(5 * minute, second.elapsedMs())

        second.resume()
        now += 3 * minute
        val finished = second.finish()!!
        assertEquals(8 * minute, finished.durationMs)
        assertEquals(10 * minute, finished.restMs)
        assertEquals(1, finished.pauseCount)
    }

    @Test
    fun aSessionLeftPausedAtTheEndStillSavesItsFocus() {
        val store = FakeStore()
        val first = tracker(store)
        first.start("STUDY", 30)
        now += 12 * minute
        first.pause()

        // Reopened much later: the session is still paused, focus is untouched.
        now += 60 * minute
        val second = tracker(store)
        assertTrue(second.session != null)
        assertEquals(12 * minute, second.elapsedMs())
        assertEquals(60 * minute, second.restMs())

        val finished = second.finish()!!
        assertEquals(12 * minute, finished.durationMs)
        assertEquals(60 * minute, finished.restMs)
    }

    @Test
    fun anAccidentalTapIsStillNotSaved() {
        val tracker = tracker()
        tracker.start("STUDY", 0)
        now += 500
        assertNull(tracker.finish())
    }
}
