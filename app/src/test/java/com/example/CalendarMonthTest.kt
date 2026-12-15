package com.example

import com.example.ui.calendar.CalendarMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * The month grid behind the schedule tab. The grid has to start on Saturday, cover the whole
 * month, and never change height, or the calendar jumps as he pages through months.
 */
class CalendarMonthTest {

    private fun day(year: Int, month: Int, dayOfMonth: Int): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month, dayOfMonth)
        }.timeInMillis

    private fun calendarOf(timestamp: Long) = Calendar.getInstance().apply { timeInMillis = timestamp }

    @Test
    fun theGridStartsOnASaturday() {
        val grid = CalendarMonth.grid(day(2026, Calendar.DECEMBER, 16))
        assertEquals(CalendarMonth.CELLS, grid.size)
        assertEquals(Calendar.SATURDAY, calendarOf(grid.first()).get(Calendar.DAY_OF_WEEK))
    }

    @Test
    fun theGridCoversTheWholeMonthAndKeepsSixWeeks() {
        // December 2026 starts on a Tuesday and has 31 days.
        val grid = CalendarMonth.grid(day(2026, Calendar.DECEMBER, 16))
        val inMonth = grid.filter { CalendarMonth.isSameMonth(it, day(2026, Calendar.DECEMBER, 1)) }
        assertEquals(31, inMonth.size)
        assertEquals(1, CalendarMonth.dayOfMonth(inMonth.first()))
        assertEquals(31, CalendarMonth.dayOfMonth(inMonth.last()))
        // February in a non-leap year is the shortest case: still six full weeks.
        val february = CalendarMonth.grid(day(2026, Calendar.FEBRUARY, 10))
        assertEquals(42, february.size)
        assertEquals(28, february.count { CalendarMonth.isSameMonth(it, day(2026, Calendar.FEBRUARY, 1)) })
    }

    @Test
    fun pagingMonthsFromTheThirtyFirstDoesNotSkipAMonth() {
        val january31 = day(2027, Calendar.JANUARY, 31)
        val february = CalendarMonth.addMonths(january31, 1)
        assertEquals(Calendar.FEBRUARY, calendarOf(february).get(Calendar.MONTH))
        val backAgain = CalendarMonth.addMonths(february, -1)
        assertEquals(Calendar.JANUARY, calendarOf(backAgain).get(Calendar.MONTH))
    }

    @Test
    fun titlesReadInBothLanguages() {
        val december = day(2026, Calendar.DECEMBER, 16)
        assertEquals("ديسمبر 2026", CalendarMonth.monthTitle(december, isArabic = true))
        assertEquals("December 2026", CalendarMonth.monthTitle(december, isArabic = false))
        // 16 December 2026 is a Wednesday.
        assertEquals("الأربعاء 16 ديسمبر", CalendarMonth.dayTitle(december, isArabic = true))
        assertEquals("Wednesday 16 December", CalendarMonth.dayTitle(december, isArabic = false))
    }

    @Test
    fun sameDayIgnoresTheTimeOfDay() {
        val morning = day(2026, Calendar.DECEMBER, 16) + 8 * 60 * 60 * 1000L
        val evening = day(2026, Calendar.DECEMBER, 16) + 21 * 60 * 60 * 1000L
        assertTrue(CalendarMonth.isSameDay(morning, evening))
        assertFalse(CalendarMonth.isSameDay(morning, evening + 24 * 60 * 60 * 1000L))
    }

    @Test
    fun theWeekStartsOnSaturdayInBothLanguages() {
        assertEquals(listOf("س", "ح", "ن", "ث", "ر", "خ", "ج"), CalendarMonth.weekdayLabels(isArabic = true))
        assertEquals(7, CalendarMonth.weekdayLabels(isArabic = false).size)
    }
}
