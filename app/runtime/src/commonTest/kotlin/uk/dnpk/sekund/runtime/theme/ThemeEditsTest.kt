package uk.dnpk.sekund.runtime.theme

import androidx.compose.ui.graphics.Color
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import uk.dnpk.sekund.protocol.config.ThemeConfig
import uk.dnpk.sekund.protocol.config.ThemeMode
import uk.dnpk.sekund.protocol.settings.FieldDescriptor
import uk.dnpk.sekund.sdk.theme.ColorToken
import kotlin.test.Test
import kotlin.test.assertEquals

private val todayColor = ColorToken("calendar.todayColor", "Today", light = Color(0xFF111111), dark = Color(0xFF222222))
private val descriptor = ThemeDescriptors.build(listOf(todayColor))

class ThemeEditsTest {
    @Test
    fun `the descriptor has each mode's defaults and the plugin tokens`() {
        val lightAccent = descriptor.light.fields.first { field -> field.key == "accent" } as FieldDescriptor.Color
        val darkAccent = descriptor.dark.fields.first { field -> field.key == "accent" } as FieldDescriptor.Color
        assertEquals("#2563EB", lightAccent.default)
        assertEquals("#6EA0FF", darkAccent.default)
        val today = descriptor.dark.fields.first { field -> field.key == "calendar.todayColor" } as FieldDescriptor.Color
        assertEquals("#222222", today.default)
    }

    @Test
    fun `only changed values are saved, in the right place`() {
        val form = ThemeEdits.formValue(ThemeConfig(), descriptor, ThemePart.Dark)
        assertEquals(JsonPrimitive("#6EA0FF"), form["accent"])

        val edited = JsonObject(form + mapOf("accent" to JsonPrimitive("#FF0000"), "calendar.todayColor" to JsonPrimitive("#00FF00")))
        val theme = ThemeEdits.withFormValue(ThemeConfig(), descriptor, ThemePart.Dark, edited)
        assertEquals(
            mapOf("dark" to JsonObject(mapOf("accent" to JsonPrimitive("#FF0000"), "calendar.todayColor" to JsonPrimitive("#00FF00")))),
            theme.overrides,
        )

        // Putting a value back to its default removes it, and an empty mode object goes too.
        val back = ThemeEdits.withFormValue(theme, descriptor, ThemePart.Dark, ThemeEdits.formValue(ThemeConfig(), descriptor, ThemePart.Dark))
        assertEquals(emptyMap(), back.overrides)
    }

    @Test
    fun `sizes are saved directly in overrides, next to the mode objects`() {
        val start = ThemeConfig(overrides = mapOf("light" to JsonObject(mapOf("accent" to JsonPrimitive("#FF0000")))))
        val form = ThemeEdits.formValue(start, descriptor, ThemePart.Shared)
        val edited = JsonObject(form + mapOf("cardRadius" to JsonPrimitive(12), "fontScale" to JsonPrimitive("1.25")))
        val theme = ThemeEdits.withFormValue(start, descriptor, ThemePart.Shared, edited)
        assertEquals(setOf("light", "cardRadius", "fontScale"), theme.overrides.keys)

        val reset = ThemeEdits.reset(theme, descriptor, ThemePart.Shared)
        assertEquals(start.overrides, reset.overrides)
    }

    @Test
    fun `a value set for both modes is what a mode inherits, and unknown keys are kept`() {
        val start = ThemeConfig(
            overrides = mapOf(
                "accent" to JsonPrimitive("#123456"),
                "light" to JsonObject(mapOf("someplugin.gone" to JsonPrimitive("#FFFFFF"))),
            ),
        )
        val form = ThemeEdits.formValue(start, descriptor, ThemePart.Light)
        assertEquals(JsonPrimitive("#123456"), form["accent"])

        // Saving the form unchanged doesn't copy the shared accent into "light", and keeps the unknown token.
        val saved = ThemeEdits.withFormValue(start, descriptor, ThemePart.Light, form)
        assertEquals(start.overrides, saved.overrides)
    }

    @Test
    fun `the general part edits mode and schedule`() {
        val form = JsonObject(mapOf("mode" to JsonPrimitive("auto"), "darkFrom" to JsonPrimitive("21:00"), "darkUntil" to JsonPrimitive("06:30")))
        val theme = ThemeEdits.withFormValue(ThemeConfig(), descriptor, ThemePart.General, form)
        assertEquals(ThemeConfig(mode = ThemeMode.Auto, darkFrom = "21:00", darkUntil = "06:30"), theme)
    }
}
