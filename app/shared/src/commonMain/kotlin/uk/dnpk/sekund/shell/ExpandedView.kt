package uk.dnpk.sekund.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import uk.dnpk.sekund.runtime.instances.valueFor
import uk.dnpk.sekund.sdk.plugin.ExtensionPoints
import uk.dnpk.sekund.ui.components.SekundBackHandler
import uk.dnpk.sekund.ui.components.SekundButton
import uk.dnpk.sekund.ui.components.SekundButtonStyle
import uk.dnpk.sekund.ui.components.rememberInitialFocus
import uk.dnpk.sekund.ui.components.sekundFocusTrap
import uk.dnpk.sekund.ui.icons.SekundIcons
import uk.dnpk.sekund.ui.theme.Sekund
import kotlin.time.Duration.Companion.minutes

/** How long an expanded view stays open with nobody touching it before returning to the normal screen. */
private val AUTO_CLOSE_AFTER = 2.minutes

/**
 * A widget's full-screen view, opened by tapping it:
 *
 * ```
 * < Back
 * +----------------------+
 * |  the widget's        |
 * |  expanded content    |
 * +----------------------+
 * ```
 *
 * Closes by itself so the display doesn't get stuck. Back (remote, gesture, Esc) closes it too.
 * With a remote, focus starts on the Back button and stays inside the view.
 */
@Composable
fun ExpandedView(state: ShellState, instanceId: String, onClose: () -> Unit) {
    val widget = state.instances[instanceId]?.valueFor(ExtensionPoints.Widgets)
    if (widget == null) {
        // The instance was removed while open.
        LaunchedEffect(instanceId) { onClose() }
        return
    }

    LaunchedEffect(instanceId) {
        delay(AUTO_CLOSE_AFTER)
        onClose()
    }

    SekundBackHandler(onBack = onClose)
    val initialFocus = rememberInitialFocus()

    val spacing = Sekund.theme.spacing
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Sekund.theme.colors.background)
            .sekundFocusTrap(initialFocus)
            .padding(spacing),
    ) {
        SekundButton(
            text = "Back",
            onClick = onClose,
            style = SekundButtonStyle.Text,
            icon = SekundIcons.ChevronLeft,
        )
        // weight(1f): the widget gets all the height left under the back button.
        Box(modifier = Modifier.fillMaxWidth().weight(1f).padding(top = spacing)) {
            widget.ExpandedContent()
        }
    }
}
