package uk.dnpk.sekund.runtime.config

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.protocol.config.Orientation
import uk.dnpk.sekund.runtime.newTestPaths
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Duration.Companion.seconds

/**
 * The real desktop watcher on a temporary folder. On macOS the JDK only checks for changes every few
 * seconds, so the waits here are generous.
 */
class ConfigFileWatcherTest {
    @Test
    fun `our own writes are ignored, hand edits are applied, and broken edits leave the file alone`() = runBlocking {
        val paths = newTestPaths()
        val config = ConfigRepository(paths)
        config.load { AppConfig() }
        val live = LiveConfigReload(
            changes = ConfigFileWatcher(paths).changes(),
            config = config,
            reloadWidgets = { false },
            reloadAuthProviders = { false },
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val outcomes = Channel<ReloadOutcome>(Channel.UNLIMITED)
        scope.launch { live.reloads.collect { outcome -> outcomes.send(outcome) } }
        live.start(scope)
        // Give the watcher a moment to register its folders before changing anything.
        delay(500)

        try {
            // 1. Sekund saves: the watcher notices, but the content is ours, so nothing is reloaded.
            config.update { current -> current.copy(clockFace = "ours") }
            assertEquals(ReloadOutcome(ConfigArea.Config, ReloadResult.Unchanged), next(outcomes))

            // 2. Someone edits the file by hand: applied.
            val configFile = File(paths.configFile.toString())
            configFile.writeText("""{ "orientation": "portrait" }""")
            assertEquals(ReloadOutcome(ConfigArea.Config, ReloadResult.Reloaded), next(outcomes))
            assertEquals(Orientation.Portrait, config.config.value.orientation)

            // 3. A broken edit: reported, the last good config keeps running, the file is untouched.
            val broken = """{ "orientation": "landscape", """
            configFile.writeText(broken)
            assertEquals(ReloadOutcome(ConfigArea.Config, ReloadResult.Invalid), next(outcomes))
            assertEquals(Orientation.Portrait, config.config.value.orientation)
            assertNotNull(config.loadProblem.value)
            assertEquals(broken, configFile.readText())
        } finally {
            scope.cancel()
        }
    }

    private suspend fun next(outcomes: Channel<ReloadOutcome>): ReloadOutcome = withTimeout(30.seconds) { outcomes.receive() }
}
