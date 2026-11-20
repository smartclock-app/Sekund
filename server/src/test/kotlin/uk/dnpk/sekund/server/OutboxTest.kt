package uk.dnpk.sekund.server

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import uk.dnpk.sekund.protocol.relay.RelayMessage
import uk.dnpk.sekund.server.relay.Outbox
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class OutboxTest {
    /** A clock the test moves by hand. */
    private class TestClock(var now: Instant) : Clock {
        override fun now(): Instant = now
    }

    private val clock = TestClock(Instant.parse("2026-11-20T12:00:00Z"))

    /** An outbox whose devices are never online, so everything stays queued. */
    private val outbox = Outbox(
        database = newTestServer().database,
        connectionOf = { null },
        scope = CoroutineScope(Dispatchers.Default),
        clock = clock,
    )

    private fun event(id: String) = RelayMessage.WebhookEvent(id = id, key = "a/b")

    @Test
    fun `at most MAX_PER_DEVICE messages wait for a device`() = runTest {
        repeat(Outbox.MAX_PER_DEVICE + 5) { index -> outbox.deliver("dev_a", "wh_$index", event("wh_$index")) }
        outbox.deliver("dev_b", "wh_x", event("wh_x"))

        assertEquals(Outbox.MAX_PER_DEVICE, outbox.waitingFor("dev_a"))
        assertEquals(1, outbox.waitingFor("dev_b"))
    }

    @Test
    fun `queuing the same id again replaces it`() = runTest {
        outbox.deliver("dev_a", "wh_1", event("wh_1"))
        outbox.deliver("dev_a", "wh_1", event("wh_1"))
        assertEquals(1, outbox.waitingFor("dev_a"))
    }

    @Test
    fun `the sweep drops messages that waited too long`() = runTest {
        outbox.deliver("dev_a", "wh_old", event("wh_old"))
        clock.now += Outbox.KEEP_FOR - 1.hours
        outbox.deliver("dev_a", "wh_new", event("wh_new"))

        clock.now += 2.hours
        assertEquals(1, outbox.sweep())
        assertEquals(1, outbox.waitingFor("dev_a"))
    }
}
