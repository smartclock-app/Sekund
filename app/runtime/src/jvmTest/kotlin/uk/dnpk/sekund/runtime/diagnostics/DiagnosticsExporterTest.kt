package uk.dnpk.sekund.runtime.diagnostics

import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.runBlocking
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray
import kotlinx.io.writeString
import uk.dnpk.sekund.runtime.AppGraph
import uk.dnpk.sekund.runtime.AppPaths
import uk.dnpk.sekund.runtime.api.deviceApiModule
import uk.dnpk.sekund.runtime.api.pair
import uk.dnpk.sekund.runtime.api.signedIn
import uk.dnpk.sekund.runtime.api.startedTestGraph
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The diagnostics zip holds what helps with a problem, and never a secret. */
class DiagnosticsExporterTest {
    private val accountKey = "OPENWEATHER-KEY-1234567890"
    private val clientSecret = "MY-OWN-CLIENT-SECRET"

    private val graph: AppGraph = startedTestGraph { paths -> putDefinitions(paths) }.also { graph ->
        runBlocking {
            graph.auth.connectWithKey(providerId = "openweather", methodIndex = 0, fields = emptyMap(), key = accountKey)
        }
    }

    @Test
    fun theZipHasTheConfigDefinitionsLogsAndDeviceInfo() = runBlocking {
        appendText(Path(graph.paths.logDir, "sekund.log"), "2026-11-20T10:00:00Z INFO [Test] fetched https://api.example.com/data?appid=$accountKey\n")

        val files = unzip(graph.diagnostics.zip())

        assertEquals(
            setOf(
                "config.json",
                "widgets/quote.widget.json",
                "auth-providers/broken.auth.json",
                "auth-providers/mine.auth.json",
                "logs/sekund.log",
                "device.json",
            ),
            files.keys,
        )
        assertTrue("\"note\"" in files.getValue("config.json"), "the config's instances are there")
        assertTrue("\"appVersion\": \"0.0.1\"" in files.getValue("device.json"))
        assertTrue("https://api.example.com/data?[removed]" in files.getValue("logs/sekund.log"), "query strings are scrubbed from the logs")
    }

    @Test
    fun noSecretFilesAndNoCredentialsGetIn() = runBlocking {
        // The secrets and accounts files really exist (an account is connected), but stay out.
        assertTrue(SystemFileSystem.exists(graph.paths.accountsFile))
        assertTrue(SystemFileSystem.exists(Path(graph.paths.secretsDir, "secrets.bin")))

        val files = unzip(graph.diagnostics.zip())

        for (name in files.keys) {
            assertFalse(name.startsWith("secrets") || "accounts" in name || "api-clients" in name || "storage" in name, "$name shouldn't be in the zip")
        }
        assertTrue("broken.auth.json" in files.getValue("logs/sekund.log"), "the broken definition's problem was logged")
        val everything = files.values.joinToString("\n")
        assertFalse(accountKey in everything, "the account's API key isn't in the zip")
        assertFalse(clientSecret in everything, "a definition's client secret isn't in the zip: " + files.filterValues { clientSecret in it })
        assertTrue("my-client-id" in files.getValue("auth-providers/mine.auth.json"), "the rest of the definition is kept")
    }

    @Test
    fun exportWritesIntoTheExportsFolderAndKeepsTheNewestFew() = runBlocking {
        repeat(3) { graph.diagnostics.export(keep = 2) }
        val last = graph.diagnostics.export(keep = 2)

        assertEquals(Path(graph.paths.dataDir, "exports"), last.parent)
        assertTrue(SystemFileSystem.exists(last))
        assertEquals(2, SystemFileSystem.list(graph.diagnostics.exportDir).size)
        assertTrue("device.json" in unzip(SystemFileSystem.source(last).buffered().use { it.readByteArray() }))
    }

    @Test
    fun theDeviceApiServesTheZip() = testApplication {
        application { deviceApiModule(graph.api) }
        val pairing = pair(client, graph)

        val answer = client.get("/v1/diagnostics.zip") { signedIn(pairing) }

        assertEquals(HttpStatusCode.OK, answer.status)
        assertEquals(ContentType.Application.Zip, answer.contentType()?.withoutParameters())
        assertTrue("device.json" in unzip(answer.bodyAsBytes()))
    }

    /**
     * A widget definition and two user-added auth providers with a fixed client (and so a client secret):
     * one that works, and one the app refuses. (Its JSON error, with an excerpt of the file, is logged.)
     */
    private fun putDefinitions(paths: AppPaths) {
        writeText(Path(paths.widgetsDir, "quote.widget.json"), """{ "id": "quote", "name": "Quote" }""")
        writeText(
            Path(paths.authProvidersDir, "mine.auth.json"),
            """
            // A provider with its own OAuth client.
            { "id": "mine", "name": "Mine", "methods": [ {
                "type": "oauth2.deviceCode",
                "deviceCodeUrl": "https://example.com/device", "tokenUrl": "https://example.com/token",
                "client": { "mode": "fixed", "id": "my-client-id", "secret": "$clientSecret" } } ],
              "baseUrls": ["https://example.com/"] }
            """.trimIndent(),
        )
        writeText(
            Path(paths.authProvidersDir, "broken.auth.json"),
            """{ "id": "broken", "name": "Broken", "methods": [ { "type": "noSuchMethod", "client": { "secret": "$clientSecret" } } ] }""",
        )
    }

    private fun writeText(file: Path, text: String) {
        SystemFileSystem.createDirectories(file.parent!!)
        SystemFileSystem.sink(file).buffered().use { sink -> sink.writeString(text) }
    }

    private fun appendText(file: Path, text: String) {
        SystemFileSystem.createDirectories(file.parent!!)
        SystemFileSystem.sink(file, append = true).buffered().use { sink -> sink.writeString(text) }
    }

    /** File name inside the zip -> its text. */
    private fun unzip(bytes: ByteArray): Map<String, String> {
        val files = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                files[entry.name] = zip.readBytes().decodeToString()
            }
        }
        return files
    }
}
