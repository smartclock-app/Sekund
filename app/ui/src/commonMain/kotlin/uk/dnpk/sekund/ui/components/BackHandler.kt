package uk.dnpk.sekund.ui.components

import androidx.compose.runtime.Composable
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

/**
 * Calls [onBack] when the user goes "back": the Back button of a TV remote or the Android back
 * gesture, or Esc on the desktop.
 *
 * Put one in each thing that Back should close (a menu, a full-screen page). When several are on
 * screen, only the one composed **last** runs, i.e. the one drawn on top, so Back always closes
 * the topmost thing first. When none is on screen, the platform does its usual thing.
 *
 * It works whether or not anything has focus, unlike a key handler.
 *
 * @param enabled false to let Back pass through to the next handler down.
 */
@Composable
fun SekundBackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    // A wrapper round the navigationevent library, which can also describe predictive back
    // animations; Sekund only needs "back was pressed".
    val state = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(state = state, isBackEnabled = enabled, onBackCompleted = onBack)
}
