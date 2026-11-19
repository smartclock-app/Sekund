package uk.dnpk.sekund.protocol.diagnostics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReportScrubbingTest {
    @Test
    fun `query strings are removed from URLs in text`() {
        val text = "Client request(GET https://api.example.com/v1/data?key=abc123&city=London) invalid: 401"
        assertEquals(
            "Client request(GET https://api.example.com/v1/data?[removed]) invalid: 401",
            ReportScrubbing.scrubText(text),
        )
    }

    @Test
    fun `every URL is scrubbed and the fragment kept`() {
        val text = "tried wss://ha.local:8123/api/websocket?token=x then http://10.0.0.2/p?a=1#top"
        assertEquals(
            "tried wss://ha.local:8123/api/websocket?[removed] then http://10.0.0.2/p?[removed]#top",
            ReportScrubbing.scrubText(text),
        )
    }

    @Test
    fun `text without query strings is left alone`() {
        val text = "Couldn't reach https://example.com/path: is this a question?"
        assertEquals(text, ReportScrubbing.scrubText(text))
    }

    @Test
    fun `sign-in headers are secret in any case`() {
        assertTrue(ReportScrubbing.isSecretHeader("Authorization"))
        assertTrue(ReportScrubbing.isSecretHeader("cookie"))
        assertTrue(ReportScrubbing.isSecretHeader("Set-Cookie"))
        assertFalse(ReportScrubbing.isSecretHeader("Accept"))
    }
}
