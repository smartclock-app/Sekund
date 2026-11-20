package uk.dnpk.sekund.runtime.display

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import uk.dnpk.sekund.protocol.config.DisplayConfig
import uk.dnpk.sekund.protocol.settings.ChoiceOption
import uk.dnpk.sekund.protocol.settings.FieldDescriptor
import uk.dnpk.sekund.protocol.settings.SettingsDescriptor

/**
 * config.json's `display` as a settings form (Settings → Appearance → Night and screen care), and the
 * conversions between [DisplayConfig] and the form's JSON value. The field keys are DisplayConfig's
 * property names, so the same descriptor also describes `display` in config.schema.json.
 */
object DisplayForm {
    private val defaults = DisplayConfig()

    val descriptor: SettingsDescriptor = SettingsDescriptor(
        fields = listOf(
            FieldDescriptor.Choice(
                key = "dimDuring",
                label = "Dim the screen",
                options = listOf(
                    ChoiceOption("never", "Never"),
                    ChoiceOption("darkHours", "During dark mode's hours"),
                    ChoiceOption("ownTimes", "Between the times below"),
                ),
                default = "never",
            ),
            FieldDescriptor.Text(
                key = "dimFrom",
                label = "Dim from",
                description = "With \"between the times below\": when dimming starts, 24-hour, e.g. 22:00",
                default = defaults.dimFrom,
                placeholder = defaults.dimFrom,
            ),
            FieldDescriptor.Text(
                key = "dimUntil",
                label = "Dim until",
                description = "When full brightness comes back, e.g. 07:00",
                default = defaults.dimUntil,
                placeholder = defaults.dimUntil,
            ),
            FieldDescriptor.Number(
                key = "dimBrightness",
                label = "Brightness while dimmed (%)",
                default = defaults.dimBrightness,
                min = DisplayCare.MIN_BRIGHTNESS,
                max = DisplayCare.MAX_BRIGHTNESS,
            ),
            FieldDescriptor.Toggle(
                key = "pixelShift",
                label = "Move the screen slightly now and then",
                description = "Protects always-on screens (OLED, plasma) from burn-in by shifting everything a few pixels.",
                default = defaults.pixelShift,
            ),
            FieldDescriptor.Number(
                key = "pixelShiftEvery",
                label = "Move every (minutes)",
                default = defaults.pixelShiftEvery,
                min = DisplayCare.MIN_SHIFT_EVERY,
                max = DisplayCare.MAX_SHIFT_EVERY,
            ),
        ),
    )

    // encodeDefaults: the form needs every field, even ones config.json leaves out.
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    /** [display] as the form's value. */
    fun formValue(display: DisplayConfig): JsonObject = json.encodeToJsonElement(DisplayConfig.serializer(), display).jsonObject

    /**
     * The form's [value] back as a [DisplayConfig], or null if a field holds the wrong kind of value
     * (the form's own editors never produce one, so this is a safety net).
     */
    fun fromFormValue(value: JsonObject): DisplayConfig? = try {
        json.decodeFromJsonElement(DisplayConfig.serializer(), value)
    } catch (wrong: SerializationException) {
        null
    } catch (wrong: IllegalArgumentException) {
        null
    }
}
