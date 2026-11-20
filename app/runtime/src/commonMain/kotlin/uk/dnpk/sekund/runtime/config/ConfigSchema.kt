package uk.dnpk.sekund.runtime.config

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import uk.dnpk.sekund.protocol.api.Catalog
import uk.dnpk.sekund.protocol.config.CURRENT_CONFIG_VERSION
import uk.dnpk.sekund.protocol.config.DARK_OVERRIDES_KEY
import uk.dnpk.sekund.protocol.config.LIGHT_OVERRIDES_KEY
import uk.dnpk.sekund.protocol.settings.FieldDescriptor
import uk.dnpk.sekund.protocol.settings.SettingsDescriptor
import uk.dnpk.sekund.runtime.display.DisplayForm

/**
 * Builds a JSON Schema (draft 2020-12) for config.json, so editors such as VS Code can autocomplete it
 * and point out mistakes while someone edits it by hand.
 *
 * Two parts:
 * - the fixed shape of AppConfig (orientation, clock, layout, api...), written out by hand below. A
 *   test checks it lists every field AppConfig has, so it can't silently fall behind.
 * - the parts that depend on what's installed, taken from the [Catalog]: each instance's `settings`
 *   (a `oneOf` with one branch per type, picked by the instance's `type`) and the theme's tokens.
 *
 * Unknown keys are flagged (`additionalProperties: false`): Sekund ignores them, so a typo would
 * otherwise go unnoticed.
 */
object ConfigSchema {
    /** The schema format: JSON Schema draft 2020-12. */
    const val DIALECT: String = "https://json-schema.org/draft/2020-12/schema"

    /** What config.json's `"$schema"` says, so editors find the schema next to it. */
    const val REFERENCE: String = "./config.schema.json"

    /** A length of time as Sekund writes it, e.g. `"15m"`, `"1h 30m"` or `"45s"`. */
    private const val DURATION_PATTERN: String = "^\\d+(\\.\\d+)?(d|h|m|s|ms)( \\d+(\\.\\d+)?(d|h|m|s|ms))*$"

    /** A colour as `"#RRGGBB"` or `"#AARRGGBB"`. */
    private const val COLOR_PATTERN: String = "^#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})$"

    fun build(catalog: Catalog): JsonObject = buildJsonObject {
        put("\$schema", DIALECT)
        put("title", "Sekund config.json")
        put("description", "Sekund's settings. Changes made here apply as soon as the file is saved.")
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("\$schema") {
                put("type", "string")
                put("description", "Where editors find this schema. Leave it as it is.")
            }
            putJsonObject("version") {
                put("type", "integer")
                put("description", "Format version of this file. Sekund updates it; don't change it by hand.")
                put("default", CURRENT_CONFIG_VERSION)
            }
            putJsonObject("orientation") {
                put("description", "Which way round the screen is.")
                putEnum(listOf("landscape", "portrait"))
                put("default", "landscape")
            }
            put("clock", objectOf("How times are shown, everywhere in the app.") {
                put("use24Hour", boolean(false, "Show times as 13:00 rather than 1:00 pm."))
                put("showSeconds", boolean(true, "Show seconds on the clock."))
            })
            putJsonObject("clockFace") {
                put("type", "string")
                put("description", "The id of the instance (of a clock face type) shown in the main square.")
                put("default", "clock")
            }
            put("layout", objectOf("Which instances appear where, in order, by instance id.") {
                put("main", stringList("Widgets in the main area."))
                put("sidebar", stringList("Widgets in the sidebar."))
            })
            putJsonObject("instances") {
                put("type", "array")
                put("description", "Every configured widget, clock face and source. The layout refers to them by id.")
                putJsonObject("items") { put("\$ref", "#/\$defs/instance") }
            }
            put("api", objectOf("The device API used by the companion app. Changes apply after a restart.") {
                put("enabled", boolean(true, "Let the companion app find and control this device."))
                putJsonObject("port") {
                    put("type", "integer")
                    put("minimum", 1)
                    put("maximum", 65535)
                    put("default", 8080)
                }
                putJsonObject("deviceName") {
                    put("type", "string")
                    put("description", "Shown in the companion app when it finds this device.")
                    put("default", "Sekund")
                }
            })
            put("updates", objectOf("Checking for and installing new versions of Sekund.") {
                put("installAutomatically", boolean(false, "Install new versions without waiting for a tap."))
                put("checkEvery", duration("6h", "How often to look for a new version (at least 5m)."))
            })
            put("server", objectOf("The optional Sekund server (see docs/server.md).") {
                putJsonObject("url") {
                    putJsonArray("type") {
                        add("string")
                        add("null")
                    }
                    put("description", "The server's address, e.g. https://sekund.example.org, or null for none.")
                }
            })
            put("theme", theme(catalog))
            put("display", display())
            put("diagnostics", objectOf("Error reports to the developer (see docs/diagnostics.md).") {
                put("sendErrorReports", boolean(true, "Send crashes and errors, in builds that have a Sentry project."))
            })
        }
        put("additionalProperties", false)
        putJsonObject("\$defs") {
            put("instance", instance(catalog))
            for (type in catalog.types) {
                put(settingsDefName(type.type), settingsObject(type.settings, type.name))
            }
        }
    }

    /** The name in `$defs` of [type]'s settings object. */
    fun settingsDefName(type: String): String = "settings-$type"

    /**
     * One instance. Its `settings` depend on its `type`, so each installed type gets a `oneOf` branch
     * that only matches that type and points at that type's settings.
     */
    private fun instance(catalog: Catalog): JsonObject = buildJsonObject {
        put("type", "object")
        putJsonArray("required") {
            add("id")
            add("type")
        }
        putJsonObject("properties") {
            putJsonObject("id") {
                put("type", "string")
                put("description", "Unique name for this instance, e.g. \"weather-leeds\". The layout uses it.")
            }
            putJsonObject("type") {
                put("type", "string")
                put("description", "What this is an instance of, e.g. \"weather\".")
            }
            putJsonObject("settings") { put("type", "object") }
            put("refreshInterval", duration(null, "How often this instance refreshes, overriding its own choice."))
        }
        put("additionalProperties", false)
        putJsonArray("oneOf") {
            for (type in catalog.types) {
                add(
                    buildJsonObject {
                        put("title", type.name)
                        putJsonObject("properties") {
                            putJsonObject("type") { put("const", type.type) }
                            putJsonObject("settings") { put("\$ref", "#/\$defs/${settingsDefName(type.type)}") }
                        }
                    },
                )
            }
        }
    }

    /**
     * config.json's `theme`: the mode and schedule (from the descriptor's general part), and
     * `overrides` with light-only and dark-only objects plus the sizes shared by both modes.
     */
    private fun theme(catalog: Catalog): JsonObject {
        val descriptor = catalog.theme
        return buildJsonObject {
            put("type", "object")
            put("description", "Light or dark mode, when to switch, and design tokens you've changed.")
            putJsonObject("properties") {
                putFields(descriptor.general.fields)
                putJsonObject("overrides") {
                    put("type", "object")
                    put("description", "Design tokens that replace the built-in ones. Leave a token out to use the built-in value.")
                    putJsonObject("properties") {
                        put(LIGHT_OVERRIDES_KEY, settingsObject(descriptor.light, "Colours in light mode only"))
                        put(DARK_OVERRIDES_KEY, settingsObject(descriptor.dark, "Colours in dark mode only"))
                        putFields(descriptor.shared.fields)
                    }
                    put("additionalProperties", false)
                }
            }
            put("additionalProperties", false)
        }
    }

    /** config.json's `display`: night dimming and pixel shift, from the same descriptor as its settings page. */
    private fun display(): JsonObject {
        val described = settingsObject(DisplayForm.descriptor, title = null)
        return JsonObject(described + ("description" to JsonPrimitive("Night dimming and burn-in protection (see docs/config.md).")))
    }

    /** An object whose keys are [settings]' fields. */
    private fun settingsObject(settings: SettingsDescriptor, title: String?): JsonObject = buildJsonObject {
        put("type", "object")
        if (title != null) put("title", title)
        putJsonObject("properties") { putFields(settings.fields) }
        val required = settings.fields.filter { field -> field.required }.map { field -> field.key }
        if (required.isNotEmpty()) {
            putJsonArray("required") { for (key in required) add(key) }
        }
        put("additionalProperties", false)
    }

    private fun JsonObjectBuilder.putFields(fields: List<FieldDescriptor>) {
        for (field in fields) put(field.key, fieldSchema(field))
    }

    /** The schema for one settings field, by its kind. */
    private fun fieldSchema(field: FieldDescriptor): JsonObject = buildJsonObject {
        put("title", field.label)
        if (field.description != null) put("description", field.description)
        when (field) {
            is FieldDescriptor.Text -> {
                put("type", "string")
                put("default", field.default)
            }
            is FieldDescriptor.Number -> {
                put("type", "integer")
                put("default", field.default)
                if (field.min != null) put("minimum", field.min)
                if (field.max != null) put("maximum", field.max)
            }
            is FieldDescriptor.Toggle -> {
                put("type", "boolean")
                put("default", field.default)
            }
            is FieldDescriptor.Choice -> {
                putEnum(field.options.map { option -> option.value })
                put("default", field.default)
            }
            is FieldDescriptor.Duration -> {
                put("type", "string")
                put("pattern", DURATION_PATTERN)
                put("default", field.default)
            }
            is FieldDescriptor.Color -> {
                put("type", "string")
                put("pattern", COLOR_PATTERN)
                put("default", field.default)
            }
            is FieldDescriptor.TextList -> {
                put("type", "array")
                putJsonObject("items") { put("type", "string") }
                put("default", JsonArray(field.default.map { text -> JsonPrimitive(text) }))
            }
            is FieldDescriptor.ObjectList -> {
                put("type", "array")
                put("items", settingsObject(field.item, title = null))
            }
            is FieldDescriptor.Account -> {
                put("type", "string")
                put("description", listOfNotNull(field.description, "The id of a connected ${field.provider} account.").joinToString(" "))
            }
            is FieldDescriptor.InstanceRefs -> {
                put("type", "array")
                put("description", listOfNotNull(field.description, "Instance ids (of ${field.extensionPoint} types).").joinToString(" "))
                putJsonObject("items") { put("type", "string") }
            }
        }
    }

    // ---- Small builders for the hand-written part ------------------------------------------------

    private fun objectOf(description: String, properties: JsonObjectBuilder.() -> Unit): JsonObject = buildJsonObject {
        put("type", "object")
        put("description", description)
        putJsonObject("properties", properties)
        put("additionalProperties", false)
    }

    private fun boolean(default: Boolean, description: String): JsonObject = buildJsonObject {
        put("type", "boolean")
        put("description", description)
        put("default", default)
    }

    private fun stringList(description: String): JsonObject = buildJsonObject {
        put("type", "array")
        put("description", description)
        putJsonObject("items") { put("type", "string") }
    }

    private fun duration(default: String?, description: String): JsonObject = buildJsonObject {
        put("type", "string")
        put("description", "$description For example \"30m\" or \"1h 30m\".")
        put("pattern", DURATION_PATTERN)
        if (default != null) put("default", default)
    }

    private fun JsonObjectBuilder.putEnum(values: List<String>) {
        put("enum", buildJsonArray { for (value in values) add(value) })
    }
}
