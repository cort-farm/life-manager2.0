package com.example.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Spacing, radius and size tokens. Screens use these instead of raw dp values
 * so every gap in the app comes from the same short scale.
 *
 * 4 · 8 · 12 · 16 · 20 · 24 · 32
 */
object Space {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val huge = 32.dp

    /** Horizontal padding of every screen's content. */
    val screen = 16.dp
    /** Padding inside a card. */
    val card = 16.dp
    /** Gap between cards in a list. */
    val list = 10.dp
}

object Radius {
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val sheet = 24.dp
    val pill = 100.dp
}

object Sizes {
    /** Minimum touch target; nothing tappable is smaller. */
    val touch = 48.dp
    val fab = 56.dp
    val icon = 22.dp
    val iconSmall = 18.dp
    val navIcon = 24.dp
    val progressBar = 6.dp
    val checkCircle = 34.dp
}
