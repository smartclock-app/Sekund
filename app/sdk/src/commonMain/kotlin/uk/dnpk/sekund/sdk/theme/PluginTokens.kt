package uk.dnpk.sekund.sdk.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * The current value of a plugin's colour token: the user's override if there is one, otherwise the
 * token's default for light or dark mode. Recolours by itself when the mode changes.
 *
 * ```kotlin
 * Text("Today", color = Sekund.pluginToken(TodayColor))
 * ```
 *
 * Works even if the token wasn't registered (e.g. in a preview): you get its default.
 */
@Composable
fun Sekund.pluginToken(token: ColorToken): Color {
    val tokens = theme
    val value = tokens.pluginColors[token.name]
    if (value != null) return value
    return if (tokens.colors.isDark) token.dark else token.light
}

/** The current value of a plugin's number token. See the [ColorToken] version. */
@Composable
fun Sekund.pluginToken(token: NumberToken): Int {
    val tokens = theme
    val value = tokens.pluginNumbers[token.name]
    if (value != null) return value
    return if (tokens.colors.isDark) token.dark else token.light
}
