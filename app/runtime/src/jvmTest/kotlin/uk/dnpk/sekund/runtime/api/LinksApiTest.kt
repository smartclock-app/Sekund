package uk.dnpk.sekund.runtime.api

import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** `POST /v1/links` and the `definitions.installFromUrl` action. */
class LinksApiTest {
    @Test
    fun aPairLinkShowsThePinAndConfirmsWithTheCompanionsId() = testApplication {
        val graph = startedTestGraph()
        application { deviceApiModule(graph.api) }
        val pairing = pair(client, graph)

        val opened = client.post("/v1/links") {
            signedIn(pairing)
            jsonBody("""{ "url": "sekund://pair?client=Tablet&id=companion-chosen-id-1" }""")
        }
        assertEquals(202, opened.status.value)

        val pin = withTimeout(5_000) {
            while (graph.alerts.alerts.value.values.none { alert -> alert.title == "Pair with Tablet?" }) delay(10)
            pinShownOnScreen(graph)
        }
        val confirmed = client.post("/v1/pair/confirm") { jsonBody("""{ "pairingId": "companion-chosen-id-1", "pin": "$pin" }""") }
        assertEquals(200, confirmed.status.value, confirmed.bodyAsText())
    }

    @Test
    fun anUnreadableLinkIsABadRequest() = testApplication {
        val graph = startedTestGraph()
        application { deviceApiModule(graph.api) }
        val pairing = pair(client, graph)

        val opened = client.post("/v1/links") { signedIn(pairing); jsonBody("""{ "url": "sekund://format-disk" }""") }
        assertEquals(400, opened.status.value)
    }

    @Test
    fun installFromUrlNeedsAUrlAndThenWaitsForTheScreen() = testApplication {
        val graph = startedTestGraph()
        application { deviceApiModule(graph.api) }
        val pairing = pair(client, graph)

        val missing = client.post("/v1/actions/definitions.installFromUrl") { signedIn(pairing) }
        assertEquals(400, missing.status.value)

        val started = client.post("/v1/actions/definitions.installFromUrl") {
            signedIn(pairing)
            jsonBody("""{ "url": "http://127.0.0.1:1/nothing.widget.json" }""")
        }.bodyAsText()
        assertTrue(started.contains("\"ok\":true") && started.contains("Waiting"), started)
    }
}
