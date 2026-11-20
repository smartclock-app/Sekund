package uk.dnpk.sekund.runtime.links

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DeepLinksTest {
    private fun valid(text: String): DeepLink = assertIs<ParsedLink.Valid>(DeepLinks.parse(text)).link

    private fun invalidReason(text: String): String = assertIs<ParsedLink.Invalid>(DeepLinks.parse(text)).reason

    @Test
    fun `an import link carries the decoded address`() {
        val link = valid("sekund://import?url=https%3A%2F%2Fexample.com%2Fbins.widget.json%3Fv%3D2")
        assertEquals(DeepLink.Import("https://example.com/bins.widget.json?v=2"), link)
    }

    @Test
    fun `the scheme and action are case-insensitive and a trailing slash is fine`() {
        assertEquals(DeepLink.Import("http://nas.local/x.json"), valid("SEKUND://Import/?url=http://nas.local/x.json"))
    }

    @Test
    fun `an import needs an http or https address`() {
        assertTrue(invalidReason("sekund://import").contains("url="))
        assertTrue(invalidReason("sekund://import?url=file:///etc/passwd").contains("http"))
        assertTrue(invalidReason("sekund://import?url=https://").contains("http"))
    }

    @Test
    fun `a pair link carries the client name and the companion's pairing id`() {
        val link = valid("sekund://pair?client=Danny%27s%20phone&id=abcdefghijklmnop")
        assertEquals(DeepLink.Pair(clientName = "Danny's phone", pairingId = "abcdefghijklmnop"), link)
    }

    @Test
    fun `a pair link needs a name and a long enough id`() {
        assertTrue(invalidReason("sekund://pair?id=abcdefghijklmnop").contains("client"))
        assertTrue(invalidReason("sekund://pair?client=Phone&id=short").contains("id="))
        assertTrue(invalidReason("sekund://pair?client=Phone&id=abcdefghijklmnop%2F..").contains("id="))
    }

    @Test
    fun `other links are refused`() {
        assertTrue(invalidReason("https://example.com").contains("sekund://"))
        assertTrue(invalidReason("sekund://format-disk").contains("format-disk"))
        assertTrue(invalidReason("sekund://").contains("what to do"))
    }
}
