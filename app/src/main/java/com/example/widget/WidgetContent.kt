package com.example.widget

import java.util.Calendar

/**
 * What the widget says: the next thing coming, its time, and how far away it is.
 *
 * Only the title and the time go on the widget. A location or a note stays in the app, where
 * there is room for it and where it is one tap away.
 */
data class WidgetContent(
    /** The day the widget is about: tapping it opens the calendar there. */
    val day: Long,
    /** The entry the widget is about, or null when nothing is left today. */
    val taskId: String?,
    val timeText: String,
    val titleText: String,
    val lineText: String
) {
    val hasNext: Boolean get() = taskId != null
}

object WidgetNext {

    /** A reminder-sized view of an entry: what the widget needs and nothing else. */
    data class Entry(
        val id: String,
        val title: String,
        val dayStart: Long,
        val startMinutes: Int,
        val durationMinutes: Int,
        val isCompleted: Boolean
    )

    fun of(entries: List<Entry>, now: Long, nowMinutes: Int, isArabic: Boolean): WidgetContent {
        val today = startOfDay(now)
        // Only what is still coming today: an entry that ended is not news, and tomorrow's
        // belongs to tomorrow's widget.
        val todayLeft = entries
            .filter { it.dayStart == today }
            .filter { !it.isCompleted }
            .filter { it.startMinutes + it.durationMinutes > nowMinutes }
            .sortedBy { it.startMinutes }

        val next = todayLeft.firstOrNull()
            ?: return WidgetContent(
                day = today,
                taskId = null,
                timeText = dateText(today, isArabic),
                titleText = if (isArabic) "مفيش حاجة جاية" else "Nothing coming up",
                lineText = ""
            )

        val running = next.startMinutes <= nowMinutes
        val line = when {
            running -> if (isArabic) "دلوقتي" else "Now"
            else -> {
                val minutes = next.startMinutes - nowMinutes
                if (isArabic) "بعد $minutes د" else "in $minutes min"
            }
        }
        return WidgetContent(
            day = next.dayStart,
            taskId = next.id,
            timeText = clock(next.startMinutes),
            titleText = next.title.ifBlank { if (isArabic) "بدون عنوان" else "Untitled" },
            lineText = line
        )
    }

    /** "09:05", the way the grid and the gutter write a time. */
    fun clock(minutes: Int): String {
        val safe = minutes.coerceIn(0, 24 * 60 - 1)
        return "%02d:%02d".format(safe / 60, safe % 60)
    }

    private fun startOfDay(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private val ARABIC_MONTHS = listOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )
    private val ARABIC_WEEKDAYS = listOf(
        "الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"
    )
    private val ENGLISH_MONTHS = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )
    private val ENGLISH_WEEKDAYS = listOf(
        "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"
    )

    /** Today's date, so a widget with nothing to say still says which day it is. */
    fun dateText(day: Long, isArabic: Boolean): String {
        val cal = Calendar.getInstance().apply { timeInMillis = day }
        val weekday = cal.get(Calendar.DAY_OF_WEEK) - 1
        val month = cal.get(Calendar.MONTH)
        val date = cal.get(Calendar.DAY_OF_MONTH)
        return if (isArabic) {
            ARABIC_WEEKDAYS[weekday] + " " + date + " " + ARABIC_MONTHS[month]
        } else {
            ENGLISH_WEEKDAYS[weekday] + " " + date + " " + ENGLISH_MONTHS[month]
        }
    }
}
