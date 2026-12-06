package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateTimeUtils {

    /**
     * Returns the epoch milliseconds normalized to 00:00:00.000 (start of day)
     * for the given timestamp in the default timezone.
     */
    fun getStartOfDay(timestamp: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = timestamp
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    /**
     * Start of today (00:00:00)
     */
    fun getTodayStartOfDay(): Long {
        return getStartOfDay(System.currentTimeMillis())
    }

    /**
     * Start of tomorrow (00:00:00)
     */
    fun getTomorrowStartOfDay(): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = getTodayStartOfDay()
        cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    /**
     * Start of yesterday (00:00:00)
     */
    fun getYesterdayStartOfDay(): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = getTodayStartOfDay()
        cal.add(Calendar.DAY_OF_YEAR, -1)
        return cal.timeInMillis
    }

    /**
     * Start of day after tomorrow
     */
    fun getDayAfterTomorrowStartOfDay(): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = getTodayStartOfDay()
        cal.add(Calendar.DAY_OF_YEAR, 2)
        return cal.timeInMillis
    }

    /**
     * True if the timestamp falls on the current calendar day
     */
    fun isToday(timestamp: Long): Boolean {
        return getStartOfDay(timestamp) == getTodayStartOfDay()
    }

    /**
     * True if the timestamp falls on tomorrow
     */
    fun isTomorrow(timestamp: Long): Boolean {
        return getStartOfDay(timestamp) == getTomorrowStartOfDay()
    }

    /**
     * True if the timestamp falls on yesterday
     */
    fun isYesterday(timestamp: Long): Boolean {
        return getStartOfDay(timestamp) == getYesterdayStartOfDay()
    }

    /**
     * True if the timestamp falls before today
     */
    fun isPast(timestamp: Long): Boolean {
        return getStartOfDay(timestamp) < getTodayStartOfDay()
    }

    /**
     * True if the timestamp falls after tomorrow
     */
    fun isUpcoming(timestamp: Long): Boolean {
        return getStartOfDay(timestamp) > getTomorrowStartOfDay()
    }

    /**
     * True if the timestamp is in a different calendar year than today
     */
    fun isDifferentYear(timestamp: Long): Boolean {
        val calCurrent = Calendar.getInstance()
        val calTarget = Calendar.getInstance()
        calTarget.timeInMillis = timestamp
        return calCurrent.get(Calendar.YEAR) != calTarget.get(Calendar.YEAR)
    }

    /**
     * Add days to today's start of day
     */
    fun getRelativeDayStart(daysOffset: Int): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = getTodayStartOfDay()
        cal.add(Calendar.DAY_OF_YEAR, daysOffset)
        return cal.timeInMillis
    }

    /**
     * Formats date nicely for tasks with full support for today, tomorrow,
     * yesterday, different months, and different years.
     */
    fun formatTaskDate(timestamp: Long, isArabic: Boolean): String {
        val locale = if (isArabic) Locale("ar") else Locale.ENGLISH
        return when {
            isToday(timestamp) -> {
                val dayFormat = SimpleDateFormat("d MMMM", locale)
                val formatted = dayFormat.format(Date(timestamp))
                if (isArabic) "اليوم ($formatted)" else "Today ($formatted)"
            }
            isTomorrow(timestamp) -> {
                val dayFormat = SimpleDateFormat("d MMMM", locale)
                val formatted = dayFormat.format(Date(timestamp))
                if (isArabic) "غداً ($formatted)" else "Tomorrow ($formatted)"
            }
            isYesterday(timestamp) -> {
                val dayFormat = SimpleDateFormat("d MMMM", locale)
                val formatted = dayFormat.format(Date(timestamp))
                if (isArabic) "أمس ($formatted)" else "Yesterday ($formatted)"
            }
            isPast(timestamp) -> {
                val fullFormat = SimpleDateFormat(if (isDifferentYear(timestamp)) "d MMMM yyyy" else "d MMMM", locale)
                val formatted = fullFormat.format(Date(timestamp))
                if (isArabic) "متأخر ($formatted)" else "Overdue ($formatted)"
            }
            isDifferentYear(timestamp) -> {
                val fullFormat = SimpleDateFormat("EEE، d MMMM yyyy", locale)
                fullFormat.format(Date(timestamp))
            }
            else -> {
                val fullFormat = SimpleDateFormat("EEE، d MMMM", locale)
                fullFormat.format(Date(timestamp))
            }
        }
    }

    /**
     * Format time for display (e.g. 09:30 AM / 09:30 ص)
     */
    fun formatTimeDisplay(hour: Int, minute: Int, isArabic: Boolean): String {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, hour)
        cal.set(Calendar.MINUTE, minute)
        val locale = if (isArabic) Locale("ar") else Locale.ENGLISH
        val sdf = SimpleDateFormat("hh:mm a", locale)
        return sdf.format(cal.time)
    }

    /**
     * Short date format for chips and headers (e.g., "27 سبتمبر 2026" / "Sep 27, 2026")
     */
    fun formatShortDate(timestamp: Long, isArabic: Boolean): String {
        val locale = if (isArabic) Locale("ar") else Locale.ENGLISH
        val sdf = SimpleDateFormat("d MMMM yyyy", locale)
        return sdf.format(Date(timestamp))
    }

    /**
     * Parses time string such as "08:30", "8:30 AM", "08:30 ص", "20:00" into (hour, minute).
     */
    /**
     * Parses a reminder time typed by hand. Accepts "08:00", "8:00", "8", "8 ص", "8:30 م",
     * "8:30 PM", "20:00", "8.30" and "0800", in Arabic-Indic or Western digits.
     * Returns 24-hour hour/minute, or null when the text is not a real time - so the caller
     * can tell the user instead of silently dropping the alarm.
     */
    fun parseHourMinute(timeString: String?): Pair<Int, Int>? {
        if (timeString.isNullOrBlank()) return null
        val clean = timeString.trim()

        // Arabic-Indic digits to Western ones, so "٠٨:٣٠" parses like "08:30".
        val western = buildString {
            for (ch in clean) {
                append(if (ch in '\u0660'..'\u0669') ('0' + (ch - '\u0660')) else ch)
            }
        }

        val isPM = western.contains('م') || western.contains("PM", ignoreCase = true)
        val isAM = western.contains('ص') || western.contains("AM", ignoreCase = true)

        val digits = western.replace(Regex("[^0-9:.٫]"), "").replace('٫', ':')
        if (digits.isEmpty()) return null

        val parts = digits.split(Regex("[:.]")).filter { it.isNotEmpty() }
        var hour: Int
        var minute: Int
        when {
            parts.size >= 2 -> {
                hour = parts[0].toIntOrNull() ?: return null
                minute = parts[1].take(2).toIntOrNull() ?: return null
            }
            // A bare 3-4 digit number is a 24-hour time without the colon: "830" or "2030".
            parts.size == 1 && parts[0].length in 3..4 -> {
                val raw = parts[0].padStart(4, '0')
                hour = raw.substring(0, 2).toIntOrNull() ?: return null
                minute = raw.substring(2, 4).toIntOrNull() ?: return null
            }
            // A bare hour: "8" or "8 م".
            parts.size == 1 -> {
                hour = parts[0].toIntOrNull() ?: return null
                minute = 0
            }
            else -> return null
        }

        if (isPM && hour in 1..11) hour += 12
        if (isAM && hour == 12) hour = 0
        if (hour !in 0..23 || minute !in 0..59) return null
        return Pair(hour, minute)
    }

    /** Canonical 24-hour "HH:mm" for storage, or null when the text is not a real time. */
    fun normalizeHourMinute(timeString: String?): String? {
        val parsed = parseHourMinute(timeString) ?: return null
        return String.format(Locale.US, "%02d:%02d", parsed.first, parsed.second)
    }
}
