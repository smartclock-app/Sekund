package uk.dnpk.sekund.protocol.config

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * How Sekund looks: light or dark, when to switch, and any design tokens the user changed.
 *
 * Example:
 * ```json
 * "theme": {
 *   "mode": "auto",
 *   "darkFrom": "22:00",
 *   "darkUntil": "07:00",
 *   "overrides": {
 *     "light": { "accent": "#0A84FF" },
 *     "dark": { "accent": "#5AC8FA", "calendar.todayColor": "#FF9F0A" },
 *     "cardRadius": 24
 *   }
 * }
 * ```
 *
 * @property mode light (the default), dark, or auto (dark between [darkFrom] and [darkUntil]).
 * @property darkFrom with [ThemeMode.Auto], when dark mode starts, as `"HH:MM"` (24-hour).
 * @property darkUntil with [ThemeMode.Auto], when dark mode ends. It may be earlier than [darkFrom]:
 *   `"22:00"` to `"07:00"` means dark overnight.
 * @property overrides design tokens that replace the built-in ones, keyed by token name (see
 *   docs/api/device-api.md for the list). The `"light"` and `"dark"` objects hold values for one mode
 *   only; any other key applies in both modes. Kept as raw JSON so one bad value never stops the file
 *   from loading: it's reported as an issue and the built-in value is used instead.
 */
@Serializable
data class ThemeConfig(
    val mode: ThemeMode = ThemeMode.Light,
    val darkFrom: String = "22:00",
    val darkUntil: String = "07:00",
    val overrides: Map<String, JsonElement> = emptyMap(),
)

/** Light or dark, or switching between them on a schedule. */
@Serializable
enum class ThemeMode {
    @SerialName("light")
    Light,

    @SerialName("dark")
    Dark,

    /** Dark between `darkFrom` and `darkUntil`, light the rest of the day. */
    @SerialName("auto")
    Auto,
}

/** The key in [ThemeConfig.overrides] whose object only applies in light mode. */
const val LIGHT_OVERRIDES_KEY: String = "light"

/** The key in [ThemeConfig.overrides] whose object only applies in dark mode. */
const val DARK_OVERRIDES_KEY: String = "dark"
