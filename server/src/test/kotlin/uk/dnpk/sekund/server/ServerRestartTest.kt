package uk.dnpk.sekund.server

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import io.ktor.server.testing.testApplication
import uk.dnpk.sekund.protocol.relay.RelayMessage
import uk.dnpk.sekund.server.config.OAuthClientConfig
import uk.dnpk.sekund.server.config.ServerConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * What waits for a device is kept in the database, so a restarted server (a new SekundServer on the
 * same database file, in a second testApplication) still delivers it.
 */
class ServerRestartTest {
    private val config = ServerConfig(
        publicUrl = "https://sekund.example.org",
        oauth = mapOf(
            "google" to OAuthClientConfig(
                clientId = "server-client",
                clientSecret = "server-secret",
                authorizeUrl = "https://accounts.example.com/auth",
                tokenUrl = "https://tokens.example.com/token",
            ),
        ),
    )

    /** A pretend provider whose token endpoint accepts any code. */
    private val provider = HttpClient(
        MockEngine {
            respond("""{"access_token":"access-1","refresh_token":"refresh-1","expires_in":3600}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        },
    )

    @Test
    fun `an event queued while the device is offline is delivered after a restart`() {
        val databaseFile = newTestDatabaseFile()
        var deviceToken = ""

        // First run: the device registers a hook and goes offline; then the hook is called.
        testApplication {
            val server = newTestServer(config, databaseFile = databaseFile)
            val client = startServer(server)
            val (device, token) = claimedDevice(client, client.signUp("sam"))
            deviceToken = token
            device.send(RelayMessage.WebhookRegister(id = "1", key = "a/b"))
            val path = device.expect<RelayMessage.WebhookRegistered>().url.removePrefix("https://sekund.example.org")
            device.close()

            client.post(path) { setBody("while the server was down") }
            assertEquals(1, server.outbox.waitingFor("dev_test"))
        }

        // Second run: a new server on the same file. The device reconnects and still gets the event.
        testApplication {
            val server = newTestServer(config, databaseFile = databaseFile)
            val client = startServer(server)
            val device = FakeDevice.connect(client, token = deviceToken)
            device.expect<RelayMessage.Welcome>()
            val event = device.expect<RelayMessage.WebhookEvent>()
            assertEquals("a/b", event.key)
            assertEquals("while the server was down", event.body)

            device.send(RelayMessage.Ack(event.id))
            eventually { server.outbox.waitingFor("dev_test") == 0 }
        }
    }

    @Test
    fun `a sign-in started before a restart can finish after it`() {
        val databaseFile = newTestDatabaseFile()
        var deviceToken = ""
        var flowId = ""
        var state = ""

        // First run: the device starts a sign-in and the person opens the link (and goes to the provider).
        testApplication {
            val client = startServer(newTestServer(config, provider, databaseFile))
            val browser = createClient { followRedirects = false }
            val (device, token) = claimedDevice(client, client.signUp("sam"))
            deviceToken = token
            device.send(RelayMessage.OAuthStart(id = "o1", provider = "google"))
            val started = device.expect<RelayMessage.OAuthStarted>()
            flowId = started.flowId
            val redirect = browser.get(started.url.removePrefix("https://sekund.example.org"))
            state = Url(redirect.headers[HttpHeaders.Location]!!).parameters["state"]!!
        }

        // Second run: the provider sends the browser back to the restarted server; the device gets the tokens.
        testApplication {
            val client = startServer(newTestServer(config, provider, databaseFile))
            val done = client.get("/oauth/google/callback?code=the-code&state=$state")
            assertTrue(done.bodyAsText().contains("Signed in"))

            val device = FakeDevice.connect(client, token = deviceToken)
            device.expect<RelayMessage.Welcome>()
            val delivered = device.expect<RelayMessage.CredentialDelivered>()
            assertEquals(flowId, delivered.flowId)
            assertEquals("access-1", delivered.accessToken)
            device.send(RelayMessage.Ack(delivered.id))
        }
    }
}
