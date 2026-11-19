package uk.dnpk.sekund.runtime.diagnostics

import io.sentry.Breadcrumb
import io.sentry.SentryEvent
import io.sentry.SentryOptions
import io.sentry.kotlin.multiplatform.Sentry
import uk.dnpk.sekund.protocol.diagnostics.ReportScrubbing

// This file is compiled twice: into jvmMain (desktop) and androidMain. Both use the Sentry Java SDK
// (on Android its options are SentryAndroidOptions, a kind of SentryOptions), so one copy serves both.

internal actual fun startSentry(settings: SentryStart) {
    Sentry.initWithPlatformOptions { options -> configure(options, settings) }
}

/** Sentry's options for Sekund: where to send, which release, and the scrubbing. */
internal fun configure(options: SentryOptions, settings: SentryStart) {
    options.dsn = settings.dsn
    options.release = settings.release
    options.environment = settings.environment
    // No IP addresses, user names or request bodies.
    options.isSendDefaultPii = false
    // The computer's name (desktop) could identify someone; the platform and version are enough.
    options.isAttachServerName = false
    options.setBeforeSend { event, _ -> SentryScrubber.scrub(event) }
    options.setBeforeBreadcrumb { breadcrumb, _ -> SentryScrubber.scrub(breadcrumb) }
}

/**
 * Removes what must never leave the device (see [ReportScrubbing]) from every event before it's sent:
 * query strings anywhere in the text, and the `Authorization` and `Cookie` headers of a request.
 */
internal object SentryScrubber {
    fun scrub(event: SentryEvent): SentryEvent {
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
            scrub(breadcrumb)
        }
        val extras = event.extras
        if (extras != null) {
            for ((key, value) in extras) {
                if (value is String) event.setExtra(key, ReportScrubbing.scrubText(value))
            }
        }
        return event
    }

    fun scrub(breadcrumb: Breadcrumb): Breadcrumb {
        breadcrumb.message = breadcrumb.message?.let(ReportScrubbing::scrubText)
        // e.g. an HTTP breadcrumb's "url".
        for ((key, value) in breadcrumb.data.toMap()) {
            if (value is String) breadcrumb.setData(key, ReportScrubbing.scrubText(value))
        }
        return breadcrumb
    }
}
