package uk.dnpk.sekund.runtime.diagnostics

import co.touchlab.kermit.Severity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.protocol.config.DiagnosticsConfig
import uk.dnpk.sekund.runtime.logging.SentryLogWriter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Stands in for the Sentry SDK and remembers what it was asked to do. */
private class FakeSentry : SentryClient {
    val calls = mutableListOf<String>()
    var started: SentryStart? = null

    override fun start(settings: SentryStart) {
        started = settings
        calls.add("start")
    }

    override fun stop() {
        calls.add("stop")
    }

    override fun captureError(throwable: Throwable?, message: String, tags: Map<String, String>) {
        calls.add("error $message $tags")
    }

    override fun addBreadcrumb(severity: Severity, tag: String, message: String) {
        calls.add("breadcrumb ${severity.name} $tag $message")
    }
}

class ErrorReportingTest {
    private val sentry = FakeSentry()
    private val config = MutableStateFlow(AppConfig())

    private fun TestScope.reporting(dsn: String) = ErrorReporting(
        release = "1.2.3",
        environment = "android",
        config = config,
        scope = backgroundScope,
        client = sentry,
        readDsn = { dsn },
    )

    @Test
    fun `without a DSN nothing starts and nothing is sent`() = runTest {
        val reporting = reporting(dsn = "")
        reporting.start()
        runCurrent()

        reporting.error(IllegalStateException("x"), "broken")

        assertFalse(reporting.isAvailable.value)
        assertFalse(reporting.isSending)
        assertEquals(emptyList(), sentry.calls)
    }

    @Test
    fun `with a DSN it starts with the release and platform`() = runTest {
        val reporting = reporting(dsn = " https://key@sentry.example.org/2 ")
        reporting.start()
        runCurrent()

        assertTrue(reporting.isAvailable.value)
        assertTrue(reporting.isSending)
        assertEquals(SentryStart(dsn = "https://key@sentry.example.org/2", release = "1.2.3", environment = "android"), sentry.started)
    }

    @Test
    fun `turning the setting off stops reports, and on starts them again`() = runTest {
        val reporting = reporting(dsn = "https://key@sentry.example.org/2")
        reporting.start()
        runCurrent()

        config.value = AppConfig(diagnostics = DiagnosticsConfig(sendErrorReports = false))
        runCurrent()
        reporting.error(null, "not sent")
        assertFalse(reporting.isSending)

        config.value = AppConfig()
        runCurrent()
        assertEquals(listOf("start", "stop", "start"), sentry.calls)
    }

    @Test
    fun `off in config json means Sentry never starts`() = runTest {
        config.value = AppConfig(diagnostics = DiagnosticsConfig(sendErrorReports = false))
        val reporting = reporting(dsn = "https://key@sentry.example.org/2")
        reporting.start()
        runCurrent()

        assertTrue(reporting.isAvailable.value)
        assertEquals(emptyList(), sentry.calls)
    }

    @Test
    fun `the same error is sent once, even when reported and then logged`() = runTest {
        val reporting = reporting(dsn = "https://key@sentry.example.org/2")
        reporting.start()
        runCurrent()
        val error = IllegalStateException("boom")

        reporting.error(error, "crashed", mapOf("plugin" to "weather"))
        SentryLogWriter(reporting).log(Severity.Error, "crashed", "Instances", error)

        assertEquals(listOf("start", "error crashed {plugin=weather}"), sentry.calls)
    }

    @Test
    fun `logged errors become reports and info becomes breadcrumbs`() = runTest {
        val reporting = reporting(dsn = "https://key@sentry.example.org/2")
        reporting.start()
        runCurrent()
        val writer = SentryLogWriter(reporting)

        assertFalse(writer.isLoggable("App", Severity.Debug))
        writer.log(Severity.Info, "Starting", "App", null)
        writer.log(Severity.Warn, "Slow", "Http", IllegalStateException("timeout"))
        writer.log(Severity.Error, "Couldn't read", "Config", null)

        assertEquals(
            listOf(
                "start",
                "breadcrumb Info App Starting",
                "breadcrumb Warn Http Slow (IllegalStateException: timeout)",
                "error [Config] Couldn't read {}",
            ),
            sentry.calls,
        )
    }
}
