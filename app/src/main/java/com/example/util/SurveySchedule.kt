package com.example.util

import com.example.model.SurveyFrequency
import java.util.Calendar

/**
 * When a survey is due again.
 *
 * The repetition was stored and shown but never did anything, so a daily survey stayed silent
 * forever. A survey with no answers yet is always due; otherwise it is due once a whole period
 * (day, week, month, year) has passed since the last answer.
 */
object SurveySchedule {

    /** True when the survey should be answered again now. */
    fun isDue(frequency: SurveyFrequency, lastAnsweredAt: Long?, now: Long): Boolean {
        if (lastAnsweredAt == null) return true
        return now >= nextDueAt(frequency, lastAnsweredAt)
    }

    /** The first moment the survey is due again after [lastAnsweredAt]. */
    fun nextDueAt(frequency: SurveyFrequency, lastAnsweredAt: Long): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = lastAnsweredAt }
        when (frequency) {
            SurveyFrequency.DAILY -> cal.add(Calendar.DAY_OF_YEAR, 1)
            SurveyFrequency.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, 1)
            SurveyFrequency.MONTHLY -> cal.add(Calendar.MONTH, 1)
            SurveyFrequency.YEARLY -> cal.add(Calendar.YEAR, 1)
        }
        return cal.timeInMillis
    }
}
