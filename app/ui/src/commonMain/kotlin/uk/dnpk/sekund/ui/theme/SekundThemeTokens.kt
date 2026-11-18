package uk.dnpk.sekund.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Sekund's design tokens: the values every screen and plugin should use instead of hard-coding
 * colours and sizes, so the whole app can be re-themed in one place.
 *
 * (These replace the old app's CSS variables. Read them in a composable with `Sekund.theme`.)
 *
 * The defaults are the light theme. For dark mode use `SekundThemeTokens(colors = SekundPalettes.Dark)`.
 */
data class SekundThemeTokens(
    val colors: SekundColors = SekundPalettes.Light,
    /** Corner radius of cards. */
    val cardRadius: Dp = 24.dp,
    /** Space between a card's edge and its content. */
    val cardPadding: Dp = 20.dp,
    /** Gap between cards, and between the screen edge and the cards. */
    val spacing: Dp = 16.dp,
    /** Corner radius of the big main-zone panel the clock sits on. */
    val panelRadius: Dp = 32.dp,
    /**
     * How far a card's shadow spreads in the light theme. The dark theme draws no shadows
     * (they don't show on a dark background); cards stand out by colour instead.
     */
    val cardShadow: Dp = 6.dp,
    /** Multiplies the size of the clock face's text. */
    val clockScale: Float = 1f,
    /** Multiplies the size of all other text. */
    val fontScale: Float = 1f,
    /**
     * Plugins' own colour tokens for the current mode, by name (e.g. `"calendar.todayColor"`).
     * Plugins read them with `Sekund.pluginToken(...)` from :app:sdk, which falls back to the token's
     * default when a name is missing here.
     */
    val pluginColors: Map<String, Color> = emptyMap(),
    /** Plugins' own number tokens for the current mode, by name. See [pluginColors]. */
    val pluginNumbers: Map<String, Int> = emptyMap(),
)
