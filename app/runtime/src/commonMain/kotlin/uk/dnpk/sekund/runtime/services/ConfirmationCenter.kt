package uk.dnpk.sekund.runtime.services

import androidx.compose.runtime.Composable
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import uk.dnpk.sekund.runtime.auth.randomUrlSafe
import uk.dnpk.sekund.sdk.context.Overlay
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Something waiting for the person in front of the screen to allow or deny it.
 *
 * @property title e.g. "Install the widget 'Bin day'?"
 * @property details one line each, e.g. "Contacts: bins.example.com".
 * @property allowLabel the Allow button's text, e.g. "Install".
 * @property expiresAt when it counts as denied if nobody answered.
 */
class PendingConfirmation(
    val id: String,
    val title: String,
    val details: List<String>,
    val allowLabel: String,
    val expiresAt: Instant,
    private val answer: CompletableDeferred<Boolean>,
) {
    /** Allow (true) or deny (false). Only the first answer counts. */
    fun answer(allow: Boolean) {
        answer.complete(allow)
    }
}

/**
 * Asks the person in front of the screen before something from outside changes the device: a
 * `sekund://` link, or `definitions.installFromUrl` from a companion.
 *
 * Each question is a full-screen overlay (through [OverlayCenter], above every other overlay) with
 * Allow and Deny. Nobody answering within [timeout] counts as Deny, so a link opened while nobody's
 * looking can't wait forever.
 *
 * @param view draws one question: the app passes the shared module's `ConfirmationView` (the runtime
 *   has no UI of its own). Tests leave it empty.
 */
class ConfirmationCenter(
    private val overlays: OverlayCenter,
    private val view: @Composable (PendingConfirmation) -> Unit = {},
    private val timeout: Duration = 2.minutes,
    private val clock: Clock = Clock.System,
) {
    private val current = MutableStateFlow<List<PendingConfirmation>>(emptyList())

    /** Questions waiting for an answer, oldest first. */
    val pending: StateFlow<List<PendingConfirmation>> = current

    /**
     * Shows the question and waits for the answer.
     *
     * @return true only if someone pressed Allow; false for Deny or no answer within the timeout.
     */
    suspend fun ask(title: String, details: List<String>, allowLabel: String = "Allow"): Boolean {
        val answer = CompletableDeferred<Boolean>()
        val confirmation = PendingConfirmation(
            id = randomUrlSafe(9),
            title = title,
            details = details,
            allowLabel = allowLabel,
            expiresAt = clock.now() + timeout,
            answer = answer,
        )
        val owner = "confirmation:${confirmation.id}"
        current.update { list -> list + confirmation }
        overlays.show(owner, Overlay(priority = PRIORITY, dismissOnTap = false) { view(confirmation) })
        try {
            return withTimeoutOrNull(timeout) { answer.await() } ?: false
        } finally {
            overlays.clear(owner)
            current.update { list -> list - confirmation }
        }
    }

    /** Answers the question [id] (e.g. from a test or the device API). Returns false if it isn't waiting. */
    fun answer(id: String, allow: Boolean): Boolean {
        val confirmation = current.value.firstOrNull { pending -> pending.id == id } ?: return false
        confirmation.answer(allow)
        return true
    }

    companion object {
        /** Above any plugin's overlay, even an urgent one: the question must be seen to be answered. */
        const val PRIORITY = Overlay.URGENT + 1
    }
}
