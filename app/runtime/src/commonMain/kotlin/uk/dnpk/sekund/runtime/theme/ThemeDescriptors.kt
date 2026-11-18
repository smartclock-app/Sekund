package uk.dnpk.sekund.runtime.theme

import uk.dnpk.sekund.protocol.settings.ChoiceOption
import uk.dnpk.sekund.protocol.settings.FieldDescriptor
import uk.dnpk.sekund.protocol.settings.SettingsDescriptor
import uk.dnpk.sekund.protocol.settings.ThemeDescriptor
import uk.dnpk.sekund.sdk.settings.ColorHex
import uk.dnpk.sekund.sdk.theme.ColorToken
import uk.dnpk.sekund.sdk.theme.NumberToken
import uk.dnpk.sekund.sdk.theme.ThemeToken
import uk.dnpk.sekund.ui.theme.SekundColors
import uk.dnpk.sekund.ui.theme.SekundPalettes
import uk.dnpk.sekund.ui.theme.SekundThemeTokens

/** Builds the [ThemeDescriptor] (Settings → Appearance, and `GET /v1/catalog`) from the core and plugin tokens. */
object ThemeDescriptors {
    /** The text and clock size choices, stored as text like `"1.25"`. */
    private val scaleOptions = listOf(
        ChoiceOption("0.75", "Smaller (75%)"),
        ChoiceOption("0.9", "Slightly smaller (90%)"),
        ChoiceOption("1", "Normal"),
        ChoiceOption("1.1", "Slightly bigger (110%)"),
        ChoiceOption("1.25", "Bigger (125%)"),
        ChoiceOption("1.5", "Much bigger (150%)"),
        ChoiceOption("2", "Double (200%)"),
    )

    fun build(pluginTokens: List<ThemeToken>): ThemeDescriptor = ThemeDescriptor(
        general = general(),
        light = perMode(SekundPalettes.Light, isDark = false, pluginTokens),
        dark = perMode(SekundPalettes.Dark, isDark = true, pluginTokens),
        shared = shared(),
    )

    private fun general(): SettingsDescriptor = SettingsDescriptor(
        fields = listOf(
            FieldDescriptor.Choice(
                key = "mode",
                label = "Mode",
                options = listOf(
                    ChoiceOption("light", "Light"),
                    ChoiceOption("dark", "Dark"),
                    ChoiceOption("auto", "Auto (dark at night)"),
                ),
                default = "light",
            ),
            FieldDescriptor.Text(
                key = "darkFrom",
                label = "Dark from",
                description = "Auto mode: when dark mode starts, 24-hour, e.g. 22:00",
                default = "22:00",
                placeholder = "22:00",
            ),
            FieldDescriptor.Text(
                key = "darkUntil",
                label = "Dark until",
                description = "Auto mode: when light mode comes back, e.g. 07:00",
                default = "07:00",
                placeholder = "07:00",
            ),
        ),
    )

    /** Every colour, then every plugin token, with one mode's defaults. */
    private fun perMode(palette: SekundColors, isDark: Boolean, pluginTokens: List<ThemeToken>): SettingsDescriptor {
        val fields = mutableListOf<FieldDescriptor>()
        for (token in CoreThemeTokens.colors) {
            fields.add(FieldDescriptor.Color(key = token.name, label = token.label, default = ColorHex.format(token.read(palette))))
        }
        for (token in pluginTokens) {
            when (token) {
                is ColorToken -> fields.add(
                    FieldDescriptor.Color(
                        key = token.name,
                        label = token.label,
                        description = token.description,
                        default = ColorHex.format(if (isDark) token.dark else token.light),
                    ),
                )
                is NumberToken -> fields.add(
                    FieldDescriptor.Number(
                        key = token.name,
                        label = token.label,
                        description = token.description,
                        default = if (isDark) token.dark else token.light,
                        min = token.min,
                        max = token.max,
                    ),
                )
            }
        }
        return SettingsDescriptor(fields)
    }

    /** The sizes: whole dp numbers, plus the text and clock scales as a choice. */
    private fun shared(): SettingsDescriptor {
        val defaults = SekundThemeTokens()
        val fields = mutableListOf<FieldDescriptor>()
        for (token in CoreThemeTokens.sizes) {
            val default = token.read(defaults)
            if (token.isScale) {
                fields.add(FieldDescriptor.Choice(key = token.name, label = token.label, options = scaleOptions, default = scaleText(default)))
            } else {
                fields.add(
                    FieldDescriptor.Number(
                        key = token.name,
                        label = token.label,
                        default = default.toInt(),
                        min = token.min.toInt(),
                        max = token.max.toInt(),
                    ),
                )
            }
        }
        return SettingsDescriptor(fields)
    }

    /** 1f as "1", 1.25f as "1.25", matching the choice values. */
    private fun scaleText(scale: Float): String {
        val whole = scale.toInt()
        return if (whole.toFloat() == scale) whole.toString() else scale.toString()
    }
}
