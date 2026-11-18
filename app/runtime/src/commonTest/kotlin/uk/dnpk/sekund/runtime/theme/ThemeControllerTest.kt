package uk.dnpk.sekund.runtime.theme

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.protocol.config.ThemeConfig
import uk.dnpk.sekund.protocol.config.ThemeMode
import uk.dnpk.sekund.runtime.services.SharedEventBus
import uk.dnpk.sekund.sdk.context.ThemeChanged
import uk.dnpk.sekund.sdk.context.on
import uk.dnpk.sekund.sdk.theme.ThemeToken
import uk.dnpk.sekund.ui.theme.SekundPalettes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The minute ticks and config.json are plain MutableStateFlows here, so the test moves time by hand.

@OptIn(ExperimentalCoroutinesApi::class)
class ThemeControllerTest {
    @Test
    fun `auto mode switches at the scheduled minute and tells plugins`() = runTest {
        val config = MutableStateFlow(AppConfig(theme = ThemeConfig(mode = ThemeMode.Auto, darkFrom = "22:00", darkUntil = "07:00")))
        val minute = MutableStateFlow(LocalDateTime(2026, 11, 18, 21, 59))
        val events = SharedEventBus()
        val controller = ThemeController(config, minute, MutableStateFlow(emptyList<ThemeToken>()), events, backgroundScope)

        val published = mutableListOf<ThemeChanged>()
        backgroundScope.launch { events.on<ThemeChanged>().collect { event -> published.add(event) } }
        controller.start()
        runCurrent()
        assertFalse(controller.isDark.value)
        assertEquals(emptyList(), published)

        minute.value = LocalDateTime(2026, 11, 18, 22, 0)
        runCurrent()
        assertTrue(controller.isDark.value)
        assertEquals(SekundPalettes.Dark, controller.tokens.value.colors)
        assertEquals(listOf(ThemeChanged(isDark = true)), published)

        // Changing the mode in config.json applies straight away.
        config.value = AppConfig(theme = ThemeConfig(mode = ThemeMode.Light))
        runCurrent()
        assertFalse(controller.isDark.value)
        assertEquals(listOf(ThemeChanged(isDark = true), ThemeChanged(isDark = false)), published)
    }
}
