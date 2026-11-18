package uk.dnpk.sekund.runtime.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalTime
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import uk.dnpk.sekund.protocol.config.ThemeConfig
import uk.dnpk.sekund.protocol.config.ThemeMode
import uk.dnpk.sekund.sdk.theme.ColorToken
import uk.dnpk.sekund.sdk.theme.NumberToken
import uk.dnpk.sekund.ui.theme.SekundPalettes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val noon = LocalTime(12, 0)

private val todayColor = ColorToken("calendar.todayColor", "Today", light = Color(0xFF111111), dark = Color(0xFF222222))
private val scrimStrength = NumberToken("slideshow.scrimStrength", "Shade", light = 50, dark = 70, min = 0, max = 100)

class ThemeResolverTest {

    // ---- The Auto schedule ---------------------------------------------------------------------

    @Test
    fun `an overnight schedule is dark late in the evening and early in the morning`() {
        val schedule = DarkSchedule(LocalTime(22, 0), LocalTime(7, 0))
        assertFalse(schedule.isDarkAt(LocalTime(21, 59)))
        assertTrue(schedule.isDarkAt(LocalTime(22, 0)))
        assertTrue(schedule.isDarkAt(LocalTime(23, 59)))
        assertTrue(schedule.isDarkAt(LocalTime(0, 0)))
        assertTrue(schedule.isDarkAt(LocalTime(6, 59)))
        assertFalse(schedule.isDarkAt(LocalTime(7, 0)))
        assertFalse(schedule.isDarkAt(noon))
    }

    @Test
    fun `a same-day schedule is only dark in between`() {
        val schedule = DarkSchedule(LocalTime(13, 0), LocalTime(15, 0))
        assertFalse(schedule.isDarkAt(LocalTime(12, 59)))
        assertTrue(schedule.isDarkAt(LocalTime(14, 0)))
        assertFalse(schedule.isDarkAt(LocalTime(15, 0)))
        assertFalse(schedule.isDarkAt(LocalTime(0, 30)))
    }

    @Test
    fun `equal times mean never dark`() {
        assertFalse(DarkSchedule(LocalTime(8, 0), LocalTime(8, 0)).isDarkAt(LocalTime(8, 0)))
    }

    @Test
    fun `times are read as HH colon MM`() {
        assertEquals(LocalTime(7, 5), DarkSchedule.parseTime("07:05"))
        assertEquals(LocalTime(7, 0), DarkSchedule.parseTime("7:00"))
        assertNull(DarkSchedule.parseTime("24:00"))
        assertNull(DarkSchedule.parseTime("7pm"))
        assertNull(DarkSchedule.parseTime("07:5"))
    }

    @Test
    fun `auto mode follows the schedule across midnight`() {
        val theme = ThemeConfig(mode = ThemeMode.Auto, darkFrom = "21:30", darkUntil = "06:15")
        assertTrue(ThemeResolver.resolve(theme, LocalTime(23, 0), emptyList()).isDark)
        assertTrue(ThemeResolver.resolve(theme, LocalTime(3, 0), emptyList()).isDark)
        assertFalse(ThemeResolver.resolve(theme, LocalTime(6, 15), emptyList()).isDark)
        assertEquals(SekundPalettes.Light, ThemeResolver.resolve(theme, noon, emptyList()).tokens.colors)
    }

    @Test
    fun `a bad schedule time is reported and the default used`() {
        val theme = ThemeConfig(mode = ThemeMode.Auto, darkFrom = "late", darkUntil = "07:00")
        val resolved = ThemeResolver.resolve(theme, LocalTime(22, 30), emptyList())
        assertTrue(resolved.isDark) // 22:00 default
        assertEquals(listOf("darkFrom"), resolved.issues.map { issue -> issue.path })
    }

    @Test
    fun `light and dark modes ignore the clock`() {
        assertFalse(ThemeResolver.resolve(ThemeConfig(mode = ThemeMode.Light), LocalTime(23, 0), emptyList()).isDark)
        val dark = ThemeResolver.resolve(ThemeConfig(mode = ThemeMode.Dark), noon, emptyList())
        assertTrue(dark.isDark)
        assertEquals(SekundPalettes.Dark, dark.tokens.colors)
    }

    // ---- Overrides -----------------------------------------------------------------------------

    @Test
    fun `overrides apply to both modes, and a mode's own values win`() {
        val theme = ThemeConfig(
            mode = ThemeMode.Dark,
            overrides = mapOf(
                "accent" to JsonPrimitive("#FF0000"),
                "warning" to JsonPrimitive("#00FF00"),
                "cardRadius" to JsonPrimitive(12),
                "fontScale" to JsonPrimitive("1.25"),
                "dark" to JsonObject(mapOf("accent" to JsonPrimitive("#0000FF"))),
                "light" to JsonObject(mapOf("card" to JsonPrimitive("#EEEEEE"))),
            ),
        )
        val resolved = ThemeResolver.resolve(theme, noon, emptyList())
        assertEquals(emptyList(), resolved.issues)
        val tokens = resolved.tokens
        assertEquals(Color(0xFF0000FF), tokens.colors.accent)
        assertEquals(Color(0xFF00FF00), tokens.colors.warning)
        assertEquals(SekundPalettes.Dark.card, tokens.colors.card) // the light-only value doesn't apply
        assertEquals(12.dp, tokens.cardRadius)
        assertEquals(1.25f, tokens.fontScale)
    }

    @Test
    fun `invalid overrides become issues and fall back to the defaults`() {
        val theme = ThemeConfig(
            overrides = mapOf(
                "accent" to JsonPrimitive("blue"),
                "cardRadius" to JsonPrimitive(500),
                "sparkle" to JsonPrimitive(true),
                "dark" to JsonPrimitive("#000000"),
                "light" to JsonObject(mapOf("card" to JsonPrimitive(3))),
            ),
        )
        val resolved = ThemeResolver.resolve(theme, noon, emptyList())
        assertEquals(
            listOf("overrides.accent", "overrides.cardRadius", "overrides.sparkle", "overrides.dark", "overrides.light.card"),
            resolved.issues.map { issue -> issue.path },
        )
        assertEquals(SekundPalettes.Light, resolved.tokens.colors)
        assertEquals(24.dp, resolved.tokens.cardRadius)
    }

    @Test
    fun `the other mode's overrides are checked too`() {
        val theme = ThemeConfig(overrides = mapOf("dark" to JsonObject(mapOf("accent" to JsonPrimitive("nope")))))
        val resolved = ThemeResolver.resolve(theme, noon, emptyList())
        assertFalse(resolved.isDark)
        assertEquals(listOf("overrides.dark.accent"), resolved.issues.map { issue -> issue.path })
    }

    // ---- Plugin tokens -------------------------------------------------------------------------

    @Test
    fun `plugin tokens get their mode's default and can be overridden`() {
        val plugins = listOf(todayColor, scrimStrength)
        val light = ThemeResolver.resolve(ThemeConfig(), noon, plugins).tokens
        assertEquals(Color(0xFF111111), light.pluginColors["calendar.todayColor"])
        assertEquals(50, light.pluginNumbers["slideshow.scrimStrength"])

        val theme = ThemeConfig(
            mode = ThemeMode.Dark,
            overrides = mapOf(
                "dark" to JsonObject(
                    mapOf(
                        "calendar.todayColor" to JsonPrimitive("#ABCDEF"),
                        "slideshow.scrimStrength" to JsonPrimitive(30),
                    ),
                ),
            ),
        )
        val dark = ThemeResolver.resolve(theme, noon, plugins)
        assertEquals(emptyList(), dark.issues)
        assertEquals(Color(0xFFABCDEF), dark.tokens.pluginColors["calendar.todayColor"])
        assertEquals(30, dark.tokens.pluginNumbers["slideshow.scrimStrength"])
    }

    @Test
    fun `plugin number tokens must be whole and in range`() {
        val theme = ThemeConfig(
            overrides = mapOf(
                "slideshow.scrimStrength" to JsonPrimitive(101),
                "light" to JsonObject(mapOf("slideshow.scrimStrength" to JsonPrimitive(2.5))),
            ),
        )
        val resolved = ThemeResolver.resolve(theme, noon, listOf(scrimStrength))
        assertEquals(2, resolved.issues.size)
        assertEquals(50, resolved.tokens.pluginNumbers["slideshow.scrimStrength"])
    }
}
