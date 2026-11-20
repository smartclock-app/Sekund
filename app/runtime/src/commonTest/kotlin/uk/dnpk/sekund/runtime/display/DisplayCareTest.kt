package uk.dnpk.sekund.runtime.display

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.serialization.json.JsonPrimitive
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.protocol.config.DimDuring
import uk.dnpk.sekund.protocol.config.DisplayConfig
import uk.dnpk.sekund.protocol.config.ThemeConfig
import uk.dnpk.sekund.protocol.config.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class DisplayCareTest {
    @Test
    fun `dimming is off by default`() {
        assertNull(DisplayCare.brightnessAt(AppConfig(), LocalTime(23, 0)))
    }

    @Test
    fun `dark hours share the theme's schedule even when the mode isn't auto`() {
        val config = AppConfig(
            theme = ThemeConfig(mode = ThemeMode.Light, darkFrom = "21:30", darkUntil = "06:00"),
            display = DisplayConfig(dimDuring = DimDuring.DarkHours, dimBrightness = 20),
        )
        assertNull(DisplayCare.brightnessAt(config, LocalTime(21, 29)))
        assertEquals(0.2f, DisplayCare.brightnessAt(config, LocalTime(21, 30)))
        assertEquals(0.2f, DisplayCare.brightnessAt(config, LocalTime(3, 0)))
        assertNull(DisplayCare.brightnessAt(config, LocalTime(6, 0)))
    }

    @Test
    fun `own times are used, and a bad time means no dimming plus an issue`() {
        val own = DisplayConfig(dimDuring = DimDuring.OwnTimes, dimFrom = "13:00", dimUntil = "14:00")
        assertEquals(0.3f, DisplayCare.brightnessAt(AppConfig(display = own), LocalTime(13, 30)))
        assertNull(DisplayCare.brightnessAt(AppConfig(display = own), LocalTime(23, 0)))

        val broken = own.copy(dimFrom = "1pm")
        assertNull(DisplayCare.brightnessAt(AppConfig(display = broken), LocalTime(13, 30)))
        assertEquals(listOf("dimFrom"), DisplayCare.issues(broken).map { issue -> issue.path })
    }

    @Test
    fun `brightness out of range is clamped and reported`() {
        val display = DisplayConfig(dimDuring = DimDuring.OwnTimes, dimFrom = "00:00", dimUntil = "23:59", dimBrightness = 0)
        assertEquals(0.05f, DisplayCare.brightnessAt(AppConfig(display = display), LocalTime(12, 0)))
        assertEquals(listOf("dimBrightness"), DisplayCare.issues(display).map { issue -> issue.path })
    }

    @Test
    fun `pixel shift is off by default and walks the pattern every N minutes`() {
        assertEquals(PixelShift.None, DisplayCare.shiftAt(DisplayConfig(), LocalTime(10, 7)))

        val display = DisplayConfig(pixelShift = true, pixelShiftEvery = 5)
        assertEquals(DisplayCare.shiftPattern[0], DisplayCare.shiftAt(display, LocalTime(0, 4)))
        assertEquals(DisplayCare.shiftPattern[1], DisplayCare.shiftAt(display, LocalTime(0, 5)))
        // 10:00 is minute 600 → step 120 → 120 % 9 = 3.
        assertEquals(DisplayCare.shiftPattern[3], DisplayCare.shiftAt(display, LocalTime(10, 0)))
    }

    @Test
    fun `the form round-trips the config`() {
        val display = DisplayConfig(dimDuring = DimDuring.OwnTimes, dimFrom = "23:00", dimBrightness = 15, pixelShift = true)
        val form = DisplayForm.formValue(display)
        assertEquals(JsonPrimitive("ownTimes"), form["dimDuring"])
        // Every field is in the form, so each has a value to show.
        assertEquals(DisplayForm.descriptor.fields.map { field -> field.key }.toSet(), form.keys)
        assertEquals(display, DisplayForm.fromFormValue(form))
    }

    @Test
    fun `the controller follows the minute ticks`() = runTest {
        val config = MutableStateFlow(AppConfig(display = DisplayConfig(dimDuring = DimDuring.DarkHours)))
        val minute = MutableStateFlow(LocalDateTime(2026, 11, 20, 21, 59))
        val controller = DisplayController(config, minute, backgroundScope)
        runCurrent()
        assertNull(controller.brightness.value)

        minute.value = LocalDateTime(2026, 11, 20, 22, 0)
        runCurrent()
        assertEquals(0.3f, controller.brightness.value)

        config.value = AppConfig()
        runCurrent()
        assertNull(controller.brightness.value)
    }
}
