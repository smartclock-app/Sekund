package uk.dnpk.sekund.runtime.theme

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import uk.dnpk.sekund.protocol.config.DARK_OVERRIDES_KEY
import uk.dnpk.sekund.protocol.config.LIGHT_OVERRIDES_KEY
import uk.dnpk.sekund.protocol.config.ThemeConfig
import uk.dnpk.sekund.protocol.config.ThemeMode
import uk.dnpk.sekund.protocol.settings.SettingsDefaults
import uk.dnpk.sekund.protocol.settings.SettingsDescriptor
import uk.dnpk.sekund.protocol.settings.ThemeDescriptor

/** Which part of the Appearance settings a form edits (one per [ThemeDescriptor] part). */
enum class ThemePart {
    General,
    Light,
    Dark,
    Shared,
}

/**
 * Converts between config.json's `theme` and the flat settings forms of [ThemeDescriptor], so the
 * generated form editors can edit the theme like any plugin's settings.
 *
 * Only values that differ from what would apply anyway are saved. In a mode's form, "what would apply
 * anyway" is the built-in value, or a value set for both modes directly in `overrides`. So putting a
 * colour back to its default removes it from config.json, and the file stays short.
 *
 * Keys a form doesn't know about (e.g. a token from a plugin that isn't installed) are left alone.
 */
object ThemeEdits {

    /** The descriptor of [part] within [descriptor]. */
    fun descriptorOf(descriptor: ThemeDescriptor, part: ThemePart): SettingsDescriptor = when (part) {
        ThemePart.General -> descriptor.general
        ThemePart.Light -> descriptor.light
        ThemePart.Dark -> descriptor.dark
        ThemePart.Shared -> descriptor.shared
    }

    /** Where [part]'s issues are, matching ThemeResolver's issue paths (for SettingsForm's `pathPrefix`). */
    fun issuePrefixOf(part: ThemePart): String = when (part) {
        ThemePart.General -> ""
        ThemePart.Light -> "overrides.$LIGHT_OVERRIDES_KEY"
        ThemePart.Dark -> "overrides.$DARK_OVERRIDES_KEY"
        ThemePart.Shared -> "overrides"
    }

    /** What [part]'s form shows: every field, with the saved value where there is one. */
    fun formValue(theme: ThemeConfig, descriptor: ThemeDescriptor, part: ThemePart): JsonObject {
        if (part == ThemePart.General) {
            return JsonObject(
                mapOf(
                    "mode" to JsonPrimitive(modeName(theme.mode)),
                    "darkFrom" to JsonPrimitive(theme.darkFrom),
                    "darkUntil" to JsonPrimitive(theme.darkUntil),
                ),
            )
        }
        val fields = descriptorOf(descriptor, part)
        val result = LinkedHashMap(inherited(theme, fields, part))
        val saved = savedLevel(theme, part)
        for (field in fields.fields) {
            val value = saved[field.key]
            if (value != null) result[field.key] = value
        }
        return JsonObject(result)
    }

    /** [theme] with [part] set from its form's [value]. */
    fun withFormValue(theme: ThemeConfig, descriptor: ThemeDescriptor, part: ThemePart, value: JsonObject): ThemeConfig {
        if (part == ThemePart.General) {
            return theme.copy(
                mode = modeOf(text(value, "mode")) ?: theme.mode,
                darkFrom = text(value, "darkFrom") ?: theme.darkFrom,
                darkUntil = text(value, "darkUntil") ?: theme.darkUntil,
            )
        }

        val fields = descriptorOf(descriptor, part)
        val fieldKeys = fields.fields.map { field -> field.key }.toSet()
        val baseline = inherited(theme, fields, part)

        // Keep whatever the form doesn't cover, then add the values that differ from the baseline.
        val level = LinkedHashMap<String, JsonElement>()
        for ((key, saved) in savedLevel(theme, part)) {
            if (key !in fieldKeys) level[key] = saved
        }
        for (key in fieldKeys) {
            val edited = value[key] ?: continue
            if (edited != baseline[key]) level[key] = edited
        }

        val overrides = LinkedHashMap(theme.overrides)
        when (part) {
            ThemePart.Light, ThemePart.Dark -> {
                val levelKey = if (part == ThemePart.Light) LIGHT_OVERRIDES_KEY else DARK_OVERRIDES_KEY
                if (level.isEmpty()) overrides.remove(levelKey) else overrides[levelKey] = JsonObject(level)
            }
            ThemePart.Shared -> {
                // Shared values live directly in `overrides`, next to the mode objects.
                for (key in fieldKeys) overrides.remove(key)
                overrides.putAll(level)
            }
            ThemePart.General -> {}
        }
        return theme.copy(overrides = overrides)
    }

    /** [theme] with every value of [part] back to its default. */
    fun reset(theme: ThemeConfig, descriptor: ThemeDescriptor, part: ThemePart): ThemeConfig {
        if (part == ThemePart.General) {
            val defaults = ThemeConfig()
            return theme.copy(mode = defaults.mode, darkFrom = defaults.darkFrom, darkUntil = defaults.darkUntil)
        }
        val baseline = inherited(theme, descriptorOf(descriptor, part), part)
        return withFormValue(theme, descriptor, part, JsonObject(baseline))
    }

    /** How the theme modes are written in config.json. */
    fun modeName(mode: ThemeMode): String = when (mode) {
        ThemeMode.Light -> "light"
        ThemeMode.Dark -> "dark"
        ThemeMode.Auto -> "auto"
    }

    fun modeOf(name: String?): ThemeMode? = when (name) {
        "light" -> ThemeMode.Light
        "dark" -> ThemeMode.Dark
        "auto" -> ThemeMode.Auto
        else -> null
    }

    /**
     * What applies to [part]'s fields without its own overrides: the defaults, plus (for a mode)
     * values set for both modes.
     */
    private fun inherited(theme: ThemeConfig, fields: SettingsDescriptor, part: ThemePart): Map<String, JsonElement> {
        val result = LinkedHashMap<String, JsonElement>(SettingsDefaults.of(fields))
        if (part == ThemePart.Light || part == ThemePart.Dark) {
            for (field in fields.fields) {
                val shared = theme.overrides[field.key]
                if (shared != null) result[field.key] = shared
            }
        }
        return result
    }

    /** The values saved for [part] itself: the mode's object, or the shared keys. */
    private fun savedLevel(theme: ThemeConfig, part: ThemePart): Map<String, JsonElement> = when (part) {
        ThemePart.Light -> objectAt(theme, LIGHT_OVERRIDES_KEY)
        ThemePart.Dark -> objectAt(theme, DARK_OVERRIDES_KEY)
        ThemePart.Shared -> theme.overrides.filterKeys { key -> key != LIGHT_OVERRIDES_KEY && key != DARK_OVERRIDES_KEY }
        ThemePart.General -> emptyMap()
    }

    private fun objectAt(theme: ThemeConfig, key: String): Map<String, JsonElement> {
        val value = theme.overrides[key]
        return if (value is JsonObject) value else emptyMap()
    }

    private fun text(json: JsonObject, key: String): String? {
        val value = json[key]
        if (value !is JsonPrimitive || !value.isString) return null
        return value.content
    }
}
