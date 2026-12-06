package com.example

import com.example.model.SurveyFrequency
import com.example.model.WeekStatus
import com.example.util.DateTimeUtils
import com.example.util.GoalProgress
import com.example.util.SurveySchedule
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pure logic added with the fixes: reminder times, week locking and survey repetition. */
class NewLogicTest {

    @Test
    fun reminderTimesAreReadInEveryShapeTheUserMayType() {
        assertEquals("08:30", DateTimeUtils.normalizeHourMinute("8:30"))
        assertEquals("08:30", DateTimeUtils.normalizeHourMinute("08:30"))
        assertEquals("08:30", DateTimeUtils.normalizeHourMinute(" 08:30 "))
        // Arabic-Indic digits, as the Arabic keyboard produces them.
        assertEquals("08:30", DateTimeUtils.normalizeHourMinute("\u0660\u0668:\u0663\u0660"))
        // The 12-hour forms.
        assertEquals("20:30", DateTimeUtils.normalizeHourMinute("8:30 \u0645"))
        assertEquals("08:30", DateTimeUtils.normalizeHourMinute("8:30 AM"))
        assertEquals("00:15", DateTimeUtils.normalizeHourMinute("12:15 AM"))
        assertEquals("12:15", DateTimeUtils.normalizeHourMinute("12:15 PM"))
        // A 24-hour time without the colon, and a bare hour.
        assertEquals("20:30", DateTimeUtils.normalizeHourMinute("2030"))
        assertEquals("08:00", DateTimeUtils.normalizeHourMinute("8"))
    }

    @Test
    fun impossibleTimesAreRejectedInsteadOfSilentlyDropped() {
        assertNull(DateTimeUtils.normalizeHourMinute("25:00"))
        assertNull(DateTimeUtils.normalizeHourMinute("8:70"))
        assertNull(DateTimeUtils.normalizeHourMinute(""))
        assertNull(DateTimeUtils.normalizeHourMinute(null))
        assertNull(DateTimeUtils.normalizeHourMinute("\u0648\u0642\u062a"))
    }

    @Test
    fun aWeekStaysEditableUntilSomethingIsTickedInIt() {
        assertTrue(GoalProgress.canEditWeek(WeekStatus.ACTIVE, hasProgress = true))
        assertTrue(GoalProgress.canEditWeek(WeekStatus.LOCKED, hasProgress = false))
        assertTrue(GoalProgress.canEditWeek(WeekStatus.ENDED, hasProgress = false))
        assertFalse(GoalProgress.canEditWeek(WeekStatus.ENDED, hasProgress = true))
        assertFalse(GoalProgress.canEditWeek(WeekStatus.LOCKED, hasProgress = true))
    }

    @Test
    fun aSurveyIsDueAgainOnlyAfterItsWholePeriod() {
        val answered = date(2026, Calendar.MARCH, 10, 9, 0)
        val hour = 3_600_000L
        val day = 24 * hour

        assertFalse(SurveySchedule.isDue(SurveyFrequency.DAILY, answered, answered + hour))
        assertTrue(SurveySchedule.isDue(SurveyFrequency.DAILY, answered, answered + day))
        assertFalse(SurveySchedule.isDue(SurveyFrequency.WEEKLY, answered, answered + 3 * day))
        assertTrue(SurveySchedule.isDue(SurveyFrequency.WEEKLY, answered, answered + 8 * day))
        assertFalse(SurveySchedule.isDue(SurveyFrequency.MONTHLY, answered, answered + 20 * day))
        assertTrue(SurveySchedule.isDue(SurveyFrequency.MONTHLY, answered, answered + 40 * day))
        assertFalse(SurveySchedule.isDue(SurveyFrequency.YEARLY, answered, answered + 300 * day))
        assertTrue(SurveySchedule.isDue(SurveyFrequency.YEARLY, answered, answered + 400 * day))
    }

    @Test
    fun aSurveyNeverAnsweredIsDueRightAway() {
        val now = date(2026, Calendar.MARCH, 10, 9, 0)
        assertTrue(SurveySchedule.isDue(SurveyFrequency.DAILY, null, now))
        assertTrue(SurveySchedule.isDue(SurveyFrequency.YEARLY, null, now))
    }

    private fun date(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
}
