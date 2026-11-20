package uk.dnpk.sekund.runtime.instances

import androidx.compose.runtime.Composable
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondOk
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import uk.dnpk.sekund.protocol.auth.AuthDefinitionParser
import uk.dnpk.sekund.protocol.plugin.AuthRequirement
import uk.dnpk.sekund.protocol.plugin.PluginManifest
import uk.dnpk.sekund.protocol.plugin.Requirements
import uk.dnpk.sekund.protocol.config.InstanceConfig
import co.touchlab.kermit.Severity
import uk.dnpk.sekund.runtime.diagnostics.ErrorReports
import uk.dnpk.sekund.runtime.newTestPaths
import uk.dnpk.sekund.runtime.plugins.PluginRegistry
import uk.dnpk.sekund.runtime.services.AlertCenter
import uk.dnpk.sekund.runtime.services.OverlayCenter
import uk.dnpk.sekund.runtime.services.SharedEventBus
import uk.dnpk.sekund.sdk.context.Alert
import uk.dnpk.sekund.sdk.context.InstanceContext
import uk.dnpk.sekund.sdk.context.LinkedInstance
import uk.dnpk.sekund.sdk.context.TimePreferences
import uk.dnpk.sekund.sdk.context.TimeService
import uk.dnpk.sekund.sdk.plugin.Contribution
import uk.dnpk.sekund.sdk.plugin.ExtensionPoints
import uk.dnpk.sekund.sdk.plugin.PluginRegistrar
import uk.dnpk.sekund.sdk.plugin.SekundPlugin
import uk.dnpk.sekund.sdk.settings.SettingsSchema
import uk.dnpk.sekund.sdk.settings.SettingsValues
import uk.dnpk.sekund.sdk.widget.Widget
import uk.dnpk.sekund.sdk.widget.WidgetLocation
import uk.dnpk.sekund.runtime.auth.AccountsFile
import uk.dnpk.sekund.runtime.auth.AuthRegistry
import uk.dnpk.sekund.runtime.auth.InMemorySecretStore
import uk.dnpk.sekund.runtime.auth.Credential
import uk.dnpk.sekund.sdk.settings.AccountRef
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

// A test plugin with one widget type ("note") whose instances remember their context.

private object NoteSchema : SettingsSchema<String>() {
    val text = text("text", label = "Text", default = "empty")

    override fun build(values: SettingsValues) = values[text]
}

private class NoteWidget(val context: InstanceContext<String>) : Widget {
    @Composable
    override fun Content(location: WidgetLocation) {
    }
}

private object NotePlugin : SekundPlugin {
    override val manifest = PluginManifest(id = "notes", name = "Notes", version = "1")

    override fun register(registrar: PluginRegistrar) {
        registrar.contribute(
            Contribution(
                point = ExtensionPoints.Widgets,
                type = "note",
                name = "Note",
                settings = NoteSchema,
                widgetLocations = setOf(WidgetLocation.Sidebar),
                create = { context ->
                    if (context.settings == "explode") error("boom")
                    NoteWidget(context)
                },
            ),
        )
    }
}

private object FakeTime : TimeService {
    private val start = LocalDateTime(2026, 1, 1, 12, 0)
    override val everySecond: StateFlow<LocalDateTime> = MutableStateFlow(start)
    override val everyMinute: StateFlow<LocalDateTime> = MutableStateFlow(start)
    override val timeZone: StateFlow<TimeZone> = MutableStateFlow(TimeZone.UTC)
    override val preferences: StateFlow<TimePreferences> = MutableStateFlow(TimePreferences())
}

private fun note(id: String, text: String) =
    InstanceConfig(id = id, type = "note", settings = JsonObject(mapOf("text" to JsonPrimitive(text))))

/** Remembers every error reported, with its tags. */
private class RecordingReports : ErrorReports {
    val errors = mutableListOf<Pair<String, Map<String, String>>>()
    override val isSending: Boolean = true
    override fun error(throwable: Throwable?, message: String, tags: Map<String, String>) {
        errors.add(Pair(message, tags))
    }
    override fun breadcrumb(severity: Severity, tag: String, message: String) {}
}

class InstanceManagerTest {
    private val alerts = AlertCenter()
    private val reports = RecordingReports()

    private val registry = PluginRegistry(listOf(NotePlugin))
    private lateinit var auth: AuthRegistry

    private fun TestScope.manager() = InstanceManager(
        registry = registry,
        services = SharedServices(
            paths = newTestPaths(),
            http = HttpClient(MockEngine { respondOk() }),
            time = FakeTime,
            events = SharedEventBus(),
            alerts = alerts,
            overlays = OverlayCenter(),
            auth = AuthRegistry(HttpClient(MockEngine { respondOk() }), InMemorySecretStore(), AccountsFile(newTestPaths().accountsFile), alerts, backgroundScope)
                .also { created -> auth = created },
            wakeUps = MutableSharedFlow(),
            displayIsOn = MutableStateFlow(true),
            errorReports = reports,
        ),
        appScope = backgroundScope,
    )

    private fun RunningInstance?.widget(): NoteWidget = assertIs<NoteWidget>(this!!.valueFor(ExtensionPoints.Widgets))

    @Test
    fun `instances are created with their decoded settings`() = runTest {
        val manager = manager()

        manager.apply(listOf(note("a", "hello")))

        assertEquals("hello", manager.instances.value["a"].widget().context.settings)
    }

    @Test
    fun `unchanged instances are kept, changed ones are recreated`() = runTest {
        val manager = manager()
        manager.apply(listOf(note("a", "one"), note("b", "two")))
        val a = manager.instances.value["a"].widget()
        val b = manager.instances.value["b"].widget()

        manager.apply(listOf(note("a", "one"), note("b", "changed")))

        assertSame(a, manager.instances.value["a"].widget())
        assertNotSame(b, manager.instances.value["b"].widget())
        assertFalse(b.context.scope.isActive) // the old one was stopped
    }

    @Test
    fun `removed instances are stopped and their alert cleared`() = runTest {
        val manager = manager()
        manager.apply(listOf(note("a", "one")))
        val a = manager.instances.value["a"].widget()
        a.context.alerts.show(Alert(title = "Hi"))

        manager.apply(emptyList())

        assertFalse(a.context.scope.isActive)
        assertTrue(alerts.alerts.value.isEmpty())
    }

    @Test
    fun `unknown types and crashing plugins become failed instances, not crashes`() = runTest {
        val manager = manager()

        manager.apply(
            listOf(
                InstanceConfig(id = "x", type = "not-installed"),
                note("y", "explode"),
                note("z", "fine"),
            ),
        )

        assertIs<RunningInstance.Failed>(manager.instances.value["x"])
        assertEquals("boom", assertIs<RunningInstance.Failed>(manager.instances.value["y"]).reason)
        assertEquals("fine", manager.instances.value["z"].widget().context.settings)
    }

    @Test
    fun `a crashing plugin is reported with its plugin and type, never its settings`() = runTest {
        val manager = manager()

        manager.apply(listOf(note("y", "explode")))

        val (message, tags) = reports.errors.single()
        assertEquals("Couldn't create 'y'", message)
        assertEquals(mapOf("plugin" to "notes", "instance.type" to "note"), tags)
        assertFalse("explode" in tags.values)
    }

    @Test
    fun `an invalid refresh interval is reported as a settings issue`() = runTest {
        val manager = manager()

        manager.apply(listOf(note("a", "x").copy(refreshInterval = "often")))

        val ready = assertIs<RunningInstance.Ready>(manager.instances.value["a"])
        assertEquals(listOf("refreshInterval"), ready.issues.map { issue -> issue.path })
    }

    @Test
    fun `an instance can follow another one as it is recreated and removed`() = runTest {
        val manager = manager()
        manager.apply(listOf(note("a", "watcher"), note("b", "one")))
        val watcher = manager.instances.value["a"].widget()
        val linked = watcher.context.instances.watch(ExtensionPoints.Widgets, "b")
        testScheduler.runCurrent()
        assertEquals("one", linkedNote(linked.value).context.settings)

        manager.apply(listOf(note("a", "watcher"), note("b", "two")))
        testScheduler.runCurrent()
        assertEquals("two", linkedNote(linked.value).context.settings)

        manager.apply(listOf(note("a", "watcher")))
        testScheduler.runCurrent()
        assertEquals(LinkedInstance.Unavailable("No instance called 'b'"), linked.value)
    }

    @Test
    fun `following an instance of another extension point reports it as unavailable`() = runTest {
        val manager = manager()
        manager.apply(listOf(note("a", "watcher"), note("b", "one")))
        val watcher = manager.instances.value["a"].widget()

        val linked = watcher.context.instances.watch(ExtensionPoints.CalendarSources, "b")

        assertIs<LinkedInstance.Unavailable>(linked.value)
    }

    private fun linkedNote(linked: LinkedInstance<Widget>): NoteWidget =
        assertIs<NoteWidget>(assertIs<LinkedInstance.Running<Widget>>(linked).value)

    @Test
    fun `a newly installed plugin brings its failed instances to life, and only those are recreated`() = runTest {
        val manager = manager()
        manager.apply(listOf(note("a", "one"), InstanceConfig(id = "later", type = "later-note")))
        val a = manager.instances.value["a"].widget()
        assertIs<RunningInstance.Failed>(manager.instances.value["later"])

        // What DeclarativeWidgets does when a definition is installed.
        registry.setExtraPlugins(listOf(renamedNotePlugin("later", "later-note")))
        manager.apply(manager.instances.value.values.map { instance -> instance.config })

        assertIs<RunningInstance.Ready>(manager.instances.value["later"])
        assertSame(a, manager.instances.value["a"].widget())
    }

    @Test
    fun `a plugin whose sign-in provider is missing is unavailable until the provider is installed`() = runTest {
        val needsGoogle = Requirements(auth = listOf(AuthRequirement(provider = "google", scopes = listOf("calendar"))))
        registry.setExtraPlugins(listOf(renamedNotePlugin("google-notes", "google-note", needsGoogle)))
        val manager = manager()
        val config = InstanceConfig(id = "g", type = "google-note")

        manager.apply(listOf(config))

        val failed = assertIs<RunningInstance.Failed>(manager.instances.value["g"])
        assertEquals("Needs the 'google' sign-in provider, which isn't installed", failed.reason)

        auth.setProviders(mapOf("google" to AuthDefinitionParser.parse(GOOGLE_LIKE).definition!!))
        manager.apply(listOf(config))

        assertIs<RunningInstance.Ready>(manager.instances.value["g"])
    }

    @Test
    fun `an instance's scopes are asked for while it runs and released when it stops`() = runTest {
        val needsGoogle = Requirements(auth = listOf(AuthRequirement(provider = "google", scopes = listOf("calendar"))))
        registry.setExtraPlugins(listOf(renamedNotePlugin("google-notes", "google-note", needsGoogle)))
        val manager = manager()
        auth.setProviders(mapOf("google" to AuthDefinitionParser.parse(GOOGLE_LIKE).definition!!))
        manager.apply(listOf(InstanceConfig(id = "g", type = "google-note")))
        val widget = manager.instances.value["g"].widget()

        widget.context.auth.state(AccountRef("google", "acc_1"))
        assertEquals(listOf("openid", "calendar"), auth.scopesToRequestFor("acc_1"))

        manager.apply(emptyList())
        assertEquals(listOf("openid"), auth.scopesToRequestFor("acc_1"))
    }
}

/** What a reconnect of [accountId] would ask for, given an account granted only `openid`. */
private suspend fun AuthRegistry.scopesToRequestFor(accountId: String): List<String> {
    if (account(accountId) == null) {
        importAccount(accountId, "google", 0, "Test", emptyMap(), Credential(accessToken = "a"))
    }
    return scopesToRequest(listOf("openid"), accountId)
}

/** A minimal OAuth provider called "google", for the provider-availability tests. */
private const val GOOGLE_LIKE = """
{
  "id": "google",
  "name": "Google",
  "methods": [{ "type": "bearer" }],
  "baseUrls": ["https://www.googleapis.com/"]
}
"""

/** The note plugin again, under another plugin id and type (as if loaded from a declarative file). */
private fun renamedNotePlugin(pluginId: String, type: String, requires: Requirements = Requirements()) = object : SekundPlugin {
    override val manifest = PluginManifest(id = pluginId, name = pluginId, version = "1", requires = requires)

    override fun register(registrar: PluginRegistrar) {
        registrar.contribute(
            Contribution(
                point = ExtensionPoints.Widgets,
                type = type,
                name = type,
                settings = NoteSchema,
                widgetLocations = setOf(WidgetLocation.Sidebar),
                create = { context -> NoteWidget(context) },
            ),
        )
    }
}
