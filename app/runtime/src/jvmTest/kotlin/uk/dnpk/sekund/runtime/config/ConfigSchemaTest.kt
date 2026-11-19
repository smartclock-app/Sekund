package uk.dnpk.sekund.runtime.config

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import uk.dnpk.sekund.protocol.SekundPrettyJson
import uk.dnpk.sekund.protocol.api.Catalog
import uk.dnpk.sekund.protocol.api.CatalogType
import uk.dnpk.sekund.protocol.config.ApiConfig
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.protocol.config.ClockConfig
import uk.dnpk.sekund.protocol.config.InstanceConfig
import uk.dnpk.sekund.protocol.config.LayoutConfig
import uk.dnpk.sekund.protocol.config.Orientation
import uk.dnpk.sekund.protocol.config.ServerLinkConfig
import uk.dnpk.sekund.protocol.config.ThemeConfig
import uk.dnpk.sekund.protocol.config.UpdatesConfig
import uk.dnpk.sekund.protocol.config.DiagnosticsConfig
import uk.dnpk.sekund.protocol.settings.ChoiceOption
import uk.dnpk.sekund.protocol.settings.FieldDescriptor
import uk.dnpk.sekund.protocol.settings.SettingsDescriptor
import uk.dnpk.sekund.protocol.settings.ThemeDescriptor
import uk.dnpk.sekund.runtime.newTestPaths
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/** A small, made-up catalog that uses every kind of settings field. */
private val sampleCatalog = Catalog(
    plugins = emptyList(),
    types = listOf(
        CatalogType(
            type = "weather",
            pluginId = "weather",
            name = "Weather",
            extensionPoint = "widget",
            settings = SettingsDescriptor(
                listOf(
                    FieldDescriptor.Text(key = "postcode", label = "Postcode", required = true),
                    FieldDescriptor.Number(key = "days", label = "Days", default = 3, min = 1, max = 7),
                    FieldDescriptor.Choice(
                        key = "units",
                        label = "Units",
                        options = listOf(ChoiceOption("metric", "Metric"), ChoiceOption("imperial", "Imperial")),
                        default = "metric",
                    ),
                    FieldDescriptor.Duration(key = "every", label = "Refresh", default = "30m"),
                ),
            ),
        ),
        CatalogType(
            type = "calendar",
            pluginId = "calendar",
            name = "Calendar",
            extensionPoint = "widget",
            settings = SettingsDescriptor(
                listOf(
                    FieldDescriptor.InstanceRefs(key = "sources", label = "Calendars", extensionPoint = "calendarSource"),
                    FieldDescriptor.TextList(key = "hide", label = "Hide titles", default = listOf("Busy")),
                    FieldDescriptor.Color(key = "accent", label = "Accent", description = "Bar colour", default = "#0A84FF"),
                    FieldDescriptor.Toggle(key = "compact", label = "Compact", default = false),
                    FieldDescriptor.ObjectList(
                        key = "feeds",
                        label = "Feeds",
                        item = SettingsDescriptor(listOf(FieldDescriptor.Account(key = "account", label = "Account", provider = "google"))),
                    ),
                ),
            ),
        ),
    ),
    extensionPoints = emptyList(),
    problems = emptyList(),
    theme = ThemeDescriptor(
        general = SettingsDescriptor(
            listOf(
                FieldDescriptor.Choice(
                    key = "mode",
                    label = "Mode",
                    options = listOf(ChoiceOption("light", "Light"), ChoiceOption("dark", "Dark"), ChoiceOption("auto", "Auto")),
                    default = "light",
                ),
                FieldDescriptor.Text(key = "darkFrom", label = "Dark from", default = "22:00"),
                FieldDescriptor.Text(key = "darkUntil", label = "Dark until", default = "07:00"),
            ),
        ),
        light = SettingsDescriptor(listOf(FieldDescriptor.Color(key = "accent", label = "Accent", default = "#0A84FF"))),
        dark = SettingsDescriptor(listOf(FieldDescriptor.Color(key = "accent", label = "Accent", default = "#5AC8FA"))),
        shared = SettingsDescriptor(listOf(FieldDescriptor.Number(key = "cardRadius", label = "Card corners", default = 20, min = 0))),
    ),
)

class ConfigSchemaTest {
    @Test
    fun `the schema for a sample catalog matches the fixture`() {
        val actual = ConfigSchema.build(sampleCatalog)
        val fixture = ConfigSchemaTest::class.java.getResource("/config-schema/sample.schema.json")?.readText()
        val expected = fixture?.let { text -> Json.parseToJsonElement(text) }
        if (expected != actual) {
            // Makes updating the fixture after a deliberate change a copy, not a hand edit.
            val written = File("build/config-schema-actual.json")
            written.writeText(SekundPrettyJson.encodeToString(JsonObject.serializer(), actual) + "\n")
            fail("The schema doesn't match src/jvmTest/resources/config-schema/sample.schema.json; the actual one is in ${written.absolutePath}")
        }
    }

    @Test
    fun `the hand-written part lists every field of AppConfig`() {
        val schema = ConfigSchema.build(sampleCatalog)
        val properties = schema.objectAt("properties")
        assertEquals(namesOf(AppConfig.serializer().descriptor) + "\$schema", properties.keys)

        val nested = mapOf(
            "clock" to ClockConfig.serializer().descriptor,
            "layout" to LayoutConfig.serializer().descriptor,
            "api" to ApiConfig.serializer().descriptor,
            "updates" to UpdatesConfig.serializer().descriptor,
            "server" to ServerLinkConfig.serializer().descriptor,
            "diagnostics" to DiagnosticsConfig.serializer().descriptor,
        )
        for ((key, descriptor) in nested) {
            assertEquals(namesOf(descriptor), properties.objectAt(key).objectAt("properties").keys, key)
        }

        val instanceKeys = schema.objectAt("\$defs").objectAt("instance").objectAt("properties").keys
        assertEquals(namesOf(InstanceConfig.serializer().descriptor), instanceKeys)

        // mode, darkFrom and darkUntil come from the theme descriptor's general part, plus overrides.
        val themeKeys = properties.objectAt("theme").objectAt("properties").keys
        assertEquals(namesOf(ThemeConfig.serializer().descriptor), themeKeys)
    }

    @Test
    fun `each type's settings are picked by the instance's type`() {
        val defs = ConfigSchema.build(sampleCatalog).objectAt("\$defs")
        val branches = defs.objectAt("instance")["oneOf"].toString()
        assertTrue("\"const\":\"weather\"" in branches)
        assertTrue("#/\$defs/settings-calendar" in branches)
        assertEquals(listOf("postcode").toString(), defs.objectAt("settings-weather")["required"].toString().replace("\"", ""))
    }

    @Test
    fun `config json points at the schema, and the writer writes it next to config json`() = runTest {
        val paths = newTestPaths()
        val config = ConfigRepository(paths)
        config.load { AppConfig() }
        config.update { current -> current.copy(orientation = Orientation.Portrait) }

        val text = File(paths.configFile.toString()).readText()
        assertTrue(text.trimStart().startsWith("{\n    \"\$schema\": \"./config.schema.json\""), text.take(80))
        // Reading it back ignores "$schema".
        assertEquals(ReloadResult.Unchanged, config.reload())

        ConfigSchemaWriter(paths).write(sampleCatalog)
        val schema = Json.parseToJsonElement(File(paths.configSchemaFile.toString()).readText()).jsonObject
        assertEquals(ConfigSchema.DIALECT, schema["\$schema"]?.jsonPrimitive?.content)
    }

    private fun namesOf(descriptor: SerialDescriptor): Set<String> = (0 until descriptor.elementsCount).map { index -> descriptor.getElementName(index) }.toSet()

    private fun JsonObject.objectAt(key: String): JsonObject = (get(key) as JsonElement?)?.jsonObject ?: fail("No '$key' in $keys")
}
