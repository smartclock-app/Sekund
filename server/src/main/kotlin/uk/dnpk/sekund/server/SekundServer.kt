package uk.dnpk.sekund.server

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uk.dnpk.sekund.protocol.relay.RelayMessage
import uk.dnpk.sekund.server.config.ServerConfig
import uk.dnpk.sekund.server.db.ServerDatabase
import uk.dnpk.sekund.server.devices.DeviceStore
import uk.dnpk.sekund.server.oauth.OAuthFlowStore
import uk.dnpk.sekund.server.oauth.OAuthHost
import uk.dnpk.sekund.server.relay.DeviceConnection
import uk.dnpk.sekund.server.relay.DeviceSocket
import uk.dnpk.sekund.server.relay.Outbox
import uk.dnpk.sekund.server.relay.RelayHub
import uk.dnpk.sekund.server.users.UserStore
import uk.dnpk.sekund.server.webhooks.WebhookRelay
import uk.dnpk.sekund.server.webhooks.WebhookStore
import org.slf4j.LoggerFactory
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

/**
 * Builds and holds everything the server is made of, with plain constructor calls (like the app's
 * AppGraph). To find out where something comes from, look here.
 */
class SekundServer(
    val config: ServerConfig,
    val clock: Clock = Clock.System,
    /** For talking to OAuth providers (tests pass one with a mock engine). */
    http: HttpClient = HttpClient(CIO),
) {
    private val log = LoggerFactory.getLogger("SekundServer")

    val database: ServerDatabase = ServerDatabase(config.database)

    val users: UserStore = UserStore(database, config.allowSignups, clock = clock)

    val devices: DeviceStore = DeviceStore(database, clock)

    /** Lives as long as the server; background work (deliveries) runs here. */
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The devices connected right now: claiming, the RPC tunnel and their events. */
    val relay: RelayHub = RelayHub(
        devices = devices,
        welcome = { owner -> welcomeFor(owner) },
        ownerName = { ownerId -> users.usernameOf(ownerId) },
        connected = { connection -> outbox.resend(connection) },
        clock = clock,
    )

    /** Webhook events (and later sign-ins) waiting for a device to acknowledge them. */
    val outbox: Outbox = Outbox(database, connectionOf = { deviceId -> relay.onlineConnection(deviceId) }, scope = scope, clock = clock)

    /** Public webhook URLs, and passing what's posted to them on to devices. */
    val webhooks: WebhookRelay = WebhookRelay(WebhookStore(database, clock), outbox, config.publicUrl)

    /** Signing in to services with the server's own OAuth clients, for devices. */
    val oauth: OAuthHost = OAuthHost(config.oauth, config.publicUrl, outbox, OAuthFlowStore(database, clock), http, clock)

    /** Runs each device's relay WebSocket. */
    val deviceSocket: DeviceSocket = DeviceSocket(
        hub = relay,
        devices = devices,
        serverUrl = config.publicUrl ?: "",
        handleMessage = { connection, message -> handleDeviceMessage(connection, message) },
    )

    init {
        sweepExpired()
    }

    /**
     * Every [SWEEP_EVERY] (and once at startup), deletes rows that have expired: messages nobody
     * collected and sign-ins nobody finished.
     */
    private fun sweepExpired() {
        scope.launch {
            while (true) {
                try {
                    val messages = outbox.sweep()
                    if (messages > 0) log.info("Dropped $messages message(s) that waited too long for their device")
                    val signIns = oauth.sweep()
                    if (signIns > 0) log.info("Forgot $signIns sign-in(s) that were never finished")
                } catch (error: Exception) {
                    log.warn("Couldn't sweep expired rows: ${error.message}")
                }
                delay(SWEEP_EVERY)
            }
        }
    }

    /** Stops background work. What's waiting stays in the database for the next start. */
    fun close() {
        scope.cancel()
    }

    /** What a device is told it can use once it's connected. */
    private fun welcomeFor(owner: String) = RelayMessage.Welcome(
        owner = owner,
        oauthProviders = oauth.providers,
        webhooks = config.publicUrl != null,
    )

    /** The device's own requests (everything that isn't a reply to the server). */
    private suspend fun handleDeviceMessage(connection: DeviceConnection, message: RelayMessage) {
        when (message) {
            is RelayMessage.WebhookRegister -> connection.send(webhooks.register(connection.deviceId, message))
            is RelayMessage.OAuthStart -> connection.send(oauth.start(connection.deviceId, message))
            // Talks to the provider, so it runs alongside: the connection keeps handling other messages meanwhile.
            is RelayMessage.TokenRefresh -> scope.launch { connection.send(oauth.refresh(message)) }
            else -> {} // a message the server doesn't handle; ignore it
        }
    }

    companion object {
        /** How often expired rows are deleted. */
        val SWEEP_EVERY = 10.minutes
    }
}
