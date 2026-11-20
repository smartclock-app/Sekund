package uk.dnpk.sekund.server.relay

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.slf4j.LoggerFactory
import uk.dnpk.sekund.protocol.SekundJson
import uk.dnpk.sekund.protocol.relay.RelayMessage
import uk.dnpk.sekund.server.db.OutboxTable
import uk.dnpk.sekund.server.db.ServerDatabase
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds

/**
 * Messages that must reach a device even if it's offline right now: webhook events and delivered
 * sign-ins. Each waits here until the device answers it with an `ack`; whatever is still waiting is
 * sent again every time the device reconnects ("at-least-once": a device may see a message twice and
 * ignores repeats by id).
 *
 * Waiting messages are rows in the database ([OutboxTable]), so they survive a server restart. At most
 * [MAX_PER_DEVICE] wait per device (the oldest are dropped), and none for longer than [KEEP_FOR]
 * ([sweep] deletes those).
 */
class Outbox(
    private val database: ServerDatabase,
    private val connectionOf: suspend (deviceId: String) -> DeviceConnection?,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
) {
    private val log = LoggerFactory.getLogger("Outbox")

    /** Queues [message] (whose id is [id]) for [deviceId] and sends it now if the device is connected. */
    suspend fun deliver(deviceId: String, id: String, message: RelayMessage) {
        val json = SekundJson.encodeToString(RelayMessage.serializer(), message)
        val now = clock.now()
        database.tx {
            // Queuing the same id twice replaces the earlier copy.
            OutboxTable.deleteWhere { (OutboxTable.deviceId eq deviceId) and (OutboxTable.messageId eq id) }
            OutboxTable.insert { row ->
                row[OutboxTable.deviceId] = deviceId
                row[OutboxTable.messageId] = id
                row[OutboxTable.message] = json
                row[OutboxTable.queuedAt] = now.toEpochMilliseconds()
                row[OutboxTable.expiresAt] = (now + KEEP_FOR).toEpochMilliseconds()
            }
            dropOldestOver(deviceId)
        }
        val connection = connectionOf(deviceId) ?: return
        scope.launch { send(connection, id, message) }
    }

    /** The device just (re)connected: sends everything still waiting for it, oldest first. */
    suspend fun resend(connection: DeviceConnection) {
        for ((id, message) in waiting(connection.deviceId)) {
            scope.launch { send(connection, id, message) }
        }
    }

    /** How many messages are waiting for [deviceId] (for tests and logs). */
    fun waitingFor(deviceId: String): Int = database.tx {
        OutboxTable.selectAll().where { OutboxTable.deviceId eq deviceId }.count().toInt()
    }

    /** Deletes messages that have waited longer than [KEEP_FOR]. Returns how many. */
    fun sweep(): Int = database.tx {
        val now = clock.now().toEpochMilliseconds()
        OutboxTable.deleteWhere { OutboxTable.expiresAt lessEq now }
    }

    /** The messages waiting for [deviceId] as (id, message) pairs, oldest first. */
    private fun waiting(deviceId: String): List<Pair<String, RelayMessage>> = database.tx {
        val now = clock.now().toEpochMilliseconds()
        OutboxTable.selectAll()
            .where { OutboxTable.deviceId eq deviceId }
            .orderBy(OutboxTable.seq, SortOrder.ASC)
            .filter { row -> row[OutboxTable.expiresAt] > now }
            .mapNotNull { row ->
                val message = decode(row[OutboxTable.message]) ?: return@mapNotNull null
                Pair(row[OutboxTable.messageId], message)
            }
    }

    /** Must be called inside a transaction. Keeps only the newest [MAX_PER_DEVICE] rows for [deviceId]. */
    private fun dropOldestOver(deviceId: String) {
        val seqs = OutboxTable.select(OutboxTable.seq)
            .where { OutboxTable.deviceId eq deviceId }
            .orderBy(OutboxTable.seq, SortOrder.DESC)
            .map { row -> row[OutboxTable.seq] }
        val tooOld = seqs.drop(MAX_PER_DEVICE)
        if (tooOld.isEmpty()) return
        OutboxTable.deleteWhere { OutboxTable.seq inList tooOld }
        log.warn("Dropped ${tooOld.size} undelivered message(s) for $deviceId (too many waiting)")
    }

    /** A stored message, or null if it can't be read any more (e.g. written by a newer server version). */
    private fun decode(json: String): RelayMessage? {
        try {
            return SekundJson.decodeFromString(RelayMessage.serializer(), json)
        } catch (error: IllegalArgumentException) { // SerializationException is one of these
            log.warn("Skipped a stored message that couldn't be read: ${error.message}")
            return null
        }
    }

    private suspend fun send(connection: DeviceConnection, id: String, message: RelayMessage) {
        try {
            val reply = connection.request(id, message, ACK_TIMEOUT)
            if (reply is RelayMessage.Ack) {
                database.tx {
                    OutboxTable.deleteWhere { (OutboxTable.deviceId eq connection.deviceId) and (OutboxTable.messageId eq id) }
                }
            }
        } catch (error: Exception) {
            // The connection broke; it'll be sent again when the device is back.
            log.debug("Couldn't deliver $id to ${connection.deviceId}: ${error.message}")
        }
    }

    companion object {
        const val MAX_PER_DEVICE = 100
        val ACK_TIMEOUT = 30.seconds

        /** How long a message waits for its device before it's dropped. */
        val KEEP_FOR: Duration = 7.days
    }
}
