package uk.dnpk.sekund.runtime.legacy

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OldAppFilesTest {
    private val root = Files.createTempDirectory("old-app-files").toFile()
    private val oldDir = root.resolve("old").apply { mkdirs() }
    private val configDir = root.resolve("config")

    @Test
    fun `copies the old config and styles into an empty config folder`() {
        oldDir.resolve("config.json").writeText("""{ "widgets": {} }""")
        oldDir.resolve("variables.css").writeText(":root {}")

        assertTrue(OldAppFiles.copyIfNeeded(oldDir, configDir))

        assertEquals("""{ "widgets": {} }""", configDir.resolve("config.json").readText())
        assertEquals(":root {}", configDir.resolve("variables.css").readText())
        assertTrue(oldDir.resolve("config.json").exists()) // left in place
    }

    @Test
    fun `never replaces an existing config`() {
        oldDir.resolve("config.json").writeText("old")
        configDir.mkdirs()
        configDir.resolve("config.json").writeText("new")

        assertFalse(OldAppFiles.copyIfNeeded(oldDir, configDir))
        assertEquals("new", configDir.resolve("config.json").readText())
    }

    @Test
    fun `does nothing without an old config`() {
        assertFalse(OldAppFiles.copyIfNeeded(oldDir, configDir))
        assertFalse(configDir.exists())
    }
}
