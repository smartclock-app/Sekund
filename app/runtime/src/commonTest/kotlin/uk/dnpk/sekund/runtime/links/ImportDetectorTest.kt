package uk.dnpk.sekund.runtime.links

import uk.dnpk.sekund.runtime.legacy.LEGACY_CONFIG
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ImportDetectorTest {
    private val widget = """
        {
          // comments and trailing commas are fine, like in the user's own files
          "manifest": { "id": "bins", "name": "Bin day", "version": "1.0.0" },
          "hosts": ["https://bins.example.com/", "{settings.server}"],
          "settings": { "fields": [{ "kind": "text", "key": "server", "label": "Server" }] },
          "source": { "url": "https://bins.example.com/api/next", "map": { "fields": { "day": "{${'$'}.date}" } } },
          "view": { "kind": "stat", "value": "{day}" },
        }
    """.trimIndent()

    private val authProvider = """
        {
          "id": "bins-auth",
          "name": "Bin council",
          "methods": [{ "type": "oauth2.authorizationCode", "authorizeUrl": "https://login.example.org/authorize",
                        "tokenUrl": "https://login.example.org/token", "scopes": [] }],
          "baseUrls": ["https://bins.example.com/"]
        }
    """.trimIndent()

    @Test
    fun `a widget file is recognised by its name and summarised`() {
        val detected = assertIs<DetectedImport.Widget>(ImportDetector.detect("https://example.com/bins.widget.json", widget))
        assertEquals("bins", detected.id)
        assertEquals("Widget", detected.summary.what)
        assertEquals("Bin day", detected.summary.name)
        assertEquals(listOf("bins.example.com", "an address you enter"), detected.summary.hosts)
    }

    @Test
    fun `an auth provider is recognised by its content too, and lists every host it signs in with`() {
        val detected = assertIs<DetectedImport.AuthProvider>(ImportDetector.detect("https://example.com/download?id=7", authProvider))
        assertEquals("bins-auth", detected.id)
        assertEquals("Bin council", detected.summary.name)
        assertEquals(listOf("bins.example.com", "login.example.org"), detected.summary.hosts)
    }

    @Test
    fun `an old config is recognised by its content`() {
        val detected = assertIs<DetectedImport.LegacyConfig>(ImportDetector.detect("https://example.com/config.json", LEGACY_CONFIG))
        assertTrue(detected.summary.notes.any { note -> note.contains("backup") })
        assertTrue(detected.summary.hosts.isEmpty())
    }

    @Test
    fun `a broken definition says why, using its file name to pick the parser`() {
        val detected = assertIs<DetectedImport.Unusable>(ImportDetector.detect("https://example.com/x.auth.json", """{"id": "x"}"""))
        assertTrue(detected.reason.startsWith("That sign-in provider can't be installed"))
    }

    @Test
    fun `anything else is unusable`() {
        assertIs<DetectedImport.Unusable>(ImportDetector.detect("https://example.com/page", "<html></html>"))
        assertIs<DetectedImport.Unusable>(ImportDetector.detect("https://example.com/data.json", """{"hello": 1}"""))
        assertIs<DetectedImport.Unusable>(ImportDetector.detect("https://example.com/list.json", "[1, 2]"))
    }
}
