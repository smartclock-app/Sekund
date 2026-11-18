package uk.dnpk.sekund.sdk.theme

import androidx.compose.ui.graphics.Color

/**
 * A design token a plugin adds to the theme, so people can change it in Settings → Appearance (or
 * config.json's `theme.overrides`) like the built-in ones.
 *
 * Declare tokens as constants, register them in `register()` with `registrar.themeTokens(...)`, and
 * read them in a composable with `Sekund.pluginToken(...)`:
 *
 * ```kotlin
 * val TodayColor = ColorToken("calendar.todayColor", "Today", light = Color(0xFF2563EB), dark = Color(0xFF6EA0FF))
 *
 * override fun register(registrar: PluginRegistrar) {
 *     registrar.themeTokens(listOf(TodayColor))
 * }
 *
 * Text("Today", color = Sekund.pluginToken(TodayColor))
 * ```
 *
 * Every token has a value for light mode and one for dark mode.
 */
sealed class ThemeToken {
    /** `"<plugin id>.<name>"`, e.g. `"calendar.todayColor"`. The plugin id prefix is required. */
    abstract val name: String

    /** Shown in Settings, e.g. "Today". */
    abstract val label: String

    /** Optional help text shown under the field. */
    abstract val description: String?
}

/** A colour token. Stored in config.json as `"#RRGGBB"` or `"#AARRGGBB"`. */
class ColorToken(
    override val name: String,
    override val label: String,
    val light: Color,
    val dark: Color,
    override val description: String? = null,
) : ThemeToken()

/**
 * A whole-number token: a size in dp, a percentage, a count... [min] and [max] limit what people can
 * set; a value outside them is reported and the default used instead.
 */
class NumberToken(
    override val name: String,
    override val label: String,
    val light: Int,
    val dark: Int,
    val min: Int,
    val max: Int,
    override val description: String? = null,
) : ThemeToken()
