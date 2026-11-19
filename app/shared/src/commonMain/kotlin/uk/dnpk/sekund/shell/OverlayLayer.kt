package uk.dnpk.sekund.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import uk.dnpk.sekund.runtime.services.OverlayCenter
import uk.dnpk.sekund.ui.components.SekundBackHandler
import uk.dnpk.sekund.ui.components.rememberInitialFocus
import uk.dnpk.sekund.ui.components.sekundArrowKeys
import uk.dnpk.sekund.ui.components.sekundFocusTrap
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * Draws the most important overlay (if any) over the whole screen, on top of a dimming scrim.
 * Overlays sit above expanded views and the long-press menu, because they're interruptions the
 * user should see straight away.
 *
 * With a remote, the overlay itself takes focus (it's the "dismiss" action): OK or Back closes a
 * `dismissOnTap` overlay. Back on any other overlay does nothing, rather than closing a screen
 * hidden underneath it.
 *
 * @param onDismiss called with the owner's id when the user taps a `dismissOnTap` overlay.
 */
@Composable
fun OverlayLayer(entries: Map<String, OverlayCenter.Entry>, onDismiss: (owner: String) -> Unit) {
    val top = OverlayCenter.top(entries) ?: return

    // key(): a different owner gets a fresh composition, so one overlay's state never leaks into the next.
    key(top.owner) {
        val dismissable = top.overlay.dismissOnTap
        val dismiss = { onDismiss(top.owner) }
        // Back closes it if it can be closed; otherwise Back is swallowed here.
        SekundBackHandler(onBack = { if (dismissable) dismiss() })
        val initialFocus = rememberInitialFocus()

        var modifier = Modifier.fillMaxSize().background(Sekund.theme.colors.scrim).sekundArrowKeys()
        if (dismissable) {
            // The pointerInput key makes the tap handler follow the current owner.
            modifier = modifier.pointerInput(top.owner) { detectTapGestures(onTap = { dismiss() }) }
            modifier = modifier.onKeyEvent { event -> dismissOnOk(event, dismiss) }
        } else {
            // Still swallow taps, so they don't reach the widgets underneath.
            modifier = modifier.pointerInput(Unit) { detectTapGestures() }
        }
        // Focus on the overlay (or a button inside it), kept from wandering to the screen underneath.
        modifier = modifier.sekundFocusTrap(initialFocus).focusable()
        Box(modifier = modifier) {
            top.overlay.content()
        }
    }
}

/**
 * OK/Enter released on a focused, dismissable overlay: closes it.
 *
 * @return true if the key was used.
 */
private fun dismissOnOk(event: KeyEvent, dismiss: () -> Unit): Boolean {
    if (isOkRelease(event)) {
        dismiss()
        return true
    }
    return false
}
