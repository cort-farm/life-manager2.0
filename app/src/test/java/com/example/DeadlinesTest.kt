package com.example

import com.example.model.Task
import com.example.model.TaskKind
import com.example.ui.calendar.Deadlines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** A deadline is a moment of its own: it decides lateness, the scheduled hour does not. */
class DeadlinesTest {

    private val todayStart = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    private val yesterday = todayStart - 24 * 60 * 60 * 1000L

    private fun at(hour: Int, minute: Int = 0, day: Long = todayStart): Long =
        Calendar.getInstance().apply {
            timeInMillis = day
            set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute)
        }.timeInMillis

    private fun task(
        time: String?,
        day: Long = todayStart,
        deadline: Long? = null,
        completed: Boolean = false,
        kind: TaskKind = TaskKind.TASK
    ) = Task(
        id = "t",
        title = "مراجعة",
        dueDate = day,
        dueTime = time,
        deadlineAt = deadline,
        isCompleted = completed,
        kind = kind
    )

    @Test
    fun anHourThatPassedIsNotLateWhileItsDeadlineIsAhead() {
        val entry = task(time = "08:00", deadline = at(20))
        assertFalse(Deadlines.isLate(entry, now = at(10), todayStart = todayStart))
    }

    @Test
    fun onceTheDeadlinePassesItIsLate() {
        val entry = task(time = "08:00", deadline = at(9))
        assertTrue(Deadlines.isLate(entry, now = at(10), todayStart = todayStart))
    }

    @Test
    fun withoutADeadlineTheOldRuleStands() {
        // Yesterday's hour has passed: late. Today's has not: still fine.
        assertTrue(
            Deadlines.isLate(task(time = "09:00", day = yesterday), at(10), todayStart)
        )
        assertFalse(Deadlines.isLate(task(time = "09:00"), at(10), todayStart))
    }

    @Test
    fun anUntimedEntryIsLateByItsDeadlineAlone() {
        assertTrue(
            Deadlines.isLate(task(time = null, deadline = at(9)), at(10), todayStart)
        )
        assertFalse(
            Deadlines.isLate(task(time = null, deadline = at(20)), at(10), todayStart)
        )
        // Nothing to be late for when there is no hour and no deadline.
        assertFalse(Deadlines.isLate(task(time = null), at(10), todayStart))
    }

    @Test
    fun aFinishedEntryAndAnOccasionAreNeverLate() {
        assertFalse(
            Deadlines.isLate(task(time = "08:00", deadline = at(9), completed = true), at(10), todayStart)
        )
        assertFalse(
            Deadlines.isLate(
                task(time = "08:00", deadline = at(9), kind = TaskKind.OCCASION),
                at(10),
                todayStart
            )
        )
    }

    @Test
    fun theDeadlineIsWrittenAsATime() {
        assertEquals("آخر معاد 20:00", Deadlines.label(task(time = "08:00", deadline = at(20)), true))
        assertEquals(null, Deadlines.label(task(time = "08:00"), true))
    }
}
