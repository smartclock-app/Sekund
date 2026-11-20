package uk.dnpk.sekund.server

import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.server.testing.testApplication
import uk.dnpk.sekund.protocol.relay.RelayMessage
import uk.dnpk.sekund.server.config.ServerConfig
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * What waits for a device is kept in the database, so a restarted server (a new SekundServer on the
 * same database file, in a second testApplication) still delivers it.
 */
class ServerRestartTest {
    private val config = ServerConfig(publicUrl = "https://sekund.example.org")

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
}
