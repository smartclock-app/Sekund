package uk.dnpk.sekund.runtime.diagnostics

import co.touchlab.kermit.Severity
import io.sentry.kotlin.multiplatform.Sentry
import io.sentry.kotlin.multiplatform.SentryLevel
import io.sentry.kotlin.multiplatform.protocol.Breadcrumb

/**
 * What [ErrorReporting] needs from Sentry. An interface so tests can use a fake instead of the real SDK.
 */
interface SentryClient {
    fun start(settings: SentryStart)
    fun stop()
    fun captureError(throwable: Throwable?, message: String, tags: Map<String, String>)
    fun addBreadcrumb(severity: Severity, tag: String, message: String)
}

/**
 * How to start Sentry.
 *
 * @property dsn the project to send to, built into the app (files/diagnostics/sentry.json).
 * @property release the app version (`sekund.version`), so reports can be matched to a release.
 * @property environment the platform: `"android"` or `"desktop"`.
 */
data class SentryStart(
    val dsn: String,
    val release: String,
    val environment: String,
)

/**
 * Starts the Sentry SDK with the platform's own options, so `beforeSend` can see everything an event
 * carries (the request, exception messages) and scrub it. Android and desktop share one implementation:
 * src/jvmAndAndroidMain (see build.gradle.kts).
 */
internal expect fun startSentry(settings: SentryStart)

/** The real Sentry SDK. */
object RealSentryClient : SentryClient {
    override fun start(settings: SentryStart) = startSentry(settings)

    override fun stop() = Sentry.close()

    override fun captureError(throwable: Throwable?, message: String, tags: Map<String, String>) {
        if (throwable == null) {
            Sentry.captureMessage(message) { scope ->
                scope.level = SentryLevel.ERROR
                for ((key, value) in tags) scope.setTag(key, value)
            }
        } else {
            Sentry.captureException(throwable) { scope ->
                // The log line says what was going on; the exception only says what went wrong.
                scope.setExtra("message", message)
                for ((key, value) in tags) scope.setTag(key, value)
            }
        }
    }

    override fun addBreadcrumb(severity: Severity, tag: String, message: String) {
        Sentry.addBreadcrumb(Breadcrumb(level = levelOf(severity), category = tag, message = message))
    }

    private fun levelOf(severity: Severity): SentryLevel = when (severity) {
        Severity.Verbose, Severity.Debug -> SentryLevel.DEBUG
        Severity.Info -> SentryLevel.INFO
        Severity.Warn -> SentryLevel.WARNING
        Severity.Error -> SentryLevel.ERROR
        Severity.Assert -> SentryLevel.FATAL
    }
}
