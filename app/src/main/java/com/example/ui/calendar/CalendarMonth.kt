package com.example.ui.calendar

import com.example.util.DateTimeUtils
import java.util.Calendar

/**
 * The month grid the calendar draws, kept out of the composable so the arithmetic can be tested
 * without a screen.
 *
 * Weeks start on Saturday, which is the first column in an Arabic calendar and matches the day
 * picker in the habit sheet. Every month is drawn as six full weeks (42 cells) so the grid never
 * changes height as he pages through months.
 */
object CalendarMonth {

    /** Six weeks of seven days. */
    const val CELLS = 42

    private val ARABIC_MONTHS = listOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )

    private val ENGLISH_MONTHS = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    /** Saturday first, as drawn in the header row. */
    private val ARABIC_WEEKDAYS = listOf("س", "ح", "ن", "ث", "ر", "خ", "ج")
    private val ENGLISH_WEEKDAYS = listOf("S", "S", "M", "T", "W", "T", "F")

    private val ARABIC_WEEKDAY_NAMES = listOf(
        "السبت", "الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة"
    )

    private val ENGLISH_WEEKDAY_NAMES = listOf(
        "Saturday", "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday"
    )

    fun weekdayLabels(isArabic: Boolean): List<String> =
        if (isArabic) ARABIC_WEEKDAYS else ENGLISH_WEEKDAYS

    /** The first day of the month [anchor] falls in. */
    fun startOfMonth(anchor: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = anchor
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    /**
     * The 42 day-starts to draw for the month [anchor] is in: the days that fill the first week
     * before the 1st, the whole month, and the days that fill the last week after it.
     */
    fun grid(anchor: Long): List<Long> {
        val first = Calendar.getInstance().apply { timeInMillis = startOfMonth(anchor) }
        // Calendar.SUNDAY = 1 ... Calendar.SATURDAY = 7; back up to the Saturday on or before the 1st.
        val offset = (first.get(Calendar.DAY_OF_WEEK) - Calendar.SATURDAY + 7) % 7
        first.add(Calendar.DAY_OF_MONTH, -offset)
        return (0 until CELLS).map { index ->
            (first.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, index) }.timeInMillis
        }
    }

    fun addDays(day: Long, delta: Int): Long =
        (Calendar.getInstance().apply {
            timeInMillis = day
            add(Calendar.DAY_OF_MONTH, delta)
        }).timeInMillis

    /** The seven days of the week [anchor] falls in, Saturday first. */
    fun week(anchor: Long): List<Long> {
        val cal = Calendar.getInstance().apply { timeInMillis = DateTimeUtils.getStartOfDay(anchor) }
        val offset = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SATURDAY + 7) % 7
        cal.add(Calendar.DAY_OF_MONTH, -offset)
        return (0 until 7).map { index ->
            (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, index) }.timeInMillis
        }
    }

    /** "16 – 22 ديسمبر" / "16 – 22 December", with the month repeated when the week straddles two. */
    fun weekTitle(anchor: Long, isArabic: Boolean): String {
        val days = week(anchor)
        val first = Calendar.getInstance().apply { timeInMillis = days.first() }
        val last = Calendar.getInstance().apply { timeInMillis = days.last() }
        val months = if (isArabic) ARABIC_MONTHS else ENGLISH_MONTHS
        val firstMonth = months[first.get(Calendar.MONTH)]
        val lastMonth = months[last.get(Calendar.MONTH)]
        return if (first.get(Calendar.MONTH) == last.get(Calendar.MONTH)) {
            "${first.get(Calendar.DAY_OF_MONTH)} - ${last.get(Calendar.DAY_OF_MONTH)} $lastMonth"
        } else {
            "${first.get(Calendar.DAY_OF_MONTH)} $firstMonth - ${last.get(Calendar.DAY_OF_MONTH)} $lastMonth"
        }
    }

    /** The same day-of-month [delta] months away, kept on the 1st so short months cannot skip. */
    fun addMonths(anchor: Long, delta: Int): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = startOfMonth(anchor)
            add(Calendar.MONTH, delta)
        }
        return cal.timeInMillis
    }

    /** Whether the week [anchor] falls in is the week [other] falls in. */
    fun isSameWeek(anchor: Long, other: Long): Boolean =
        week(anchor).any { isSameDay(it, other) }

    fun isSameMonth(day: Long, anchor: Long): Boolean {
        val a = Calendar.getInstance().apply { timeInMillis = day }
        val b = Calendar.getInstance().apply { timeInMillis = anchor }
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.MONTH) == b.get(Calendar.MONTH)
    }

    fun isSameDay(a: Long, b: Long): Boolean =
        DateTimeUtils.getStartOfDay(a) == DateTimeUtils.getStartOfDay(b)

    fun dayOfMonth(day: Long): Int =
        Calendar.getInstance().apply { timeInMillis = day }.get(Calendar.DAY_OF_MONTH)

    /** "ديسمبر 2026" / "December 2026". Latin digits, like the rest of the app. */
    fun monthTitle(anchor: Long, isArabic: Boolean): String {
        val cal = Calendar.getInstance().apply { timeInMillis = anchor }
        val name = if (isArabic) {
            ARABIC_MONTHS[cal.get(Calendar.MONTH)]
        } else {
            ENGLISH_MONTHS[cal.get(Calendar.MONTH)]
        }
        return "$name ${cal.get(Calendar.YEAR)}"
    }

    /** "الثلاثاء 16 ديسمبر" / "Tuesday 16 December". */
    fun dayTitle(day: Long, isArabic: Boolean): String {
        val cal = Calendar.getInstance().apply { timeInMillis = day }
        val index = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SATURDAY + 7) % 7
        val weekday = if (isArabic) ARABIC_WEEKDAY_NAMES[index] else ENGLISH_WEEKDAY_NAMES[index]
        val month = if (isArabic) {
            ARABIC_MONTHS[cal.get(Calendar.MONTH)]
        } else {
            ENGLISH_MONTHS[cal.get(Calendar.MONTH)]
        }
        return "$weekday ${cal.get(Calendar.DAY_OF_MONTH)} $month"
    }
}
