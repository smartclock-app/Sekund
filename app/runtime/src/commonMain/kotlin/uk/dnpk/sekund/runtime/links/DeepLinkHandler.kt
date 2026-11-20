package uk.dnpk.sekund.runtime.links

import co.touchlab.kermit.Logger
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.Serializable
import uk.dnpk.sekund.protocol.auth.DefinitionIssue
import uk.dnpk.sekund.runtime.services.AlertCenter
import uk.dnpk.sekund.runtime.services.ConfirmationCenter
import uk.dnpk.sekund.sdk.context.Alert
import kotlin.time.Duration.Companion.seconds

/** How opening a link (or installing from an address) went. [message] is for people. */
@Serializable
data class LinkResult(val ok: Boolean, val message: String)

/**
 * What an allowed import does. The app wires these to DeclarativeWidgets, AuthProviderFiles and
 * LegacyImport; tests pass fakes. The definition installers return the problems found (empty = installed).
 */
class ImportTargets(
    val installWidget: suspend (id: String, text: String) -> List<DefinitionIssue>,
    val installAuthProvider: suspend (id: String, text: String) -> List<DefinitionIssue>,
    val importLegacyConfig: suspend (text: String) -> Unit,
    /** True if a user definition with this id is installed already (so it would be replaced). */
    val isInstalled: (id: String) -> Boolean = { false },
)

/**
 * Opens `sekund://` links ([open]) and installs definitions from an address ([installFromUrl], the
 * `definitions.installFromUrl` action).
 *
 * Nothing from outside changes the device without the person at the screen agreeing: an import is
 * fetched and checked first, then summarised (what it is, its name, the hosts it will contact) in a
 * [ConfirmationCenter] question, and applied only on Allow. A pairing link shows the pairing PIN, which
 * has to be typed into the companion, so it needs no extra question.
 *
 * The outcome is returned (for the device API) and, when something went wrong, also shown on screen
 * for a little while, because whoever opened the link may only be looking at the device.
 */
class DeepLinkHandler(
    private val http: HttpClient,
    private val confirmations: ConfirmationCenter,
    private val alerts: AlertCenter,
    private val targets: ImportTargets,
    private val startPairing: suspend (clientName: String, pairingId: String) -> Unit,
    private val scope: CoroutineScope,
) {
    private val log = Logger.withTag("Links")
    private var clearAlert: Job? = null

    suspend fun open(text: String): LinkResult {
        val result = when (val parsed = DeepLinks.parse(text)) {
            is ParsedLink.Invalid -> LinkResult(ok = false, message = parsed.reason)
            is ParsedLink.Valid -> when (val link = parsed.link) {
                is DeepLink.Import -> importFrom(link.url, allowConfig = true)
                is DeepLink.Pair -> pair(link)
            }
        }
        return reported(result)
    }

    /** Installs a widget, photo source or sign-in provider from [url], once allowed. Old configs are refused here. */
    suspend fun installFromUrl(url: String): LinkResult {
        if (!DeepLinks.isWebAddress(url)) return reported(LinkResult(ok = false, message = "Only http:// and https:// addresses can be installed from"))
        return reported(importFrom(url, allowConfig = false))
    }

    private suspend fun importFrom(url: String, allowConfig: Boolean): LinkResult {
        val text = try {
            fetch(url)
        } catch (error: CancellationException) {
            throw error
        } catch (error: FetchProblem) {
            return LinkResult(ok = false, message = error.message ?: "Couldn't download it")
        } catch (error: Exception) {
            log.w(error) { "Couldn't download $url" }
            return LinkResult(ok = false, message = "Couldn't download it: ${error.message ?: error::class.simpleName}")
        }

        val detected = ImportDetector.detect(url, text)
        if (detected is DetectedImport.Unusable) return LinkResult(ok = false, message = detected.reason)
        if (detected is DetectedImport.LegacyConfig && !allowConfig) {
            return LinkResult(ok = false, message = "That's a whole config.json, not a definition. Open it as a sekund://import link instead.")
        }

        val summary = summaryOf(detected)
        val notes = summary.notes.toMutableList()
        val id = idOf(detected)
        if (id != null && targets.isInstalled(id)) notes.add("Replaces the installed '$id'")

        val allowed = confirmations.ask(
            title = "Install ${summary.what.lowercase()} '${summary.name}'?",
            details = detailsOf(url, summary, notes),
            allowLabel = "Install",
        )
        if (!allowed) {
            log.i { "Not installing $url: denied on screen (or nobody answered)" }
            return LinkResult(ok = false, message = "It wasn't allowed on the device's screen")
        }
        return apply(detected, summary)
    }

    private suspend fun apply(detected: DetectedImport, summary: ImportSummary): LinkResult {
        val issues = when (detected) {
            is DetectedImport.Widget -> targets.installWidget(detected.id, detected.text)
            is DetectedImport.AuthProvider -> targets.installAuthProvider(detected.id, detected.text)
            is DetectedImport.LegacyConfig -> {
                try {
                    targets.importLegacyConfig(detected.text)
                } catch (error: IllegalStateException) {
                    return LinkResult(ok = false, message = error.message ?: "The import failed")
                }
                emptyList()
            }
            is DetectedImport.Unusable -> return LinkResult(ok = false, message = detected.reason)
        }
        if (issues.isNotEmpty()) {
            return LinkResult(ok = false, message = "Not installed: ${issues.joinToString("; ") { issue -> issue.message }}")
        }
        log.i { "Installed ${summary.what.lowercase()} '${summary.name}' from a link" }
        return LinkResult(ok = true, message = "Installed ${summary.what.lowercase()} '${summary.name}'")
    }

    private suspend fun pair(link: DeepLink.Pair): LinkResult {
        try {
            startPairing(link.clientName, link.pairingId)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            return LinkResult(ok = false, message = error.message ?: "Couldn't start pairing")
        }
        return LinkResult(ok = true, message = "Showing the pairing PIN for ${link.clientName}")
    }

    /** Downloads [url] as text, refusing anything over [MAX_BYTES] (definitions are small). */
    private suspend fun fetch(url: String): String {
        val response = try {
            http.get(url)
        } catch (error: HttpRequestTimeoutException) {
            throw FetchProblem("Couldn't download it: no answer from the server")
        } catch (error: IOException) {
            throw FetchProblem("Couldn't download it: ${error.message ?: "network error"}")
        }
        if (!response.status.isSuccess()) throw FetchProblem("Couldn't download it: the server answered ${response.status.value}")
        val length = response.contentLength()
        if (length != null && length > MAX_BYTES) throw FetchProblem("That file is too big to be a Sekund definition")
        val text = response.bodyAsText()
        if (text.length > MAX_BYTES) throw FetchProblem("That file is too big to be a Sekund definition")
        return text
    }

    private fun detailsOf(url: String, summary: ImportSummary, notes: List<String>): List<String> {
        val lines = mutableListOf("From: ${ImportDetector.hostsOf(listOf(url)).single()}")
        if (summary.hosts.isNotEmpty()) lines.add("Contacts: ${summary.hosts.joinToString(", ")}")
        lines.addAll(notes)
        return lines
    }

    private fun summaryOf(detected: DetectedImport): ImportSummary = when (detected) {
        is DetectedImport.Widget -> detected.summary
        is DetectedImport.AuthProvider -> detected.summary
        is DetectedImport.LegacyConfig -> detected.summary
        is DetectedImport.Unusable -> error("unreachable: unusable imports are refused before this")
    }

    private fun idOf(detected: DetectedImport): String? = when (detected) {
        is DetectedImport.Widget -> detected.id
        is DetectedImport.AuthProvider -> detected.id
        else -> null
    }

    /** Shows a failure on screen for a little while (the person may only be looking at the device), and returns [result]. */
    private fun reported(result: LinkResult): LinkResult {
        if (!result.ok) {
            log.w { "Link not used: ${result.message}" }
            alerts.show(ALERT_OWNER, Alert(title = "Link not used", subtitle = result.message))
            // A newer failure replaces the alert and gets its own 20 seconds.
            clearAlert?.cancel()
            clearAlert = scope.launch {
                delay(20.seconds)
                alerts.clear(ALERT_OWNER)
            }
        }
        return result
    }

    private class FetchProblem(message: String) : Exception(message)

    companion object {
        /** Definitions are a few kilobytes; anything over this isn't one. */
        const val MAX_BYTES = 1_000_000
        private const val ALERT_OWNER = "links"
    }
}
