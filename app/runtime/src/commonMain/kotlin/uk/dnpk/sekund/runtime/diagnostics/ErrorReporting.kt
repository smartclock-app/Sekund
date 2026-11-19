package uk.dnpk.sekund.runtime.diagnostics

import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.ExperimentalResourceApi
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.runtime.resources.Res

/**
 * Error reports to the developer's Sentry project (docs/diagnostics.md).
 *
 * Sentry only starts when the build has a DSN (release builds get one from CI) **and** config.json's
 * `diagnostics.sendErrorReports` is on; turning that off stops it straight away.
 *
 * @param readDsn the project to send to; empty for none. Normally the built-in files/diagnostics/sentry.json.
 */
class ErrorReporting(
    private val release: String,
    private val environment: String,
    private val config: StateFlow<AppConfig>,
    private val scope: CoroutineScope,
    private val client: SentryClient = RealSentryClient,
    private val readDsn: suspend () -> String = { builtInDsn() },
) : ErrorReports {
    private val log = Logger.withTag("ErrorReports")

    private val available = MutableStateFlow(false)
    private val sending = MutableStateFlow(false)

    /** Whether this build has a Sentry project, i.e. whether the Settings switch means anything. */
    val isAvailable: StateFlow<Boolean> = available

    override val isSending: Boolean get() = sending.value

    // The last few errors reported, so the same one isn't sent twice (see ErrorReports.error).
    private val recentlyReported = MutableStateFlow<List<Throwable>>(emptyList())

    /** Reads the DSN and then follows the config switch. Call once config.json is loaded. */
    fun start() {
        scope.launch {
            val dsn = readDsn().trim()
            if (dsn.isEmpty()) return@launch
            available.value = true
            config.map { appConfig -> appConfig.diagnostics.sendErrorReports }
                .distinctUntilChanged()
                .collect { on -> if (on) turnOn(dsn) else turnOff() }
        }
    }

    private fun turnOn(dsn: String) {
        try {
            client.start(SentryStart(dsn = dsn, release = release, environment = environment))
            sending.value = true
            log.i { "Sending error reports" }
        } catch (error: IllegalArgumentException) {
            // A malformed DSN. Not worth stopping the app for.
            log.w(error) { "Couldn't start error reports" }
        }
    }

    private fun turnOff() {
        if (!sending.value) return
        sending.value = false
        client.stop()
        log.i { "Not sending error reports" }
    }

    override fun error(throwable: Throwable?, message: String, tags: Map<String, String>) {
        if (!isSending) return
        if (throwable != null && !firstTimeFor(throwable)) return
        client.captureError(throwable, message, tags)
    }

    override fun breadcrumb(severity: Severity, tag: String, message: String) {
        if (!isSending) return
        client.addBreadcrumb(severity, tag, message)
    }

    /** True the first time [throwable] (this very object) is reported, false after that. */
    private fun firstTimeFor(throwable: Throwable): Boolean {
        var isNew = false
        recentlyReported.update { reported ->
            // Compared by identity: two different errors with equal messages are both worth reporting.
            isNew = reported.none { seen -> seen === throwable }
            if (isNew) (reported + throwable).takeLast(KEEP) else reported
        }
        return isNew
    }

    private companion object {
        const val KEEP = 20
        val json = Json { ignoreUnknownKeys = true }

        @OptIn(ExperimentalResourceApi::class)
        suspend fun builtInDsn(): String {
            val text = Res.readBytes("files/diagnostics/sentry.json").decodeToString()
            return json.decodeFromString<SentryFile>(text).dsn
        }
    }
}

/** files/diagnostics/sentry.json: empty in the repository, filled in by CI for release builds. */
@Serializable
private data class SentryFile(val dsn: String = "")
