package uk.dnpk.sekund.runtime.theme

import androidx.compose.ui.graphics.Color
import kotlinx.datetime.LocalTime
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import uk.dnpk.sekund.protocol.config.DARK_OVERRIDES_KEY
import uk.dnpk.sekund.protocol.config.LIGHT_OVERRIDES_KEY
import uk.dnpk.sekund.protocol.config.ThemeConfig
import uk.dnpk.sekund.protocol.config.ThemeMode
import uk.dnpk.sekund.protocol.settings.SettingsIssue
import uk.dnpk.sekund.sdk.settings.ColorHex
import uk.dnpk.sekund.sdk.theme.ColorToken
import uk.dnpk.sekund.sdk.theme.NumberToken
import uk.dnpk.sekund.sdk.theme.ThemeToken
import uk.dnpk.sekund.ui.theme.SekundPalettes
import uk.dnpk.sekund.ui.theme.SekundThemeTokens

/**
 * The theme worked out from config.json at one moment.
 *
 * @property issues problems with `theme` in config.json, with paths relative to it (e.g.
 *   `"overrides.dark.accent"`). Each bad value was replaced by the built-in one.
 */
data class ResolvedTheme(
    val tokens: SekundThemeTokens,
    val isDark: Boolean,
    val issues: List<SettingsIssue>,
)

/** Token values read from one level of `theme.overrides`, already checked. */
private class TokenValues {
    val colors = linkedMapOf<String, Color>()
    val numbers = linkedMapOf<String, Float>()
}

/**
 * Turns a [ThemeConfig] into the [SekundThemeTokens] the UI draws with: picks light or dark, starts
 * from that palette, then applies the user's overrides (values for both modes first, then the
 * current mode's own values, which win).
 *
 * Like plugin settings, it never fails as a whole: a bad value is listed in [ResolvedTheme.issues]
 * and the built-in value is used. All overrides are checked every time, including the other mode's,
 * so a mistake in the dark colours is reported in the daytime too.
 */
object ThemeResolver {
    /** Used when `darkFrom` / `darkUntil` can't be read. Same as ThemeConfig's defaults. */
    val defaultSchedule: DarkSchedule = DarkSchedule(LocalTime(22, 0), LocalTime(7, 0))

    /**
     * @param now the current local time (only matters in Auto mode).
     * @param pluginTokens the tokens installed plugins declared (they can be overridden too).
     */
    fun resolve(theme: ThemeConfig, now: LocalTime, pluginTokens: List<ThemeToken>): ResolvedTheme {
        val issues = mutableListOf<SettingsIssue>()
        val schedule = scheduleOf(theme, issues)
        val isDark = when (theme.mode) {
            ThemeMode.Light -> false
            ThemeMode.Dark -> true
            ThemeMode.Auto -> schedule.isDarkAt(now)
        }

        // Check every override once, sorting them into "both modes", "light only" and "dark only".
        val shared = TokenValues()
        val light = TokenValues()
        val dark = TokenValues()
        for ((key, value) in theme.overrides) {
            when (key) {
                LIGHT_OVERRIDES_KEY -> readModeObject(key, value, light, pluginTokens, issues)
                DARK_OVERRIDES_KEY -> readModeObject(key, value, dark, pluginTokens, issues)
                else -> readToken(key, value, "overrides.$key", shared, pluginTokens, issues)
            }
        }

        var tokens = defaultsFor(isDark, pluginTokens)
        tokens = apply(tokens, shared)
        tokens = apply(tokens, if (isDark) dark else light)
        return ResolvedTheme(tokens, isDark, issues)
    }

    /** The built-in tokens for one mode, including every plugin token at its default. */
    fun defaultsFor(isDark: Boolean, pluginTokens: List<ThemeToken>): SekundThemeTokens {
        val pluginColors = linkedMapOf<String, Color>()
        val pluginNumbers = linkedMapOf<String, Int>()
        for (token in pluginTokens) {
            when (token) {
                is ColorToken -> pluginColors[token.name] = if (isDark) token.dark else token.light
                is NumberToken -> pluginNumbers[token.name] = if (isDark) token.dark else token.light
            }
        }
        return SekundThemeTokens(
            colors = if (isDark) SekundPalettes.Dark else SekundPalettes.Light,
            pluginColors = pluginColors,
            pluginNumbers = pluginNumbers,
        )
    }

    /** The Auto schedule, or the default one (with an issue) for a time that can't be read. */
    private fun scheduleOf(theme: ThemeConfig, issues: MutableList<SettingsIssue>): DarkSchedule {
        var from = DarkSchedule.parseTime(theme.darkFrom)
        if (from == null) {
            issues.add(SettingsIssue("darkFrom", "'${theme.darkFrom}' isn't a time like \"22:00\"; using 22:00"))
            from = defaultSchedule.from
        }
        var until = DarkSchedule.parseTime(theme.darkUntil)
        if (until == null) {
            issues.add(SettingsIssue("darkUntil", "'${theme.darkUntil}' isn't a time like \"07:00\"; using 07:00"))
            until = defaultSchedule.until
        }
        return DarkSchedule(from, until)
    }

    private fun readModeObject(
        key: String,
        value: JsonElement,
        into: TokenValues,
        pluginTokens: List<ThemeToken>,
        issues: MutableList<SettingsIssue>,
    ) {
        if (value !is JsonObject) {
            issues.add(SettingsIssue("overrides.$key", "Expected an object of token values, e.g. { \"accent\": \"#0A84FF\" }"))
            return
        }
        for ((name, tokenValue) in value) {
            readToken(name, tokenValue, "overrides.$key.$name", into, pluginTokens, issues)
        }
    }

    /** Checks one override and, if it's fine, adds it to [into]. */
    private fun readToken(
        name: String,
        value: JsonElement,
        path: String,
        into: TokenValues,
        pluginTokens: List<ThemeToken>,
        issues: MutableList<SettingsIssue>,
    ) {
        val pluginToken = pluginTokens.firstOrNull { token -> token.name == name }
        if (CoreThemeTokens.color(name) != null || pluginToken is ColorToken) {
            val color = colorOf(value)
            if (color == null) {
                issues.add(SettingsIssue(path, "Expected a colour like \"#RRGGBB\" or \"#AARRGGBB\""))
            } else {
                into.colors[name] = color
            }
            return
        }

        val size = CoreThemeTokens.size(name)
        if (size != null) {
            val number = numberOf(value)
            if (number == null || number < size.min || number > size.max) {
                issues.add(SettingsIssue(path, "Expected a number from ${plain(size.min)} to ${plain(size.max)}"))
            } else {
                into.numbers[name] = number
            }
            return
        }

        if (pluginToken is NumberToken) {
            val number = numberOf(value)
            val isWhole = number != null && number == number.toInt().toFloat()
            if (number == null || !isWhole || number < pluginToken.min || number > pluginToken.max) {
                issues.add(SettingsIssue(path, "Expected a whole number from ${pluginToken.min} to ${pluginToken.max}"))
            } else {
                into.numbers[name] = number
            }
            return
        }

        issues.add(SettingsIssue(path, "Unknown theme token, ignored"))
    }

    /** Applies checked values on top of [tokens]. */
    private fun apply(tokens: SekundThemeTokens, values: TokenValues): SekundThemeTokens {
        var colors = tokens.colors
        val pluginColors = LinkedHashMap(tokens.pluginColors)
        for ((name, color) in values.colors) {
            val core = CoreThemeTokens.color(name)
            if (core != null) {
                colors = core.write(colors, color)
            } else {
                pluginColors[name] = color
            }
        }

        var result = tokens.copy(colors = colors, pluginColors = pluginColors)
        val pluginNumbers = LinkedHashMap(tokens.pluginNumbers)
        for ((name, number) in values.numbers) {
            val core = CoreThemeTokens.size(name)
            if (core != null) {
                result = core.write(result, number)
            } else {
                pluginNumbers[name] = number.toInt()
            }
        }
        return result.copy(pluginNumbers = pluginNumbers)
    }

    private fun colorOf(value: JsonElement): Color? {
        if (value !is JsonPrimitive || !value.isString) return null
        return ColorHex.parse(value.content)
    }

    /** A JSON number, or a string holding one (Settings stores text sizes like `"1.25"`). */
    private fun numberOf(value: JsonElement): Float? {
        if (value !is JsonPrimitive) return null
        val number = if (value.isString) value.content.trim().toDoubleOrNull() else value.doubleOrNull
        return number?.toFloat()
    }

    /** `1.0` as "1", `0.5` as "0.5", for messages. */
    private fun plain(number: Float): String {
        val whole = number.toInt()
        return if (whole.toFloat() == number) whole.toString() else number.toString()
    }
}
