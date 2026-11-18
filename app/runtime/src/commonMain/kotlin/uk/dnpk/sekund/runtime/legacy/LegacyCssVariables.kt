package uk.dnpk.sekund.runtime.legacy

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import uk.dnpk.sekund.protocol.config.LIGHT_OVERRIDES_KEY
import uk.dnpk.sekund.protocol.config.ThemeConfig
import kotlin.math.roundToInt

/** The theme worked out from the old app's variables.css, and what couldn't be carried over. */
data class ImportedTheme(
    val theme: ThemeConfig,
    val notes: List<String>,
)

/**
 * Turns the old Tauri app's `variables.css` (its CSS-variable overrides, kept next to config.json)
 * into `theme.overrides`.
 *
 * The old app wrote its whole template into that file, so most values in it are just the old
 * defaults. Only values the person actually changed are carried over; the rest are skipped so the
 * new design's defaults apply. The old app had a light look, so colours go into `overrides.light`;
 * sizes apply to both modes.
 */
object LegacyCssVariables {

    /** The old app's defaults (src/assets/variables.css) for the variables that have a new equivalent. */
    private val oldDefaults = mapOf(
        "--font-scale" to "1",
        "--clock-scale" to "1",
        "--card-padding" to "1rem",
        "--card-radius" to "0.6rem",
        "--color-accent" to "#0066ff",
        "--color-background" to "#f5f5f5",
        "--color-text" to "#1a1a1a",
        "--color-text-secondary" to "#666666",
        "--color-success" to "#00ffb8",
        "--color-error" to "#e74c3c",
        "--color-warning" to "#f39c12",
    )

    /** Old colour variable → the new colour tokens it sets. */
    private val colors = mapOf(
        "--color-accent" to listOf("accent", "focusRing"),
        "--color-background" to listOf("background"),
        "--color-text" to listOf("onBackground", "onCard"),
        "--color-text-secondary" to listOf("onCardMuted"),
        "--color-success" to listOf("success"),
        "--color-error" to listOf("error"),
        "--color-warning" to listOf("warning"),
    )

    /** Old size variable → new size token. Lengths (rem/px) become dp: 1rem = 16. */
    private val lengths = mapOf(
        "--card-padding" to "cardPadding",
        "--card-radius" to "cardRadius",
    )

    /** Old multiplier variable → new scale token. */
    private val scales = mapOf(
        "--font-scale" to "fontScale",
        "--clock-scale" to "clockScale",
    )

    fun import(css: String): ImportedTheme {
        val notes = mutableListOf<String>()
        val shared = linkedMapOf<String, JsonElement>()
        val light = linkedMapOf<String, JsonElement>()
        val skipped = mutableListOf<String>()

        for ((name, value) in declarations(css)) {
            if (oldDefaults[name] != null && sameValue(oldDefaults.getValue(name), value)) continue

            val colorTokens = colors[name]
            val lengthToken = lengths[name]
            val scaleToken = scales[name]
            when {
                colorTokens != null -> {
                    val hex = hexColor(value)
                    if (hex == null) {
                        notes.add("The old colour $name: $value isn't a #hex colour, so it wasn't carried over")
                    } else {
                        for (token in colorTokens) light[token] = JsonPrimitive(hex)
                    }
                }
                lengthToken != null -> {
                    val dp = lengthInDp(value)
                    if (dp == null) {
                        notes.add("The old size $name: $value isn't in rem or px, so it wasn't carried over")
                    } else {
                        shared[lengthToken] = JsonPrimitive(dp)
                    }
                }
                scaleToken != null -> {
                    val scale = value.trim().toDoubleOrNull()
                    if (scale == null) {
                        notes.add("The old $name: $value isn't a number, so it wasn't carried over")
                    } else {
                        shared[scaleToken] = JsonPrimitive(scale)
                    }
                }
                else -> skipped.add(name)
            }
        }

        // The old template's fonts, spacing scales, shadows... are dropped quietly (they're in every old
        // file). Anything else, such as variables the person added themselves, gets a note.
        val changedWithoutEquivalent = skipped.filter { name -> name !in oldTemplateOnly }
        if (changedWithoutEquivalent.isNotEmpty()) {
            notes.add("These old style variables have no equivalent in the new design: ${changedWithoutEquivalent.joinToString(", ")}")
        }

        val overrides = LinkedHashMap<String, JsonElement>(shared)
        if (light.isNotEmpty()) overrides[LIGHT_OVERRIDES_KEY] = JsonObject(light)
        return ImportedTheme(ThemeConfig(overrides = overrides), notes)
    }

    /** Variables from the old template with no new equivalent. In nearly every old file, so not noted. */
    private val oldTemplateOnly = setOf(
        "--color-primary", "--color-secondary", "--color-highlight", "--color-background-dark",
        "--color-text-inverse", "--color-info", "--font-primary", "--font-mono",
        "--font-size-xs", "--font-size-sm", "--font-size-base", "--font-size-lg", "--font-size-xl",
        "--font-size-2xl", "--font-size-3xl", "--font-weight-normal", "--font-weight-medium",
        "--font-weight-semibold", "--font-weight-bold", "--spacing-xs", "--spacing-sm", "--spacing-md",
        "--spacing-lg", "--spacing-xl", "--spacing-2xl", "--radius-sm", "--radius-md", "--radius-lg",
        "--radius-full", "--shadow-sm", "--shadow-md", "--shadow-lg", "--transition-fast",
        "--transition-base", "--transition-slow",
    )

    /**
     * Every `--name: value;` in [css], in order, with comments removed. A later declaration of the
     * same name wins, as in CSS (the old app put the user's file after the template).
     */
    fun declarations(css: String): Map<String, String> {
        val withoutComments = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL).replace(css, "")
        val result = linkedMapOf<String, String>()
        for (match in Regex("(--[A-Za-z0-9-]+)\\s*:\\s*([^;}]*)").findAll(withoutComments)) {
            val name = match.groupValues[1]
            val value = match.groupValues[2].trim()
            if (value.isNotEmpty()) result[name] = value
        }
        return result
    }

    private fun sameValue(a: String, b: String): Boolean = a.trim().equals(b.trim(), ignoreCase = true)

    /** `#abc` or `#aabbcc` as `#AABBCC`; null for anything else (rgb(), names...). */
    private fun hexColor(value: String): String? {
        val text = value.trim()
        if (!text.startsWith("#")) return null
        val hex = text.substring(1)
        if (!hex.all { char -> char.isDigit() || char.lowercaseChar() in 'a'..'f' }) return null
        val full = when (hex.length) {
            3 -> hex.map { char -> "$char$char" }.joinToString("")
            6 -> hex
            else -> return null
        }
        return "#" + full.uppercase()
    }

    /** `1rem` → 16, `12px` → 12 (rounded to whole dp); null for other units. */
    private fun lengthInDp(value: String): Int? {
        val text = value.trim().lowercase()
        val number: Double
        if (text.endsWith("rem")) {
            number = (text.removeSuffix("rem").trim().toDoubleOrNull() ?: return null) * 16
        } else if (text.endsWith("px")) {
            number = text.removeSuffix("px").trim().toDoubleOrNull() ?: return null
        } else {
            return null
        }
        return number.roundToInt()
    }
}
