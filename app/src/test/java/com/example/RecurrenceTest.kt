package com.example

import androidx.compose.ui.geometry.Offset
import com.example.model.RecurrenceEnd
import com.example.model.RecurrenceType
import com.example.ui.calendar.chipDropTarget
import com.example.util.DateTimeUtils
import com.example.util.TaskRecurrence
import java.util.Calendar
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The rule behind a repeating entry: which days it falls on, where it stops, and what a day means
 * on a clock that moves twice a year.
 */
class RecurrenceTest {

    private val originalZone: TimeZone = TimeZone.getDefault()

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("Africa/Cairo"))
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(originalZone)
    }

    private fun day(year: Int, month: Int, dayOfMonth: Int, hour: Int = 0): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month, dayOfMonth, hour, 0, 0)
        }.timeInMillis

    private fun dayOfMonth(timestamp: Long): Int =
        Calendar.getInstance().apply { timeInMillis = timestamp }.get(Calendar.DAY_OF_MONTH)

    private fun monthOf(timestamp: Long): Int =
        Calendar.getInstance().apply { timeInMillis = timestamp }.get(Calendar.MONTH)

    @Test
    fun `a daily entry falls on every day`() {
        val start = day(2026, Calendar.MARCH, 1)
        val days = TaskRecurrence.occurrenceDays(
            startDay = start,
            type = RecurrenceType.DAILY,
            days = emptySet(),
            end = RecurrenceEnd.AFTER_COUNT,
            count = 5
        )
        assertEquals(5, days.size)
        assertEquals(listOf(1, 2, 3, 4, 5), days.map { dayOfMonth(it) })
    }

    @Test
    fun `chosen days only fall on the days picked`() {
        val start = day(2026, Calendar.MARCH, 1) // a Sunday
        val days = TaskRecurrence.occurrenceDays(
            startDay = start,
            type = RecurrenceType.CUSTOM,
            days = setOf(Calendar.SUNDAY, Calendar.WEDNESDAY),
            end = RecurrenceEnd.AFTER_COUNT,
            count = 4
        )
        assertEquals(listOf(1, 4, 8, 11), days.map { dayOfMonth(it) })
        days.forEach {
            val weekday = Calendar.getInstance().apply { timeInMillis = it }.get(Calendar.DAY_OF_WEEK)
            assertTrue(weekday == Calendar.SUNDAY || weekday == Calendar.WEDNESDAY)
        }
    }

    @Test
    fun `a weekly entry keeps its weekday`() {
        val start = day(2026, Calendar.MARCH, 4) // a Wednesday
        val days = TaskRecurrence.occurrenceDays(
            startDay = start,
            type = RecurrenceType.WEEKLY,
            days = emptySet(),
            end = RecurrenceEnd.AFTER_COUNT,
            count = 3
        )
        assertEquals(listOf(4, 11, 18), days.map { dayOfMonth(it) })
        days.forEach {
            assertEquals(
                Calendar.WEDNESDAY,
                Calendar.getInstance().apply { timeInMillis = it }.get(Calendar.DAY_OF_WEEK)
            )
        }
    }

    @Test
    fun `a monthly entry on the 31st skips the months without one`() {
        val start = day(2026, Calendar.JANUARY, 31)
        val days = TaskRecurrence.occurrenceDays(
            startDay = start,
            type = RecurrenceType.MONTHLY,
            days = emptySet(),
            end = RecurrenceEnd.AFTER_COUNT,
            count = 5
        )
        // January, March, May, July, August: February, April and June have no 31st, and the
        // occurrence never slides to the 1st.
        assertEquals(listOf(0, 2, 4, 6, 7), days.map { monthOf(it) })
        days.forEach { assertEquals(31, dayOfMonth(it)) }
    }

    @Test
    fun `a series that ends after a number of times holds exactly that many`() {
        val start = day(2026, Calendar.MARCH, 1)
        val days = TaskRecurrence.occurrenceDays(
            startDay = start,
            type = RecurrenceType.DAILY,
            days = emptySet(),
            end = RecurrenceEnd.AFTER_COUNT,
            count = 12
        )
        assertEquals(12, days.size)
    }

    @Test
    fun `a series that ends on a date stops on that day`() {
        val start = day(2026, Calendar.MARCH, 1)
        val until = day(2026, Calendar.MARCH, 10)
        val days = TaskRecurrence.occurrenceDays(
            startDay = start,
            type = RecurrenceType.DAILY,
            days = emptySet(),
            end = RecurrenceEnd.ON_DATE,
            untilDay = until
        )
        assertEquals(10, days.size)
        assertEquals(10, dayOfMonth(days.last()))
    }

    @Test
    fun `a series that never ends stops at the range on screen`() {
        val start = day(2026, Calendar.MARCH, 1)
        val windowEnd = day(2026, Calendar.MARCH, 31)
        val days = TaskRecurrence.occurrenceDays(
            startDay = start,
            type = RecurrenceType.DAILY,
            days = emptySet(),
            end = RecurrenceEnd.CONTINUOUS,
            windowEndDay = windowEnd
        )
        assertEquals(31, days.size)
    }

    @Test
    fun `a day keeps its wall clock across a clock change`() {
        // London puts its clocks forward on the last Sunday of March, at one in the morning.
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/London"))
        val start = day(2026, Calendar.MARCH, 26)
        val days = TaskRecurrence.occurrenceDays(
            startDay = start,
            type = RecurrenceType.DAILY,
            days = emptySet(),
            end = RecurrenceEnd.AFTER_COUNT,
            count = 12
        )
        assertEquals(12, days.size)
        // The days are a calendar day apart, so one of them is 23 or 25 hours long rather than
        // 24, and the hour he picked is still the hour it happens.
        val lengths = days.zipWithNext { a, b -> (b - a) / 3_600_000L }
        assertTrue("no clock change inside the range", lengths.any { it != 24L })
        days.forEach { day ->
            val moment = TaskRecurrence.momentOn(day, "09:30")!!
            val cal = Calendar.getInstance().apply { timeInMillis = moment }
            assertEquals(9, cal.get(Calendar.HOUR_OF_DAY))
            assertEquals(30, cal.get(Calendar.MINUTE))
        }
    }

    @Test
    fun `a deadline keeps its distance from the start across a clock change`() {
        val start = day(2026, Calendar.APRIL, 22)
        val task = com.example.model.Task(
            id = "t",
            title = "Taxes",
            dueDate = start,
            dueTime = "09:00",
            deadlineAt = TaskRecurrence.momentOn(start, "17:00")
        )
        val next = day(2026, Calendar.APRIL, 25)
        val carried = TaskRecurrence.deadlineFor(task, next)!!
        val cal = Calendar.getInstance().apply { timeInMillis = carried }
        assertEquals(17, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, cal.get(Calendar.MINUTE))
        assertEquals(25, cal.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun `an entry with no deadline carries none`() {
        val task = com.example.model.Task(id = "t", title = "No deadline", dueDate = day(2026, 4, 22))
        assertNull(TaskRecurrence.deadlineFor(task, day(2026, 4, 25)))
    }

    // ── where a week chip lands ─────────────────────────────────────────────

    @Test
    fun `a chip dropped a third of the way down lands at eight in the morning`() {
        // A day is 1440 minutes over the whole content height, so a third of the way down is
        // 08:00, snapped to the quarter hour.
        val drop = chipDropTarget(
            finger = Offset(x = 100f, y = 600f),
            contentTopLeft = Offset(x = 40f, y = 200f),
            contentWidthPx = 700f,
            contentHeightPx = 1200f,
            columns = 7,
            rtl = true,
            fromDayIndex = 0
        )
        assertEquals(480, drop.minutes)
        // Arabic reads right to left, so the column at the left edge of the grid is the last day.
        assertEquals(6, drop.dayIndex)
    }

    @Test
    fun `a chip dropped in the second column from the right is the second day in Arabic`() {
        val drop = chipDropTarget(
            finger = Offset(x = 40f + 700f - 150f, y = 200f),
            contentTopLeft = Offset(x = 40f, y = 200f),
            contentWidthPx = 700f,
            contentHeightPx = 1200f,
            columns = 7,
            rtl = true,
            fromDayIndex = 0
        )
        assertEquals(1, drop.dayIndex)
        assertEquals(0, drop.minutes)
    }

    @Test
    fun `the hour is the hour under the finger once the grid has been scrolled`() {
        // The drawn day has been scrolled up by 540 pixels, so its top now sits above the window.
        val drop = chipDropTarget(
            // The fourth column of seven, in a left-to-right layout.
            finger = Offset(x = 40f + 350f, y = 200f),
            contentTopLeft = Offset(x = 40f, y = 200f - 540f),
            contentWidthPx = 700f,
            contentHeightPx = 1440f,
            columns = 7,
            rtl = false,
            fromDayIndex = 0
        )
        // 540 pixels of a 1440-pixel day is nine hours down, and the scroll is already in the
        // day's own position rather than added on top of it.
        assertEquals(540, drop.minutes)
        assertEquals(3, drop.dayIndex)
    }
}
