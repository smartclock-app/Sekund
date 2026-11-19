package uk.dnpk.sekund.runtime.logging

import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Severity
import uk.dnpk.sekund.runtime.diagnostics.ErrorReports

/**
 * Passes the app's log on to error reports (docs/diagnostics.md): errors become reports, and info and
 * warnings become breadcrumbs, the trail sent along with the next report to show what led up to it.
 *
 * Installed as a Kermit log writer next to [LogBuffer]; does nothing while reports aren't being sent.
 */
class SentryLogWriter(private val reports: ErrorReports) : LogWriter() {
    override fun isLoggable(tag: String, severity: Severity): Boolean = reports.isSending && severity >= Severity.Info

    override fun log(severity: Severity, message: String, tag: String, throwable: Throwable?) {
        if (severity >= Severity.Error) {
            reports.error(throwable, "[$tag] $message")
        } else {
            val text = if (throwable == null) message else "$message (${throwable::class.simpleName}: ${throwable.message})"
            reports.breadcrumb(severity, tag, text)
        }
    }
}
