package uk.dnpk.sekund.runtime.diagnostics

import io.ktor.http.HttpStatusCode
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.utils.io.toByteArray
import io.sentry.Sentry
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The real Sentry SDK, sending to a fake Sentry server on this computer: what actually leaves the device. */
class RealSentryClientTest {
    private val received = LinkedBlockingQueue<String>()

    // Sentry posts "envelopes" (one JSON line per item, maybe gzipped) to /api/<project>/envelope/.
    private val server = embeddedServer(CIO, port = 0) {
        routing {
            post("/api/1/envelope/") {
                val bytes = call.receiveChannel().toByteArray()
                val isGzip = bytes.size > 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()
                val text = if (isGzip) GZIPInputStream(ByteArrayInputStream(bytes)).readBytes() else bytes
                received.add(text.decodeToString())
                call.respond(HttpStatusCode.OK)
            }
        }
    }.start(wait = false)

    @AfterTest
    fun stop() {
        RealSentryClient.stop()
        server.stop(0, 0)
    }

    @Test
    fun `a report carries the release, platform and tags, but no query strings`() {
        val port = runBlocking { server.engine.resolvedConnectors().first().port }
        RealSentryClient.start(SentryStart(dsn = "http://key@127.0.0.1:$port/1", release = "1.2.3", environment = "desktop"))

        RealSentryClient.addBreadcrumb(co.touchlab.kermit.Severity.Info, "Http", "Fetching https://host/q?apikey=breadcrumb-secret")
        RealSentryClient.captureError(
            IllegalStateException("Client request(GET https://host/p?token=exception-secret) invalid"),
            "Background work in 'kitchen' crashed",
            mapOf("plugin" to "weather", "instance.type" to "weather"),
        )
        Sentry.flush(5_000)

        val envelope = assertNotNull(received.poll(5, TimeUnit.SECONDS), "Sentry sent nothing")
        assertTrue("\"release\":\"1.2.3\"" in envelope, envelope)
        assertTrue("\"environment\":\"desktop\"" in envelope, envelope)
        assertTrue("\"plugin\":\"weather\"" in envelope, envelope)
        assertTrue("?[removed]" in envelope, envelope)
        // (Not just "secret": the report lists the app's libraries, and one is called secret-service.)
        assertFalse("exception-secret" in envelope, envelope)
        assertFalse("breadcrumb-secret" in envelope, envelope)
    }
}
