package com.example.ui.calendar

import androidx.compose.ui.graphics.Color

/**
 * One color per task category, so a task keeps the same color in the month cell, on the day
 * screen and wherever else it shows up.
 *
 * The named categories are mapped explicitly, in both languages, so "عمل" and "Work" are the same
 * color. Anything else falls back to a stable hash of the name: the same category always gets the
 * same color, and it never changes between launches the way a random color would.
 */
object CategoryColors {

    private val PALETTE = listOf(
        Color(0xFF2E4FE0), // indigo, the app's own primary
        Color(0xFF0F7B6C), // teal
        Color(0xFFC97716), // amber
        Color(0xFFC43D5C), // rose
        Color(0xFF6B4FC4), // violet
        Color(0xFF2E7D32), // green
        Color(0xFF3F6EA8), // steel blue
        Color(0xFF8A5A2B)  // brown
    )

    private val NAMED = mapOf(
        "عمل" to 0, "work" to 0,
        "شخصي" to 1, "personal" to 1,
        "صحة" to 5, "health" to 5,
        "تطوير" to 4, "growth" to 4,
        "مالية" to 2, "finance" to 2,
        "عام" to 6, "general" to 6
    )

    fun colorFor(category: String): Color {
        val key = category.trim().lowercase()
        val index = NAMED[key] ?: ((key.hashCode() % PALETTE.size) + PALETTE.size) % PALETTE.size
        return PALETTE[index]
    }
}
