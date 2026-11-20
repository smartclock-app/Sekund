package uk.dnpk.sekund.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInputModeManager
import uk.dnpk.sekund.protocol.config.Orientation
import uk.dnpk.sekund.runtime.instances.valueFor
import uk.dnpk.sekund.sdk.clock.ClockFace
import uk.dnpk.sekund.sdk.plugin.ExtensionPoints
import uk.dnpk.sekund.ui.components.requestFocusWhenReady
import uk.dnpk.sekund.ui.components.sekundArrowKeys
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * The Sekund screen: a square main zone (clock face + main widgets) and a sidebar.
 *
 * ```
 * Landscape:                      Portrait:
 * +-----------+--------+          +-----------+
 * |           | alerts |          |   main    |
 * |   main    | widget |          |  (square) |
 * |  (square) | widget |          +-----------+
 * |           |  ...   |          |  sidebar  |
 * +-----------+--------+          +-----------+
 * ```
 *
 * Long-press anywhere opens the menu ([menuItems] gives its buttons). Tapping a widget that has an
 * expanded view opens it full screen. An "Offline" badge sits in the bottom corner while the internet is down.
 *
 * With a TV remote or keyboard: the arrows move between the widgets (and the main panel), OK opens
 * a widget's expanded view, and the Menu key or holding OK opens the menu (see [ShellKeys]). Back
 * closes the expanded view or the menu. Focus starts on the first thing in the sidebar.
 *
 * @param isCovered true while something is drawn over the whole shell (settings, accounts, an
 *   overlay). When it goes away, focus comes back to the shell.
 */
@Composable
fun Shell(
    state: ShellState,
    fallbackClockFace: ClockFace,
    menuItems: () -> List<MenuItem>,
    onInstallUpdate: () -> Unit,
    isCovered: Boolean = false,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var expandedInstanceId by remember { mutableStateOf<String?>(null) }

    val openMenu = { menuOpen = true }
    val expand = { instanceId: String -> expandedInstanceId = instanceId }
    val keys = remember { ShellKeys(isMenuOpen = { menuOpen }, setMenuOpen = { open -> menuOpen = open }) }

    // Where D-pad focus goes when nothing else is open: the sidebar's first focusable thing, or
    // failing that the main panel, so a remote always has something to act on.
    val sidebarFocus = remember { FocusRequester() }
    val mainFocus = remember { FocusRequester() }
    val showingShellOnly = !isCovered && !menuOpen && expandedInstanceId == null
    // Also ask again when a touch screen starts getting D-pad/keyboard input: under touch, widget
    // cards can't take focus (Android rules), so focus would otherwise be stuck on the main panel.
    val usingKeys = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    LaunchedEffect(showingShellOnly, usingKeys, state.hasSidebar) {
        if (showingShellOnly) {
            // Without a sidebar its requester isn't attached to anything, and asking it for focus
            // only logs "FocusRequester is not initialized" warnings, so leave it out.
            val targets = if (state.hasSidebar) listOf(sidebarFocus, mainFocus) else listOf(mainFocus)
            requestFocusWhenReady(targets)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Sekund.theme.colors.background)
            .onPreviewKeyEvent { event -> keys.handle(event) }
            .sekundArrowKeys()
            .pointerInput(Unit) { detectTapGestures(onLongPress = { openMenu() }) },
    ) {
        val clockFace = clockFaceFor(state, fallbackClockFace)
        // The main zone is a square as tall as the screen (landscape) or as wide as it (portrait).
        // Read these sizes here: inside Row/Column below, `maxWidth` isn't available.
        val screenWidth = maxWidth
        val screenHeight = maxHeight

        if (state.config.orientation == Orientation.Portrait) {
            Column(modifier = Modifier.fillMaxSize()) {
                val mainModifier = if (state.hasSidebar) Modifier.fillMaxWidth().height(screenWidth) else Modifier.fillMaxSize()
                MainZone(state, clockFace, onExpand = expand, onLongPress = openMenu, focusRequester = mainFocus, modifier = mainModifier)
                if (state.hasSidebar) {
                    Sidebar(state, onExpand = expand, onLongPress = openMenu, onInstallUpdate = onInstallUpdate, focusRequester = sidebarFocus, modifier = Modifier.fillMaxWidth().weight(1f))
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxSize()) {
                val mainModifier = if (state.hasSidebar) Modifier.fillMaxHeight().width(screenHeight) else Modifier.fillMaxSize()
                MainZone(state, clockFace, onExpand = expand, onLongPress = openMenu, focusRequester = mainFocus, modifier = mainModifier)
                if (state.hasSidebar) {
                    Sidebar(state, onExpand = expand, onLongPress = openMenu, onInstallUpdate = onInstallUpdate, focusRequester = sidebarFocus, modifier = Modifier.fillMaxHeight().weight(1f))
                }
            }
        }

        if (!state.isOnline) {
            OfflineBadge(modifier = Modifier.align(Alignment.BottomEnd).padding(Sekund.theme.spacing))
        }

        val expandedId = expandedInstanceId
        if (expandedId != null) {
            ExpandedView(state, instanceId = expandedId, onClose = { expandedInstanceId = null })
        }

        if (menuOpen) {
            LongPressMenu(items = menuItems(), onDismiss = { menuOpen = false })
        }
    }
}

/** The configured clock face, or [fallback] if it's missing, broken, or not a clock face. */
private fun clockFaceFor(state: ShellState, fallback: ClockFace): ClockFace {
    val instance = state.instances[state.config.clockFace] ?: return fallback
    return instance.valueFor(ExtensionPoints.ClockFaces) ?: fallback
}
