package uk.dnpk.sekund.runtime.auth

import io.ktor.http.Url
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import uk.dnpk.sekund.protocol.auth.AuthDefinitionParser
import uk.dnpk.sekund.protocol.auth.AuthMethodDefinition
import uk.dnpk.sekund.sdk.auth.AuthState
import uk.dnpk.sekund.sdk.settings.AccountRef
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Granted scopes, "more access needed" and asking for the union of scopes when reconnecting. */
class ScopesTest {

    /** Signs in to the example provider through the browser flow, returning the authorize URL and the account. */
    private suspend fun signIn(rig: AuthTestRig, signIns: AuthCodeSignIns, reconnect: String? = null): Pair<Url, ConnectedAccount> {
        val request = signIns.start("example", 0, emptyMap(), null, null, redirectUri = "sekund://oauth", reconnect = reconnect)
        val url = Url(request.authorizeUrl)
        val account = signIns.complete(request.flowId, "code", url.parameters["state"]!!)
        return url to account
    }

    @Test
    fun `a sign-in records the scopes the service granted`() = runTest {
        // The person unticked "write" on the consent screen, so the answer lists only "read".
        val rig = AuthTestRig(backgroundScope) { respondJson("""{"access_token": "tok", "scope": "read"}""") }
        rig.addProvider(EXAMPLE_OAUTH)

        val (_, account) = signIn(rig, AuthCodeSignIns(rig.registry))

        assertEquals(listOf("read"), account.grantedScopes)
        assertEquals(listOf("read"), rig.accountsFile.read().single().grantedScopes)
    }

    @Test
    fun `an answer without a scope means everything asked for was granted`() = runTest {
        val rig = AuthTestRig(backgroundScope) { respondJson("""{"access_token": "tok"}""") }
        rig.addProvider(EXAMPLE_OAUTH)

        val (_, account) = signIn(rig, AuthCodeSignIns(rig.registry))

        assertEquals(listOf("read", "write"), account.grantedScopes)
    }

    @Test
    fun `an instance needing an ungranted scope makes the account need more access until it stops`() = runTest {
        val rig = AuthTestRig(backgroundScope) { respondJson("""{"access_token": "tok", "scope": "read"}""") }
        rig.addProvider(EXAMPLE_OAUTH)
        val (_, account) = signIn(rig, AuthCodeSignIns(rig.registry))
        val ref = AccountRef("example", account.id)

        // A widget whose manifest asks for "read" alone is happy.
        val reader = PluginAuthAccess(rig.registry, "reader", setOf("example"), owner = "w1", requiredScopes = mapOf("example" to setOf("read")))
        assertEquals(AuthState.Valid, reader.state(ref).first())

        // One that also needs "write" isn't: the account (for every plugin) asks to be reconnected.
        val writer = PluginAuthAccess(rig.registry, "writer", setOf("example"), owner = "w2", requiredScopes = mapOf("example" to setOf("write")))
        assertEquals(AuthState.NeedsReauth(AuthRegistry.MORE_ACCESS_NEEDED), writer.state(ref).first())
        assertEquals(AuthState.NeedsReauth(AuthRegistry.MORE_ACCESS_NEEDED), rig.registry.state(account.id).first())
        assertNotNull(rig.alerts.alerts.value[AuthRegistry.alertOwner(account.id)])
        assertEquals(setOf("write"), rig.registry.missingScopes(account.id))

        // The widget is removed: nothing needs "write" any more.
        rig.registry.releaseScopes("w2")
        assertEquals(AuthState.Valid, rig.registry.state(account.id).first())
        assertNull(rig.alerts.alerts.value[AuthRegistry.alertOwner(account.id)])
    }

    @Test
    fun `reconnecting asks for granted plus needed scopes and clears more access needed`() = runTest {
        var answer = """{"access_token": "tok", "scope": "read"}"""
        val rig = AuthTestRig(backgroundScope) { respondJson(answer) }
        // The method itself asks only for "read"; a plugin needs "photos" as well.
        rig.addProvider(EXAMPLE_OAUTH.replace("\"scopes\": [\"read\", \"write\"]", "\"scopes\": [\"read\"]"))
        val signIns = AuthCodeSignIns(rig.registry)
        val (firstUrl, account) = signIn(rig, signIns)
        assertEquals("read", firstUrl.parameters["scope"])

        val access = PluginAuthAccess(rig.registry, "photos", setOf("example"), owner = "w1", requiredScopes = mapOf("example" to setOf("photos")))
        assertEquals(AuthState.NeedsReauth(AuthRegistry.MORE_ACCESS_NEEDED), access.state(AccountRef("example", account.id)).first())

        answer = """{"access_token": "tok2", "scope": "read photos"}"""
        val (secondUrl, reconnected) = signIn(rig, signIns, reconnect = account.id)

        assertEquals("read photos", secondUrl.parameters["scope"])
        assertEquals(account.id, reconnected.id)
        assertEquals(listOf("read", "photos"), reconnected.grantedScopes)
        assertEquals(AuthState.Valid, rig.registry.state(account.id).first())
        assertNull(rig.alerts.alerts.value[AuthRegistry.alertOwner(account.id)])
    }

    @Test
    fun `an account with unknown scopes never needs more access`() = runTest {
        val rig = AuthTestRig(backgroundScope) { respondJson("{}") }
        rig.addProvider(EXAMPLE_OAUTH)
        // Imported from the old app: nobody knows what it was granted.
        val account = rig.registry.importAccount("acc_old", "example", 0, "Old", emptyMap(), Credential(accessToken = "a"))

        rig.registry.wantScopes(ScopeUser("w1", account.id), setOf("anything"))

        assertEquals(AuthState.Valid, rig.registry.state(account.id).first())
    }

    @Test
    fun `Google's long names for email and profile count as granted`() {
        val granted = Scopes.granted(
            "openid https://www.googleapis.com/auth/userinfo.email https://www.googleapis.com/auth/calendar.readonly",
            requested = listOf("openid", "email"),
            separator = " ",
        )
        assertEquals(emptySet(), Scopes.missing(listOf("openid", "email", "https://www.googleapis.com/auth/calendar.readonly"), granted))
        assertEquals(setOf("profile"), Scopes.missing(listOf("profile"), granted))
    }

    @Test
    fun `the Google definition keeps granted scopes when asking for more`() = runTest {
        val google = AuthDefinitionParser.parse(BuiltInAuthProviders.read("google.auth.json")).definition!!
        val method = assertIs<AuthMethodDefinition.OAuthAuthorizationCode>(google.methods.first())
        assertEquals("true", method.extraAuthorizeParams["include_granted_scopes"])
    }
}
