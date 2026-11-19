package uk.dnpk.sekund.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.draw.clip
import uk.dnpk.sekund.sdk.clock.ClockFace
import uk.dnpk.sekund.sdk.widget.WidgetLocation
import uk.dnpk.sekund.ui.components.ErrorCard
import uk.dnpk.sekund.ui.components.MessageCard
import uk.dnpk.sekund.ui.components.sekundFocusRing
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * The main square: a rounded, tinted panel with any main-zone widgets at the top and the clock
 * face in the space left underneath, sitting in the bottom-left corner.
 *
 * ```
 * +----------------------+
 * | [main widget]        |
 * |                      |
 * | 09:41 ⁴¹             |
 * | Monday 3rd March     |
 * +----------------------+
 * ```
 *
 * The panel itself can take D-pad focus (with a ring), so a remote has somewhere to be even
 * when no widget can be focused; OK on it opens the menu. Touch is unchanged: a tap does nothing.
 *
 * @param focusRequester lets the shell put focus on the panel.
 */
@Composable
fun MainZone(
    state: ShellState,
    clockFace: ClockFace,
    onExpand: (String) -> Unit,
    onLongPress: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val theme = Sekund.theme
    val panelShape = RoundedCornerShape(theme.panelRadius)
    Box(
        modifier = modifier
            .padding(theme.spacing)
            .sekundFocusRing(shape = panelShape, zoom = false)
            .focusRequester(focusRequester)
            // Only keys: a `clickable` would also react to taps.
            .onKeyEvent { event -> openMenuOnOk(event, openMenu = onLongPress) }
            .focusable()
            // clip: a full-panel face (a photo) gets the panel's rounded corners too.
            .clip(panelShape)
            .background(theme.colors.surfaceTint, panelShape),
    ) {
        // A full-panel face goes underneath everything, ignoring the panel's padding.
        if (clockFace.fillsPanel) {
            Box(modifier = Modifier.fillMaxSize()) { clockFace.Content() }
        }
        Column(
            modifier = Modifier.fillMaxSize().padding(theme.cardPadding),
            verticalArrangement = Arrangement.spacedBy(theme.spacing),
        ) {
            for (instanceId in state.config.layout.main) {
                InstanceSlot(state, instanceId, WidgetLocation.Main, onExpand, onLongPress)
            }
            if (!clockFace.fillsPanel) {
                // weight(1f): the clock face gets whatever height the widgets leave.
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.BottomStart) {
                    clockFace.Content()
                }
            }
        }
    }
}

/**
 * OK/Enter released on the focused main panel: opens the menu.
 *
 * @return true if the key was used.
 */
private fun openMenuOnOk(event: KeyEvent, openMenu: () -> Unit): Boolean {
    if (isOkRelease(event)) {
        openMenu()
        return true
    }
    return false
}

/**
 * The scrolling column: config problems, the update card and alerts first, then the sidebar widgets in order.
 * It scrolls by itself to keep the focused widget in view.
 *
 * @param focusRequester asking it for focus focuses the first focusable thing in the sidebar.
 */
@Composable
fun Sidebar(
    state: ShellState,
    onExpand: (String) -> Unit,
    onLongPress: () -> Unit,
    onInstallUpdate: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val spacing = Sekund.theme.spacing
    Column(
        modifier = modifier
            .focusRequester(focusRequester)
            // A group, so asking it for focus focuses its first child.
            .focusGroup()
            .verticalScroll(rememberScrollState())
            .padding(spacing),
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        val problem = state.configProblem
        if (problem != null) {
            ErrorCard(title = "config.json has a problem", message = problem)
        }
        val update = state.update.available()
        if (update != null) {
            UpdateCard(update, state.update.install, onInstall = onInstallUpdate)
        }
        for (alert in state.alerts.values) {
            MessageCard(title = alert.title, message = alert.subtitle, qrCode = alert.qrCode)
        }
        for (instanceId in state.config.layout.sidebar) {
            InstanceSlot(state, instanceId, WidgetLocation.Sidebar, onExpand, onLongPress)
        }
    }
}
