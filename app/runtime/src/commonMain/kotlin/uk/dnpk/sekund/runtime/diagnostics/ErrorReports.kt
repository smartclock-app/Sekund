package uk.dnpk.sekund.runtime.diagnostics

import co.touchlab.kermit.Severity

/**
 * Where errors go to reach the developer (Sentry, see docs/diagnostics.md). Everything here is
 * ignored unless [isSending]: in builds without a Sentry project, or with error reports turned off.
 */
interface ErrorReports {
    /** True while reports are actually being sent. */
    val isSending: Boolean

    /**
     * Reports an error. The same [throwable] is only reported once, so code that reports an error with
     * extra [tags] and then logs it doesn't send it twice.
     *
     * @param tags short facts to search reports by, e.g. `"plugin" to "weather"`. Never settings or secrets.
     */
    fun error(throwable: Throwable?, message: String, tags: Map<String, String> = emptyMap())

    /** Remembers something that happened, sent along with the next error to show what led up to it. */
    fun breadcrumb(severity: Severity, tag: String, message: String)

    /** Sends nothing; for tests and for code that runs without an [AppGraph][uk.dnpk.sekund.runtime.AppGraph]. */
    object None : ErrorReports {
        override val isSending: Boolean = false
        override fun error(throwable: Throwable?, message: String, tags: Map<String, String>) {}
        override fun breadcrumb(severity: Severity, tag: String, message: String) {}
    }
}
