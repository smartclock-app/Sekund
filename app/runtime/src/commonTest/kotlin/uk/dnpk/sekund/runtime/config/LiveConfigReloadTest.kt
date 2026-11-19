package uk.dnpk.sekund.runtime.config

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.runtime.newTestPaths
import kotlin.test.Test
import kotlin.test.assertEquals

class LiveConfigReloadTest {
    @Test
    fun `a burst of changes is applied once per area, after things go quiet`() = runTest {
        val changes = Channel<ConfigArea>(Channel.UNLIMITED)
        val config = ConfigRepository(newTestPaths())
        config.load { AppConfig() }
        var widgetReloads = 0
        val live = LiveConfigReload(
            changes = changes.receiveAsFlow(),
            config = config,
            reloadWidgets = {
                widgetReloads += 1
                true
            },
            reloadAuthProviders = { false },
        )
        val outcomes = mutableListOf<ReloadOutcome>()
        backgroundScope.launch { live.reloads.collect { outcome -> outcomes.add(outcome) } }
        live.start(backgroundScope)

        // An editor saving twice, plus a widget file, each under 300 ms apart.
        changes.send(ConfigArea.Config)
        delay(100)
        changes.send(ConfigArea.Widgets)
        delay(100)
        changes.send(ConfigArea.Config)
        advanceTimeBy(250)
        runCurrent()
        assertEquals(emptyList(), outcomes) // still waiting for things to go quiet

        advanceTimeBy(100)
        runCurrent()
        assertEquals(
            listOf(ReloadOutcome(ConfigArea.Config, ReloadResult.Unchanged), ReloadOutcome(ConfigArea.Widgets, ReloadResult.Reloaded)),
            outcomes,
        )
        assertEquals(1, widgetReloads)
    }
}
