package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// ── Life Manager identity ───────────────────────────────────────────────────
// One confident indigo carries the product. Warm amber is the energy accent
// (streaks, focus sessions), and nothing else is allowed to be loud.
// Surfaces are flat and bordered rather than tinted, so screens read as one
// calm sheet instead of a stack of coloured boxes.

// Light
val PrimaryLight = Color(0xFF2E4FE0)
val OnPrimaryLight = Color(0xFFFFFFFF)
val PrimaryContainerLight = Color(0xFFE4E9FF)
val OnPrimaryContainerLight = Color(0xFF101C63)

val SecondaryLight = Color(0xFF5A6480)
val OnSecondaryLight = Color(0xFFFFFFFF)
val SecondaryContainerLight = Color(0xFFEDEFF7)
val OnSecondaryContainerLight = Color(0xFF2A3145)

val TertiaryLight = Color(0xFFC97716)
val OnTertiaryLight = Color(0xFFFFFFFF)
val TertiaryContainerLight = Color(0xFFFFEBD2)
val OnTertiaryContainerLight = Color(0xFF6B3A00)

val BackgroundLight = Color(0xFFF5F6FA)
val OnBackgroundLight = Color(0xFF111726)
val SurfaceLight = Color(0xFFFFFFFF)
val OnSurfaceLight = Color(0xFF111726)
val SurfaceVariantLight = Color(0xFFEFF1F7)
val OnSurfaceVariantLight = Color(0xFF5C657A)
val OutlineLight = Color(0xFFC9CFDD)
val OutlineVariantLight = Color(0xFFE5E8F0)
val ErrorLight = Color(0xFFD93B3B)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFFFE4E4)
val OnErrorContainerLight = Color(0xFF6B1414)

// Dark
val PrimaryDark = Color(0xFF93A6FF)
val OnPrimaryDark = Color(0xFF101C63)
val PrimaryContainerDark = Color(0xFF1F2B70)
val OnPrimaryContainerDark = Color(0xFFDEE3FF)

val SecondaryDark = Color(0xFF9AA3B8)
val OnSecondaryDark = Color(0xFF1A2130)
val SecondaryContainerDark = Color(0xFF232B3C)
val OnSecondaryContainerDark = Color(0xFFDDE2EE)

val TertiaryDark = Color(0xFFF0A857)
val OnTertiaryDark = Color(0xFF3A2200)
val TertiaryContainerDark = Color(0xFF4A2E00)
val OnTertiaryContainerDark = Color(0xFFFFE0B8)

val BackgroundDark = Color(0xFF0B0E15)
val OnBackgroundDark = Color(0xFFE8EBF3)
val SurfaceDark = Color(0xFF121722)
val OnSurfaceDark = Color(0xFFE8EBF3)
val SurfaceVariantDark = Color(0xFF1A2130)
val OnSurfaceVariantDark = Color(0xFF98A1B5)
val OutlineDark = Color(0xFF333B4D)
val OutlineVariantDark = Color(0xFF232A38)
val ErrorDark = Color(0xFFFF8A8A)
val OnErrorDark = Color(0xFF4A0D0D)
val ErrorContainerDark = Color(0xFF4A0D0D)
val OnErrorContainerDark = Color(0xFFFFD9D9)

// ── Semantic accents (same in both themes; use sparingly) ───────────────────
val SuccessGreen = Color(0xFF12A66A)
val WarningAmber = Color(0xFFE08A2E)
val DangerRed = Color(0xFFD93B3B)
val StreakFlame = Color(0xFFE8720C)

// Soft tints used behind status chips and icon medallions.
val SuccessSoftLight = Color(0xFFE3F7EE)
val WarningSoftLight = Color(0xFFFDEFDD)
val DangerSoftLight = Color(0xFFFFE7E7)
val PrimarySoftLight = Color(0xFFE9EDFF)

val SuccessSoftDark = Color(0xFF0E2E22)
val WarningSoftDark = Color(0xFF34240F)
val DangerSoftDark = Color(0xFF361416)
val PrimarySoftDark = Color(0xFF1B2456)

// Light-on-dark red used for destructive text and icons in the dark theme.
val DangerDark = Color(0xFFFF8A8A)

// ── Backwards-compatible names still referenced by feature screens ──────────
val GoldAccent = StreakFlame
val EmeraldSuccess = SuccessGreen
val CoralWarning = WarningAmber
val RoseError = DangerRed
val IndigoInfo = PrimaryLight
