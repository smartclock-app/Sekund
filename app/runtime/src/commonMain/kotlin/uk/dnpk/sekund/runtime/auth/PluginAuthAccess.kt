package uk.dnpk.sekund.runtime.auth

import io.ktor.client.HttpClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import uk.dnpk.sekund.sdk.auth.AuthAccess
import uk.dnpk.sekund.sdk.auth.AuthState
import uk.dnpk.sekund.sdk.auth.ProviderNotDeclaredException
import uk.dnpk.sekund.sdk.settings.AccountRef

/**
 * The [AuthAccess] given to one plugin instance (`context.auth`).
 *
 * Enforces the manifest: a plugin can only use accounts of providers it declared in `requires.auth`.
 * Clients are cached per account, so asking twice returns the same client.
 *
 * Using an account also tells the registry which scopes the manifest asks for ([requiredScopes]), so
 * the account shows "more access needed" if it wasn't granted them (see [AuthRegistry.wantScopes]).
 *
 * @param owner who uses the accounts, for [AuthRegistry.releaseScopes] when it stops (the instance id).
 * @param requiredScopes the manifest's `requires.auth` scopes, by provider id.
 */
class PluginAuthAccess(
    private val registry: AuthRegistry,
    private val pluginId: String,
    private val declaredProviders: Set<String>,
    private val owner: String = pluginId,
    private val requiredScopes: Map<String, Set<String>> = emptyMap(),
) : AuthAccess {
    private val clients = mutableMapOf<String, HttpClient>()

    override fun state(account: AccountRef): Flow<AuthState> {
        if (!declaredProviders.contains(account.provider)) return flowOf(AuthState.NotFound)
        val saved = registry.account(account.accountId)
        if (saved != null && saved.provider != account.provider) return flowOf(AuthState.NotFound)
        registerScopes(account)
        return registry.state(account.accountId)
    }

    /** Tells the registry which scopes this plugin needs from the account. */
    private fun registerScopes(account: AccountRef) {
        val scopes = requiredScopes[account.provider].orEmpty()
        if (scopes.isNotEmpty()) registry.wantScopes(ScopeUser(owner, account.accountId), scopes)
    }

    override fun client(account: AccountRef): HttpClient {
        if (!declaredProviders.contains(account.provider)) throw ProviderNotDeclaredException(account.provider, pluginId)
        val saved = registry.account(account.accountId)
        if (saved != null && saved.provider != account.provider) {
            throw IllegalArgumentException("Account '${account.accountId}' is a ${saved.provider} account, not ${account.provider}")
        }
        val existing = clients[account.accountId]
        if (existing != null) return existing
        registerScopes(account)
        val created = SignedInClient.create(registry, account.accountId)
        clients[account.accountId] = created
        return created
    }

    override fun fields(account: AccountRef): Map<String, String> {
        if (!declaredProviders.contains(account.provider)) return emptyMap()
        val saved = registry.account(account.accountId) ?: return emptyMap()
        if (saved.provider != account.provider) return emptyMap()
        return saved.fields
    }

    override suspend fun connectionToken(account: AccountRef, url: String): String {
        if (!declaredProviders.contains(account.provider)) throw ProviderNotDeclaredException(account.provider, pluginId)
        val saved = registry.account(account.accountId)
        if (saved != null && saved.provider != account.provider) {
            throw IllegalArgumentException("Account '${account.accountId}' is a ${saved.provider} account, not ${account.provider}")
        }
        return registry.connectionToken(account.accountId, url)
    }
}
