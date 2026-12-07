package com.example.ui.timer

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Arabic counts hours by number: 1 ساعة, 2 ساعتان (dual, no numeral),
 * 3-10 ساعات, 11 and up back to ساعة. These cases pin that rule so a later
 * change cannot quietly break the dual on a screen that is always visible.
 */
class FormatHoursTest {

    @Test
    fun arabicSingular() {
        assertEquals("ساعة", formatHours(60, isArabic = true))
    }

    @Test
    fun arabicDual() {
        assertEquals("ساعتان", formatHours(120, isArabic = true))
    }

    @Test
    fun arabicPluralThreeToTen() {
        assertEquals("3 ساعات", formatHours(180, isArabic = true))
        assertEquals("10 ساعات", formatHours(600, isArabic = true))
    }

    @Test
    fun arabicSingularFromEleven() {
        assertEquals("11 ساعة", formatHours(660, isArabic = true))
        assertEquals("24 ساعة", formatHours(1440, isArabic = true))
    }

    @Test
    fun arabicFractionalKeepsSingular() {
        assertEquals("1.5 ساعة", formatHours(90, isArabic = true))
    }

    @Test
    fun englishIsUnchanged() {
        assertEquals("1 h", formatHours(60, isArabic = false))
        assertEquals("2 h", formatHours(120, isArabic = false))
        assertEquals("1.5 h", formatHours(90, isArabic = false))
    }
}
