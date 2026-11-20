package uk.dnpk.sekund.server.oauth

import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import uk.dnpk.sekund.protocol.SekundJson
import uk.dnpk.sekund.protocol.relay.RelayMessage
import uk.dnpk.sekund.server.db.OAuthFlowsTable
import uk.dnpk.sekund.server.db.ServerDatabase
import kotlin.time.Clock
import kotlin.time.Instant

/** A sign-in that's been started but not finished. */
data class OAuthFlow(
    val flowId: String,
    val deviceId: String,
    val provider: String,
    /** The device's `oauth.start`: scopes and extra parameters for the provider. */
    val request: RelayMessage.OAuthStart,
    /** Sent to the provider and back, to find this flow again in the callback. */
    val state: String,
    /** The PKCE secret; its hash goes to the provider (see OAuthHost.challengeOf). */
    val codeVerifier: String,
    val expiresAt: Instant,
)

/**
 * Unfinished sign-ins, kept in the database ([OAuthFlowsTable]) so a sign-in started before a server
 * restart can still finish after it. Expired ones are never returned, and [sweep] deletes them.
 */
class OAuthFlowStore(
    private val database: ServerDatabase,
    private val clock: Clock = Clock.System,
) {
    fun add(flow: OAuthFlow) {
        database.tx {
            OAuthFlowsTable.insert { row ->
                row[OAuthFlowsTable.flowId] = flow.flowId
                row[OAuthFlowsTable.deviceId] = flow.deviceId
                row[OAuthFlowsTable.provider] = flow.provider
                row[OAuthFlowsTable.request] = SekundJson.encodeToString(RelayMessage.serializer(), flow.request)
                row[OAuthFlowsTable.state] = flow.state
                row[OAuthFlowsTable.codeVerifier] = flow.codeVerifier
                row[OAuthFlowsTable.expiresAt] = flow.expiresAt.toEpochMilliseconds()
            }
        }
    }

    /** The unexpired flow [flowId], or null. */
    fun find(flowId: String): OAuthFlow? = database.tx {
        val row = OAuthFlowsTable.selectAll().where { OAuthFlowsTable.flowId eq flowId }.singleOrNull() ?: return@tx null
        toFlow(row)?.takeIf { flow -> flow.expiresAt > clock.now() }
    }

    /**
     * Removes and returns the flow for [provider] with [state], so each sign-in can finish only once.
     * Returns it even if it has expired (the caller says so); null if there's no such flow.
     */
    fun take(provider: String, state: String): OAuthFlow? = database.tx {
        val matches = (OAuthFlowsTable.state eq state) and (OAuthFlowsTable.provider eq provider)
        val row = OAuthFlowsTable.selectAll().where { matches }.singleOrNull() ?: return@tx null
        OAuthFlowsTable.deleteWhere { matches }
        toFlow(row)
    }

    /** Deletes expired flows. Returns how many. */
    fun sweep(): Int = database.tx {
        val now = clock.now().toEpochMilliseconds()
        OAuthFlowsTable.deleteWhere { OAuthFlowsTable.expiresAt lessEq now }
    }

    /** A stored flow, or null if its request can't be read (e.g. written by a newer server version). */
    private fun toFlow(row: ResultRow): OAuthFlow? {
        val request = try {
            SekundJson.decodeFromString(RelayMessage.serializer(), row[OAuthFlowsTable.request])
        } catch (_: IllegalArgumentException) { // SerializationException is one of these
            return null
        }
        if (request !is RelayMessage.OAuthStart) return null
        return OAuthFlow(
            flowId = row[OAuthFlowsTable.flowId],
            deviceId = row[OAuthFlowsTable.deviceId],
            provider = row[OAuthFlowsTable.provider],
            request = request,
            state = row[OAuthFlowsTable.state],
            codeVerifier = row[OAuthFlowsTable.codeVerifier],
            expiresAt = Instant.fromEpochMilliseconds(row[OAuthFlowsTable.expiresAt]),
        )
    }
}
