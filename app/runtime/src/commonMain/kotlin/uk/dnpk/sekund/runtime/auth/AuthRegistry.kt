package uk.dnpk.sekund.runtime.auth

import co.touchlab.kermit.Logger
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonElement
import uk.dnpk.sekund.protocol.SekundJson
import uk.dnpk.sekund.protocol.auth.AuthMethodDefinition
import uk.dnpk.sekund.protocol.auth.AuthProviderDefinition
import uk.dnpk.sekund.runtime.auth.secrets.SecretStore
import uk.dnpk.sekund.runtime.services.AlertCenter
import uk.dnpk.sekund.sdk.auth.AccountUnavailableException
import uk.dnpk.sekund.sdk.auth.ConnectionTokenNotAllowedException
import uk.dnpk.sekund.sdk.auth.CredentialHostException
import uk.dnpk.sekund.sdk.auth.AuthState
import uk.dnpk.sekund.sdk.auth.CustomAuthHandler
import uk.dnpk.sekund.sdk.auth.CustomAuthRejectedException
import uk.dnpk.sekund.sdk.auth.CustomSession
import uk.dnpk.sekund.sdk.context.Alert
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The one place that knows about accounts, credentials and how to sign in. Plugins reach it only
 * through [PluginAuthAccess], which hands out signed-in HTTP clients and never the tokens themselves.
 *
 * Responsibilities:
 * - the auth provider definitions ([providers]) and connected [accounts] (`accounts.json`),
 * - credentials, kept encrypted in the [SecretStore],
 * - connecting accounts (API key, device code, authorization code) and removing them,
 * - refreshing tokens: at most one refresh per account at a time, new tokens saved straight away,
 * - one central "reconnect your account" alert when a credential stops working.
 *
 * @param scope where background work (device-code polling) runs; the app scope in production.
 * @param customHandlers finds the plugin code for `custom` sign-in methods by name (see [CustomAuthHandler]).
 * @param serverRefresh refreshes a token that came from the Sekund server's OAuth client, through the
 *   server (see [Credential.viaServer]). Throws if there's no server to ask, like a network error.
 */
class AuthRegistry(
    http: HttpClient,
    private val secrets: SecretStore,
    private val accountsFile: AccountsFile,
    private val alerts: AlertCenter,
    internal val scope: CoroutineScope,
    internal val clock: Clock = Clock.System,
    private val customHandlers: (String) -> CustomAuthHandler? = { null },
    private val serverRefresh: suspend (provider: String, refreshToken: String) -> EndpointAnswer = { _, _ ->
        throw IllegalStateException("This account signed in through a Sekund server, and there's none connected")
    },
) {
    private val log = Logger.withTag("Auth")

    /** The shared HTTP client, without credentials. Signed-in clients are built from it. */
    internal val baseHttp: HttpClient = http
    internal val tokenEndpoint = TokenEndpoint(http)

    private val currentProviders = MutableStateFlow<Map<String, AuthProviderDefinition>>(emptyMap())
    private val currentAccounts = MutableStateFlow<List<ConnectedAccount>>(emptyList())
    private val refreshing = MutableStateFlow<Set<String>>(emptySet())

    /**
     * The scopes running plugin instances need from each account, by who asked ([ScopeUser]). Kept in
     * memory only: instances register again every time they start.
     */
    private val wantedScopes = MutableStateFlow<Map<ScopeUser, Set<String>>>(emptyMap())

    /** Guards changes to the account list (and accounts.json) and the map of refresh locks below. */
    private val accountsLock = Mutex()

    /**
     * One lock per account, held while checking and refreshing its token. This is what makes refresh
     * "single-flight": when several requests find the token expired at once, the first refreshes and the
     * others wait, then see the new token and use it.
     */
    private val refreshLocks = mutableMapOf<String, Mutex>()

    /** Every usable provider definition, by id. */
    val providers: StateFlow<Map<String, AuthProviderDefinition>> = currentProviders

    /** Every connected account, in the order they were added. */
    val accounts: StateFlow<List<ConnectedAccount>> = currentAccounts

    /** Replaces the provider definitions (at startup, from [AuthProviderLoader]). */
    fun setProviders(definitions: Map<String, AuthProviderDefinition>) {
        currentProviders.value = definitions
    }

    /** Reads accounts.json and shows a reconnect alert for every account that needs one. */
    suspend fun loadAccounts() {
        val saved = accountsFile.read()
        accountsLock.withLock { currentAccounts.value = saved }
        for (account in saved) {
            val reason = account.needsReauth
            if (reason != null) showReconnectAlert(account, reason) else updateMoreAccessAlert(account.id)
        }
    }

    fun provider(id: String): AuthProviderDefinition? = currentProviders.value[id]

    fun account(id: String): ConnectedAccount? = currentAccounts.value.firstOrNull { account -> account.id == id }

    /** The live state of one account. */
    fun state(accountId: String): Flow<AuthState> =
        combine(currentAccounts, refreshing, currentProviders, wantedScopes) { accounts, refreshingIds, providers, wanted ->
            val account = accounts.firstOrNull { account -> account.id == accountId }
            stateOf(account, refreshingIds, providers, missingScopes(account, wanted))
        }.distinctUntilChanged()

    private fun stateOf(
        account: ConnectedAccount?,
        refreshingIds: Set<String>,
        providers: Map<String, AuthProviderDefinition>,
        missingScopes: Set<String>,
    ): AuthState {
        if (account == null) return AuthState.NotFound
        if (!providers.containsKey(account.provider)) return AuthState.NeedsReauth("The '${account.provider}' sign-in provider isn't installed")
        val reason = account.needsReauth
        if (reason != null) return AuthState.NeedsReauth(reason)
        if (missingScopes.isNotEmpty()) return AuthState.NeedsReauth(MORE_ACCESS_NEEDED)
        if (refreshingIds.contains(account.id)) return AuthState.Refreshing
        return AuthState.Valid
    }

    // ---- Scopes ---------------------------------------------------------------------------------

    /**
     * Says that [user] (a plugin instance) needs [scopes] from [accountId]. If the account was granted
     * fewer, it shows "more access needed" and a reconnect alert until it signs in again (and that sign-in
     * asks for these scopes too, see [scopesToRequest]). Replaces what the same user said before.
     */
    fun wantScopes(user: ScopeUser, scopes: Set<String>) {
        if (wantedScopes.value[user] == scopes) return
        wantedScopes.update { wanted -> if (scopes.isEmpty()) wanted - user else wanted + (user to scopes) }
        updateMoreAccessAlert(user.accountId)
    }

    /** Forgets every scope [owner] asked for (an instance stopped). */
    fun releaseScopes(owner: String) {
        val released = wantedScopes.value.keys.filter { user -> user.owner == owner }
        if (released.isEmpty()) return
        wantedScopes.update { wanted -> wanted - released.toSet() }
        for (accountId in released.map { user -> user.accountId }.toSet()) updateMoreAccessAlert(accountId)
    }

    /** The scopes running instances need from [accountId] that it wasn't granted. Empty if the grant is unknown. */
    fun missingScopes(accountId: String): Set<String> = missingScopes(account(accountId), wantedScopes.value)

    private fun missingScopes(account: ConnectedAccount?, wanted: Map<ScopeUser, Set<String>>): Set<String> {
        val granted = account?.grantedScopes ?: return emptySet()
        val needed = wanted.filterKeys { user -> user.accountId == account.id }.values.flatten()
        return Scopes.missing(needed, granted)
    }

    /**
     * The scopes a sign-in should ask for: the method's own, plus (when reconnecting) everything the
     * account already has and everything running instances need from it, so one sign-in covers them all.
     */
    fun scopesToRequest(methodScopes: List<String>, reconnect: String?): List<String> {
        if (reconnect == null) return methodScopes
        val account = account(reconnect) ?: return methodScopes
        val needed = wantedScopes.value.filterKeys { user -> user.accountId == reconnect }.values.flatten()
        return Scopes.union(methodScopes, account.grantedScopes.orEmpty(), needed)
    }

    /** Shows or clears the "more access needed" alert, unless the account already shows another reconnect reason. */
    private fun updateMoreAccessAlert(accountId: String) {
        val account = account(accountId) ?: return
        if (account.needsReauth != null) return // its own reconnect alert is already showing
        if (missingScopes(accountId).isEmpty()) {
            alerts.clear(alertOwner(accountId))
        } else {
            showReconnectAlert(account, MORE_ACCESS_NEEDED)
        }
    }

    // ---- Connecting and removing ----------------------------------------------------------------

    /**
     * Connects an account with a pasted API key or access token (`apiKey` and `bearer` methods).
     *
     * @param reconnect the id of an existing account to update instead of adding a new one.
     */
    suspend fun connectWithKey(
        providerId: String,
        methodIndex: Int,
        fields: Map<String, String>,
        key: String,
        reconnect: String? = null,
    ): ConnectedAccount {
        val definition = requireProvider(providerId)
        val method = definition.methods.getOrNull(methodIndex) ?: error("$providerId has no method $methodIndex")
        val credential = when (method) {
            is AuthMethodDefinition.ApiKey -> Credential(apiKey = key.trim())
            is AuthMethodDefinition.Bearer -> Credential(accessToken = key.trim())
            // Make the first session straight away, so a wrong secret is reported while connecting.
            is AuthMethodDefinition.Custom -> {
                val session = handlerFor(method).refresh(baseHttp, fields, CustomSession(secret = key.trim()))
                credentialOf(session)
            }
            else -> error("Method $methodIndex of $providerId doesn't take a pasted key")
        }
        return saveSignIn(definition, methodIndex, fields, credential, reconnect)
    }

    /**
     * Stores a finished sign-in: saves the credential, adds (or updates) the account, clears any
     * reconnect alert. Used by every sign-in method.
     *
     * @param grantedScopes what an OAuth sign-in was granted (see [Scopes.granted]); null when unknown.
     */
    internal suspend fun saveSignIn(
        definition: AuthProviderDefinition,
        methodIndex: Int,
        fields: Map<String, String>,
        credential: Credential,
        reconnect: String?,
        grantedScopes: List<String>? = null,
    ): ConnectedAccount {
        val cleanFields = AccountTemplates.cleanFields(fields)
        val label = fetchLabel(definition, methodIndex, cleanFields, credential) ?: defaultLabel(definition, cleanFields)
        val existing = if (reconnect == null) null else account(reconnect)
        val account = ConnectedAccount(
            id = existing?.id ?: newAccountId(),
            provider = definition.id,
            label = label,
            methodIndex = methodIndex,
            fields = cleanFields,
            needsReauth = null,
            grantedScopes = grantedScopes,
        )
        writeCredential(account, credential)
        accountsLock.withLock {
            val updated = currentAccounts.value.filter { other -> other.id != account.id } + account
            saveAccounts(updated)
        }
        alerts.clear(alertOwner(account.id))
        // A sign-in that still didn't grant everything (the person unticked a permission) asks again.
        updateMoreAccessAlert(account.id)
        log.i { "Connected ${definition.id} account ${account.id}" }
        return account
    }

    /**
     * Adds an account brought over from somewhere else (the old Tauri app's config), with a credential
     * that's already been obtained. Unlike a sign-in this works even if the provider's definition isn't
     * installed yet: the account then shows "provider isn't installed" until it is, and nothing is lost.
     *
     * @param id the account id to use; an existing account with this id is replaced.
     */
    suspend fun importAccount(
        id: String,
        provider: String,
        methodIndex: Int,
        label: String,
        fields: Map<String, String>,
        credential: Credential,
    ): ConnectedAccount {
        val account = ConnectedAccount(
            id = id,
            provider = provider,
            label = label,
            methodIndex = methodIndex,
            fields = AccountTemplates.cleanFields(fields),
        )
        writeCredential(account, credential)
        accountsLock.withLock {
            saveAccounts(currentAccounts.value.filter { other -> other.id != id } + account)
        }
        // A replaced account may have been waiting to be reconnected; the new credential is a fresh start.
        alerts.clear(alertOwner(id))
        log.i { "Imported $provider account $id" }
        return account
    }

    /** Removes an account: tells the service to revoke the token (if it can), then forgets it. */
    suspend fun remove(accountId: String) {
        val account = account(accountId) ?: return
        val definition = provider(account.provider)
        val credential = readCredential(account)
        if (definition != null && credential != null) revoke(definition, account, credential)

        secrets.delete(account.secretKey)
        accountsLock.withLock {
            saveAccounts(currentAccounts.value.filter { other -> other.id != accountId })
            refreshLocks.remove(accountId)
        }
        alerts.clear(alertOwner(accountId))
    }

    /** Best effort: if revoking fails the account is still removed here. */
    private suspend fun revoke(definition: AuthProviderDefinition, account: ConnectedAccount, credential: Credential) {
        val method = definition.methods.getOrNull(account.methodIndex) ?: return
        val oauth = OAuthSettings.of(method) ?: return
        val revokeUrl = oauth.revokeUrl ?: return
        val token = credential.refreshToken ?: credential.accessToken ?: return
        val templates = AccountTemplates(definition, account.fields, credential)
        try {
            val answer = tokenEndpoint.post(
                url = templates.fill(revokeUrl),
                params = mapOf("token" to token),
                encoding = oauth.encoding,
                clientAuth = oauth.clientAuth,
                clientId = templates.clientId(),
                clientSecret = templates.clientSecret(),
            )
            if (!answer.isSuccess) log.w { "Revoking ${account.id} answered ${answer.describe()}" }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log.w(error) { "Couldn't revoke ${account.id}; removing it anyway" }
        }
    }

    // ---- Credentials for requests ---------------------------------------------------------------

    /**
     * The credential to put on a request now. Refreshes first if the access token expires within the
     * provider's `skewSeconds`.
     *
     * @throws AccountUnavailableException if the account is missing or must be reconnected.
     */
    internal suspend fun credentialForRequest(accountId: String): SigningDetails {
        val details = signingDetails(accountId)
        val credential = details.credential
        if (isCustom(details) && credential.extra.isEmpty()) {
            // A custom sign-in without a session yet (e.g. imported from the old app): make one first.
            val fresh = refreshIfStill(accountId) { stored -> stored.extra.isEmpty() }
                ?: throw AccountUnavailableException(accountId, "${details.definition.name} asked you to sign in again")
            return details.copy(credential = fresh)
        }
        if (!expiresSoon(details.definition, details.account, credential)) return details

        val fresh = refreshIfStill(accountId) { stored -> expiresSoon(details.definition, details.account, stored) }
        return details.copy(credential = fresh ?: credential)
    }

    /**
     * The account's token for a connection to [url] that carries it inside (see `AuthAccess.connectionToken`).
     * Refreshes first if it's about to expire, like [credentialForRequest].
     */
    internal suspend fun connectionToken(accountId: String, url: String): String {
        val details = credentialForRequest(accountId)
        val definition = details.definition
        if (!definition.connectionToken) {
            throw ConnectionTokenNotAllowedException(definition.id, "its definition doesn't say \"connectionToken\": true")
        }
        if (isCustom(details)) {
            throw ConnectionTokenNotAllowedException(definition.id, "custom sign-ins have no single token")
        }
        // A WebSocket goes to the same server as plain HTTP, so check it against the same baseUrls.
        val httpUrl = asHttpUrl(url)
        val templates = AccountTemplates(definition, details.account.fields, details.credential)
        if (!templates.isAllowedUrl(httpUrl)) throw CredentialHostException(url, definition.id)

        val credential = details.credential
        return credential.accessToken
            ?: credential.apiKey
            ?: throw ConnectionTokenNotAllowedException(definition.id, "the account has no token")
    }

    /** `ws://x` → `http://x` and `wss://x` → `https://x`; anything else unchanged. */
    private fun asHttpUrl(url: String): String {
        if (url.startsWith("ws://")) return "http://" + url.removePrefix("ws://")
        if (url.startsWith("wss://")) return "https://" + url.removePrefix("wss://")
        return url
    }

    /**
     * The service answered `401` to a request made with [rejected]. Returns a credential worth retrying
     * with, or null if there isn't one (the account is then marked as needing reconnection).
     *
     * If another request already refreshed in the meantime, its new token is returned without refreshing again.
     */
    internal suspend fun credentialAfterRejection(accountId: String, rejected: Credential): Credential? {
        return refreshIfStill(accountId) { stored ->
            stored.accessToken == rejected.accessToken && stored.apiKey == rejected.apiKey && stored.extra == rejected.extra
        }
    }

    /**
     * Under the account's refresh lock: re-reads the stored credential and refreshes only if [stillNeeded]
     * says so. Returns the credential to use, or null if the account can't be used any more.
     */
    private suspend fun refreshIfStill(accountId: String, stillNeeded: (Credential) -> Boolean): Credential? {
        val lock = refreshLockFor(accountId)
        lock.withLock {
            val details = signingDetails(accountId)
            val stored = details.credential
            if (!stillNeeded(stored)) return stored // someone else refreshed while we waited

            val method = details.definition.methods[details.account.methodIndex]
            if (method is AuthMethodDefinition.Custom) return refreshCustom(details, method)

            val refreshToken = stored.refreshToken
            val oauth = OAuthSettings.of(details.definition.methods[details.account.methodIndex])
            if (refreshToken == null || oauth == null) {
                markNeedsReauth(accountId, "${details.definition.name} no longer accepts the saved credential")
                return null
            }
            return refresh(details, oauth, refreshToken)
        }
    }

    private suspend fun refresh(details: SigningDetails, oauth: OAuthSettings, refreshToken: String): Credential? {
        val account = details.account
        val templates = AccountTemplates(details.definition, account.fields, details.credential)
        val params = mutableMapOf("grant_type" to "refresh_token", "refresh_token" to refreshToken)
        params.putAll(oauth.refresh.extraParams)

        refreshing.update { ids -> ids + account.id }
        try {
            // Network errors are thrown from here: the account stays usable and the request fails as offline.
            val answer = if (details.credential.viaServer) {
                serverRefresh(details.definition.id, refreshToken)
            } else {
                tokenEndpoint.post(
                    url = templates.fill(oauth.refreshUrl),
                    params = params,
                    encoding = oauth.encoding,
                    clientAuth = oauth.clientAuth,
                    clientId = templates.clientId(),
                    clientSecret = templates.clientSecret(),
                )
            }
            val tokens = answer.tokens()
            val newAccessToken = tokens.accessToken
            if (answer.isSuccess && newAccessToken != null) {
                val updated = details.credential.copy(
                    accessToken = newAccessToken,
                    // Services that rotate refresh tokens send a new one; others send none and the old one stays valid.
                    refreshToken = tokens.refreshToken ?: refreshToken,
                    expiresAtEpochSeconds = expiryFrom(tokens.expiresIn),
                )
                writeCredential(account, updated)
                log.i { "Refreshed ${account.id}" }
                return updated
            }

            // 400/401 (usually `invalid_grant`): the refresh token was revoked or expired. Only the user can fix that.
            if (answer.status == 400 || answer.status == 401 || tokens.error == "invalid_grant") {
                log.w { "Refreshing ${account.id} was refused: ${answer.describe()}" }
                markNeedsReauth(account.id, "${details.definition.name} asked you to sign in again")
                return null
            }
            throw IllegalStateException("Refreshing ${account.id} failed: ${answer.describe()}")
        } finally {
            refreshing.update { ids -> ids - account.id }
        }
    }

    /** Makes a new session for a custom sign-in with the plugin's handler. Null if the secret was refused. */
    private suspend fun refreshCustom(details: SigningDetails, method: AuthMethodDefinition.Custom): Credential? {
        val account = details.account
        val secret = details.credential.refreshToken
        if (secret == null) {
            markNeedsReauth(account.id, "${details.definition.name} needs connecting again")
            return null
        }
        val handler = handlerFor(method)

        refreshing.update { ids -> ids + account.id }
        try {
            val session = handler.refresh(baseHttp, account.fields, sessionOf(details.credential))
            val updated = credentialOf(session)
            writeCredential(account, updated)
            log.i { "Made a new ${details.definition.name} session for ${account.id}" }
            return updated
        } catch (rejected: CustomAuthRejectedException) {
            log.w { "${details.definition.name} refused ${account.id}: ${rejected.message}" }
            markNeedsReauth(account.id, rejected.message ?: "${details.definition.name} asked you to sign in again")
            return null
        } finally {
            refreshing.update { ids -> ids - account.id }
        }
    }

    /** The plugin code for a custom method. Throws (without disconnecting the account) if no plugin provides it. */
    private fun handlerFor(method: AuthMethodDefinition.Custom): CustomAuthHandler =
        customHandlers(method.handler) ?: throw IllegalStateException("No installed plugin provides the '${method.handler}' sign-in")

    /** For [SignedInClient]: the handler that signs this account's requests, or null for standard methods. */
    internal fun customHandlerOf(details: SigningDetails): CustomAuthHandler? {
        val method = details.definition.methods.getOrNull(details.account.methodIndex)
        if (method !is AuthMethodDefinition.Custom) return null
        return handlerFor(method)
    }

    private fun isCustom(details: SigningDetails): Boolean =
        details.definition.methods.getOrNull(details.account.methodIndex) is AuthMethodDefinition.Custom

    // A custom session is stored in the normal Credential: secret = refreshToken, session = extra.
    internal fun sessionOf(credential: Credential): CustomSession {
        val expiresAt = credential.expiresAtEpochSeconds
        return CustomSession(
            secret = credential.refreshToken ?: "",
            values = credential.extra,
            expiresAt = if (expiresAt == null) null else Instant.fromEpochSeconds(expiresAt),
        )
    }

    private fun credentialOf(session: CustomSession): Credential = Credential(
        refreshToken = session.secret,
        extra = session.values,
        expiresAtEpochSeconds = session.expiresAt?.epochSeconds,
    )

    /** Everything needed to sign a request for one account. */
    internal data class SigningDetails(
        val account: ConnectedAccount,
        val definition: AuthProviderDefinition,
        val credential: Credential,
    )

    private suspend fun signingDetails(accountId: String): SigningDetails {
        val account = account(accountId) ?: throw AccountUnavailableException(accountId, "it isn't connected")
        val reason = account.needsReauth
        if (reason != null) throw AccountUnavailableException(accountId, reason)
        val definition = provider(account.provider)
            ?: throw AccountUnavailableException(accountId, "the '${account.provider}' provider isn't installed")
        val credential = readCredential(account)
            ?: throw AccountUnavailableException(accountId, "its saved credential is missing")
        return SigningDetails(account, definition, credential)
    }

    private fun expiresSoon(definition: AuthProviderDefinition, account: ConnectedAccount, credential: Credential): Boolean {
        val expiresAt = credential.expiresAtEpochSeconds ?: return false
        if (credential.refreshToken == null) return false // nothing we could do about it
        val method = definition.methods.getOrNull(account.methodIndex) ?: return false
        val skew = OAuthSettings.of(method)?.refresh?.skewSeconds ?: 60
        return clock.now().epochSeconds >= expiresAt - skew
    }

    internal fun expiryFrom(expiresInSeconds: Long?): Long? {
        if (expiresInSeconds == null) return null
        return clock.now().epochSeconds + expiresInSeconds
    }

    private suspend fun markNeedsReauth(accountId: String, reason: String) {
        val account = accountsLock.withLock {
            val current = currentAccounts.value.firstOrNull { account -> account.id == accountId } ?: return
            val changed = current.copy(needsReauth = reason)
            saveAccounts(currentAccounts.value.map { other -> if (other.id == accountId) changed else other })
            changed
        }
        showReconnectAlert(account, reason)
    }

    private fun showReconnectAlert(account: ConnectedAccount, reason: String) {
        alerts.show(
            alertOwner(account.id),
            Alert(title = "Reconnect ${account.label}", subtitle = "$reason. Open Accounts from the menu to reconnect."),
        )
    }

    // ---- Storage helpers ------------------------------------------------------------------------

    private suspend fun refreshLockFor(accountId: String): Mutex = accountsLock.withLock {
        refreshLocks.getOrPut(accountId) { Mutex() }
    }

    /** Must be called with [accountsLock] held. */
    private fun saveAccounts(accounts: List<ConnectedAccount>) {
        accountsFile.write(accounts)
        currentAccounts.value = accounts
    }

    internal suspend fun readCredential(account: ConnectedAccount): Credential? {
        val text = secrets.read(account.secretKey) ?: return null
        return SekundJson.decodeFromString(Credential.serializer(), text)
    }

    private suspend fun writeCredential(account: ConnectedAccount, credential: Credential) {
        secrets.write(account.secretKey, SekundJson.encodeToString(Credential.serializer(), credential))
    }

    internal fun requireProvider(id: String): AuthProviderDefinition =
        provider(id) ?: throw IllegalArgumentException("No auth provider called '$id'")

    /** Asks the service who signed in (e.g. their email) to label the account. Optional, so failures are ignored. */
    private suspend fun fetchLabel(definition: AuthProviderDefinition, methodIndex: Int, fields: Map<String, String>, credential: Credential): String? {
        val info = definition.accountInfo ?: return null
        val templates = AccountTemplates(definition, fields, credential)
        try {
            val response = baseHttp.get(templates.fill(info.url)) {
                CredentialInjector.apply(this, definition, methodIndex, templates)
            }
            if (response.status.value !in 200..299) return null
            val json = SekundJson.decodeFromString(JsonElement.serializer(), response.bodyAsText())
            return JsonPath.text(json, info.label)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log.w(error) { "Couldn't fetch the account name for ${definition.id}" }
            return null
        }
    }

    private fun defaultLabel(definition: AuthProviderDefinition, fields: Map<String, String>): String {
        // Self-hosted services: "Immich (photos.example.com)" tells two servers apart.
        for (value in fields.values) {
            if (value.startsWith("http://") || value.startsWith("https://")) {
                val host = value.substringAfter("://").substringBefore('/')
                return "${definition.name} ($host)"
            }
        }
        return definition.name
    }

    private fun newAccountId(): String = "acc_" + randomUrlSafe(6)

    companion object {
        /** The alert owner for one account's reconnect reminder. */
        fun alertOwner(accountId: String): String = "auth:$accountId"

        /** The [AuthState.NeedsReauth] reason when a plugin needs scopes the account wasn't granted. */
        const val MORE_ACCESS_NEEDED = "More access needed"
    }
}

/** Who asked for scopes from an account (see [AuthRegistry.wantScopes]): an instance id and the account. */
data class ScopeUser(val owner: String, val accountId: String)
