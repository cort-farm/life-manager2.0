package com.example

import com.example.model.Task
import com.example.model.TaskKind
import com.example.ui.calendar.DayLoad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * How full a day is: the union of its timed blocks, and what is left of the day's window.
 */
class DayLoadTest {

    private fun task(id: String, time: String?, duration: Int, day: Long = 0L) = Task(
        id = id,
        title = id,
        dueDate = day,
        dueTime = time,
        durationMinutes = duration
    )

    @Test
    fun sideBySideBlocksAreOneStretchOfTimeNotTwo() {
        val tasks = listOf(
            task("a", "10:00", 60),
            task("b", "10:00", 60)
        )
        // 10:00 to 11:00 once, not twice.
        assertEquals(60, DayLoad.of(tasks, isToday = false, nowMinutes = 0).scheduledMinutes)
    }

    @Test
    fun overlappingBlocksAreCountedOnce() {
        val tasks = listOf(
            task("a", "09:00", 120), // 09:00 - 11:00
            task("b", "10:00", 120)  // 10:00 - 12:00
        )
        assertEquals(180, DayLoad.of(tasks, isToday = false, nowMinutes = 0).scheduledMinutes)
    }

    @Test
    fun blocksOutsideTheWindowOnlyCountInsideIt() {
        // 06:00 - 08:00 starts before the window opens at 07:00.
        val tasks = listOf(task("a", "06:00", 120))
        assertEquals(60, DayLoad.of(tasks, isToday = false, nowMinutes = 0).scheduledMinutes)
    }

    @Test
    fun theTwoFiguresAddUpToTheWindow() {
        val tasks = listOf(task("a", "09:00", 60))
        val load = DayLoad.of(tasks, isToday = true, nowMinutes = 12 * 60)
        // One hour scheduled out of the sixteen the window holds, and the two figures add up to
        // the window whatever the clock says: the scheduled figure is the union of the blocks.
        assertEquals(60, load.scheduledMinutes)
        assertEquals(900, load.freeMinutes)
        assertEquals(
            DayLoad.WINDOW_END_MINUTES - DayLoad.WINDOW_START_MINUTES,
            load.scheduledMinutes + load.freeMinutes
        )
    }

    @Test
    fun aWindowThatIsBehindHimHasNoFreeTime() {
        val tasks = listOf(task("a", "09:00", 60))
        val load = DayLoad.of(tasks, isToday = true, nowMinutes = 23 * 60 + 30)
        assertTrue(load.windowIsOver)
        assertEquals("اليوم خلص", DayLoad.line(tasks, isToday = true, nowMinutes = 23 * 60 + 30, isArabic = true))
    }

    @Test
    fun untimedEntriesAreInNeitherFigure() {
        val tasks = listOf(
            task("a", "09:00", 60),
            task("untimed", null, 60)
        )
        assertEquals(60, DayLoad.of(tasks, isToday = false, nowMinutes = 0).scheduledMinutes)
    }

    @Test
    fun aDayWithNothingTimedHasNoLine() {
        assertNull(DayLoad.line(listOf(task("untimed", null, 60)), isToday = true, nowMinutes = 0, isArabic = true))
        assertNull(DayLoad.line(emptyList(), isToday = false, nowMinutes = 0, isArabic = true))
    }

    @Test
    fun theLineReadsScheduledAndFree() {
        val tasks = listOf(task("a", "09:00", 60), task("b", "10:00", 90))
        val line = DayLoad.line(tasks, isToday = false, nowMinutes = 0, isArabic = true)
        // 07:00 to 23:00 is 16 hours; 2h30m of it is taken, so 13h30m is free.
        assertEquals("مجدول 2س 30د · فاضي 13س 30د", line)
    }

    @Test
    fun aNewEntryStartsFromItsType() {
        assertEquals(30, DayLoad.defaultDurationFor(TaskKind.TASK))
        assertEquals(60, DayLoad.defaultDurationFor(TaskKind.OCCASION))
    }

    @Test
    fun lengthsReadTheWayHoursAreSpoken() {
        assertEquals("30د", DayLoad.lengthLabel(30, isArabic = true))
        assertEquals("2س", DayLoad.lengthLabel(120, isArabic = true))
        assertEquals("4س", DayLoad.lengthLabel(240, isArabic = true))
        assertEquals("4س 30د", DayLoad.lengthLabel(270, isArabic = true))
        assertEquals("4h 30m", DayLoad.lengthLabel(270, isArabic = false))
    }
}
