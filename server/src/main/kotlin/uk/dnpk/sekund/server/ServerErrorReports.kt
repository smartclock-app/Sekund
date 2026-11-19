package uk.dnpk.sekund.server

import io.sentry.Sentry
import io.sentry.SentryEvent
import io.sentry.SentryOptions
import org.slf4j.LoggerFactory
import uk.dnpk.sekund.protocol.diagnostics.ReportScrubbing

/**
 * Optional error reports for the server (docs/diagnostics.md): set the `SENTRY_DSN` environment variable
 * to a Sentry project and unexpected errors (500s, crashes) are sent there. Without it nothing is sent.
 */
object ServerErrorReports {
    private val log = LoggerFactory.getLogger("ErrorReports")

    /** Starts Sentry if [dsn] (normally `SENTRY_DSN`) is set. */
    fun startIfConfigured(dsn: String? = System.getenv("SENTRY_DSN")) {
        if (dsn.isNullOrBlank()) return
        Sentry.init { options -> configure(options, dsn.trim()) }
        log.info("Sending error reports to Sentry")
    }

    /** Reports an unexpected error. Does nothing when Sentry isn't started. */
    fun report(error: Throwable, route: String) {
        Sentry.captureException(error) { scope -> scope.setTag("route", route) }
    }

    internal fun configure(options: SentryOptions, dsn: String) {
        options.dsn = dsn
        // The jar's Implementation-Version, i.e. sekund.version (see build.gradle.kts); null when run from an IDE.
        options.release = ServerErrorReports::class.java.`package`?.implementationVersion
        options.environment = "server"
        options.isSendDefaultPii = false
        options.setBeforeSend { event, _ -> scrub(event) }
    }

    /** Removes query strings from everything an event says, and sign-in headers from its request. */
    internal fun scrub(event: SentryEvent): SentryEvent {
        val request = event.request
        if (request != null) {
            request.url = request.url?.let(ReportScrubbing::scrubText)
            request.queryString = null
            request.cookies = null
            request.headers = request.headers?.filterKeys { name -> !ReportScrubbing.isSecretHeader(name) }
        }
        val message = event.message
        if (message != null) {
            message.message = message.message?.let(ReportScrubbing::scrubText)
            message.formatted = message.formatted?.let(ReportScrubbing::scrubText)
        }
        for (exception in event.exceptions.orEmpty()) {
            exception.value = exception.value?.let(ReportScrubbing::scrubText)
        }
        for (breadcrumb in event.breadcrumbs.orEmpty()) {
            breadcrumb.message = breadcrumb.message?.let(ReportScrubbing::scrubText)
        }
        return event
    }
}
