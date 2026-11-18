package uk.dnpk.sekund.protocol.settings

import kotlinx.serialization.Serializable

/**
 * The Appearance settings described as data, so the on-device settings screen and the companion app
 * can both draw them with their ordinary settings forms (the same field kinds plugins use).
 *
 * Each part edits one piece of config.json's `theme` (see ThemeConfig):
 *
 * @property general `mode`, `darkFrom` and `darkUntil`, at the top of `theme`.
 * @property light the colours (and plugin tokens) for light mode: `theme.overrides.light`. Field
 *   defaults are the built-in light values.
 * @property dark the same fields for dark mode, `theme.overrides.dark`, with the built-in dark values.
 * @property shared sizes, the same in both modes: keys directly in `theme.overrides`.
 *
 * A token that isn't overridden is simply absent from config.json; editors only need to write values
 * that differ from the field's default.
 */
@Serializable
data class ThemeDescriptor(
    val general: SettingsDescriptor,
    val light: SettingsDescriptor,
    val dark: SettingsDescriptor,
    val shared: SettingsDescriptor,
)
