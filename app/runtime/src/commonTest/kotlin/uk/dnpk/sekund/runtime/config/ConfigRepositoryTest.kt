package uk.dnpk.sekund.runtime.config

import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.protocol.config.Orientation
import uk.dnpk.sekund.protocol.config.LayoutConfig
import kotlinx.coroutines.test.runTest
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString
import kotlinx.io.writeString
import uk.dnpk.sekund.runtime.newTestPaths
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private fun writeText(file: Path, text: String) {
    SystemFileSystem.createDirectories(file.parent!!)
    SystemFileSystem.sink(file).buffered().use { sink -> sink.writeString(text) }
}

private fun readText(file: Path): String = SystemFileSystem.source(file).buffered().use { source -> source.readString() }

/** A clock we move forward by hand, so backups get different timestamps. */
private class StepClock : Clock {
    var current = Instant.parse("2026-01-01T00:00:00Z")

    override fun now(): Instant = current
}

class ConfigRepositoryTest {
    private val defaults = AppConfig(layout = LayoutConfig(sidebar = listOf("calendar")))

    @Test
    fun `a missing config file is created with the defaults`() = runTest {
        val paths = newTestPaths()
        val repository = ConfigRepository(paths)

        repository.load { defaults }

        assertEquals(defaults, repository.config.value)
        assertTrue(SystemFileSystem.exists(paths.configFile))
        assertTrue(readText(paths.configFile).contains("\"calendar\""))
    }

    @Test
    fun `an existing file is read, and missing or invalid fields use defaults`() = runTest {
        val paths = newTestPaths()
        writeText(paths.configFile, """{ "orientation": "sideways", "clock": { "use24Hour": true } }""")
        val repository = ConfigRepository(paths)

        repository.load { defaults }

        assertEquals(Orientation.Landscape, repository.config.value.orientation) // "sideways" isn't valid
        assertTrue(repository.config.value.clock.use24Hour)
        assertTrue(repository.config.value.clock.showSeconds) // missing, so default
        assertNull(repository.loadProblem.value)
    }

    @Test
    fun `a broken file is reported and never overwritten`() = runTest {
        val paths = newTestPaths()
        writeText(paths.configFile, "{ this is not json")
        val repository = ConfigRepository(paths)

        repository.load { defaults }
        val saved = repository.update { config -> config.copy(orientation = Orientation.Portrait) }

        assertNotNull(repository.loadProblem.value)
        assertEquals(defaults, repository.config.value)
        assertFalse(saved)
        assertEquals("{ this is not json", readText(paths.configFile))
    }

    @Test
    fun `the problem shown on screen is one short line`() = runTest {
        val paths = newTestPaths()
        // A trailing comma: the parser's message has hint lines and a copy of the file after its first line.
        writeText(paths.configFile, "{ \"orientation\": \"portrait\", }")
        val repository = ConfigRepository(paths)

        repository.load { defaults }

        val problem = repository.loadProblem.value
        assertNotNull(problem)
        assertFalse(problem.contains("\n"), problem)
        assertFalse(problem.contains("JSON input"), problem)
    }

    @Test
    fun `shortParserMessage keeps the first line and cuts very long ones`() {
        assertEquals("Bad token at offset 3", shortParserMessage("Bad token at offset 3\nHint\nJSON input: {"))
        assertEquals("unknown error", shortParserMessage(null))
        assertEquals(10, shortParserMessage("x".repeat(50), maxLength = 10).length)
    }

    @Test
    fun `updates are saved to the file`() = runTest {
        val paths = newTestPaths()
        val repository = ConfigRepository(paths)
        repository.load { defaults }

        repository.update { config -> config.copy(orientation = Orientation.Portrait) }

        val reloaded = ConfigRepository(paths)
        reloaded.load { AppConfig() }
        assertEquals(Orientation.Portrait, reloaded.config.value.orientation)
    }

    @Test
    fun `only the newest backups are kept`() = runTest {
        val paths = newTestPaths()
        val clock = StepClock()
        val repository = ConfigRepository(paths, clock = clock)
        repository.load { defaults }

        repeat(7) {
            repository.backup(keep = 5)
            clock.current += 1.minutes
        }

        val backups = SystemFileSystem.list(paths.backupDir).map { file -> file.name }.sorted()
        assertEquals(5, backups.size)
        assertEquals("config-2026-01-01T00-02-00Z.json", backups.first()) // the two oldest were deleted
    }

    @Test
    fun `reloading after our own write does nothing`() = runTest {
        val paths = newTestPaths()
        val repository = ConfigRepository(paths)
        repository.load { defaults }
        repository.update { config -> config.copy(orientation = Orientation.Portrait) }

        assertEquals(ReloadResult.Unchanged, repository.reload())
    }

    @Test
    fun `a hand edit is applied by reload`() = runTest {
        val paths = newTestPaths()
        val repository = ConfigRepository(paths)
        repository.load { defaults }

        writeText(paths.configFile, """{ "orientation": "portrait" }""")

        assertEquals(ReloadResult.Reloaded, repository.reload())
        assertEquals(Orientation.Portrait, repository.config.value.orientation)
        assertNull(repository.loadProblem.value)
    }

    @Test
    fun `a broken hand edit keeps the last good config and is never overwritten`() = runTest {
        val paths = newTestPaths()
        val repository = ConfigRepository(paths)
        repository.load { defaults }
        repository.update { config -> config.copy(orientation = Orientation.Portrait) }

        val broken = """{ "orientation": "portrait", """
        writeText(paths.configFile, broken)

        assertEquals(ReloadResult.Invalid, repository.reload())
        assertEquals(Orientation.Portrait, repository.config.value.orientation)
        assertNotNull(repository.loadProblem.value)
        assertFalse(repository.update { config -> config.copy(clockFace = "other") })
        assertEquals(broken, readText(paths.configFile))

        // Fixing the file clears the problem and allows saving again.
        writeText(paths.configFile, """{ "orientation": "landscape" }""")
        assertEquals(ReloadResult.Reloaded, repository.reload())
        assertNull(repository.loadProblem.value)
        assertTrue(repository.update { config -> config.copy(clockFace = "other") })
    }

    @Test
    fun `saving picks up a hand edit that wasn't reloaded yet instead of overwriting it`() = runTest {
        val paths = newTestPaths()
        val repository = ConfigRepository(paths)
        repository.load { defaults }
        val etagBefore = repository.etag

        writeText(paths.configFile, """{ "orientation": "portrait" }""")
        val result = repository.updateIfMatch(etagBefore) { config -> config.copy(clockFace = "other") }

        // The caller hadn't seen the hand edit, so their change is refused rather than overwriting it.
        assertTrue(result is ConditionalUpdate.Conflict)
        assertEquals(Orientation.Portrait, repository.config.value.orientation)

        repository.update { config -> config.copy(clockFace = "other") }
        assertEquals(Orientation.Portrait, repository.config.value.orientation)
        assertEquals("other", repository.config.value.clockFace)
    }
}
