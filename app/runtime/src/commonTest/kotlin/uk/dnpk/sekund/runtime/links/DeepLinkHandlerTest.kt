package uk.dnpk.sekund.runtime.links

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.flow.first
import uk.dnpk.sekund.runtime.services.PendingConfirmation
import kotlinx.coroutines.test.runTest
import uk.dnpk.sekund.runtime.legacy.LEGACY_CONFIG
import uk.dnpk.sekund.runtime.services.AlertCenter
import uk.dnpk.sekund.runtime.services.ConfirmationCenter
import uk.dnpk.sekund.runtime.services.OverlayCenter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val WIDGET = """
{
  "manifest": { "id": "bins", "name": "Bin day", "version": "1.0.0" },
  "hosts": ["https://bins.example.com/"],
  "source": { "url": "https://bins.example.com/next", "map": { "fields": { "day": "{${'$'}.day}" } } },
  "view": { "kind": "stat", "value": "{day}" }
}
"""

class DeepLinkHandlerTest {
    /** Everything the handler did to the device, in order. */
    private val applied = mutableListOf<String>()

    private val files = mapOf(
        "https://example.com/bins.widget.json" to WIDGET,
        "https://example.com/config.json" to LEGACY_CONFIG,
    )

    private val http = HttpClient(MockEngine) {
        engine {
            addHandler { request ->
                val text = files[request.url.toString()]
                if (text == null) respondError(HttpStatusCode.NotFound) else respond(text)
            }
        }
    }

    private val confirmations = ConfirmationCenter(OverlayCenter())
    private val alerts = AlertCenter()

    private fun TestScope.handler() = DeepLinkHandler(
        http = http,
        confirmations = confirmations,
        alerts = alerts,
        targets = ImportTargets(
            installWidget = { id, _ -> applied.add("widget $id"); emptyList() },
            installAuthProvider = { id, _ -> applied.add("auth $id"); emptyList() },
            importLegacyConfig = { applied.add("config") },
        ),
        startPairing = { client, id -> applied.add("pair $client $id") },
        scope = backgroundScope,
    )

    /** The download happens on the mock engine's own thread, so wait for the question rather than run the test's queue. */
    private suspend fun waitForQuestion(): PendingConfirmation = confirmations.pending.first { list -> list.isNotEmpty() }.single()

    @Test
    fun `an allowed import is installed`() = runTest {
        val result = async { handler().open("sekund://import?url=https://example.com/bins.widget.json") }
        val question = waitForQuestion()
        assertEquals("Install widget 'Bin day'?", question.title)
        assertTrue(question.details.contains("Contacts: bins.example.com"), question.details.toString())
        question.answer(allow = true)

        assertTrue(result.await().ok)
        assertEquals(listOf("widget bins"), applied)
    }

    @Test
    fun `a denied import applies nothing`() = runTest {
        val result = async { handler().open("sekund://import?url=https://example.com/config.json") }
        waitForQuestion().answer(allow = false)

        assertFalse(result.await().ok)
        assertTrue(applied.isEmpty())
    }

    @Test
    fun `nothing is applied when nobody answers`() = runTest {
        val result = handler().installFromUrl("https://example.com/bins.widget.json")

        assertFalse(result.ok)
        assertTrue(applied.isEmpty())
    }

    @Test
    fun `installFromUrl refuses a whole config without asking`() = runTest {
        val result = handler().installFromUrl("https://example.com/config.json")

        assertFalse(result.ok)
        assertTrue(result.message.contains("sekund://import"), result.message)
        assertTrue(confirmations.pending.value.isEmpty())
        assertTrue(applied.isEmpty())
    }

    @Test
    fun `a download that fails is shown on screen`() = runTest {
        val result = handler().open("sekund://import?url=https://example.com/missing.json")

        assertFalse(result.ok)
        assertTrue(result.message.contains("404"), result.message)
        assertEquals("Link not used", alerts.alerts.value.values.single().title)
    }

    @Test
    fun `a pair link starts pairing with the companion's id`() = runTest {
        val result = handler().open("sekund://pair?client=Phone&id=abcdefghijklmnop")

        assertTrue(result.ok)
        assertEquals(listOf("pair Phone abcdefghijklmnop"), applied)
    }
}
