package uk.dnpk.sekund.shell

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import uk.dnpk.sekund.runtime.instances.RunningInstance
import uk.dnpk.sekund.runtime.instances.valueFor
import uk.dnpk.sekund.sdk.plugin.ExtensionPoints
import uk.dnpk.sekund.sdk.widget.LocalWidgetCardActions
import uk.dnpk.sekund.sdk.widget.WidgetCardActions
import uk.dnpk.sekund.sdk.widget.WidgetLocation
import uk.dnpk.sekund.ui.components.ErrorCard
import uk.dnpk.sekund.ui.components.sekundFocusable
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * Draws the widget instance [instanceId] at [location], or an error card explaining why it can't be
 * shown. Nothing a single widget does wrong in config.json can blank the screen.
 */
@Composable
fun InstanceSlot(
    state: ShellState,
    instanceId: String,
    location: WidgetLocation,
    onExpand: (String) -> Unit,
    onLongPress: () -> Unit,
) {
    val instance = state.instances[instanceId]
    if (instance == null) {
        ErrorCard(title = "Unknown widget '$instanceId'", message = "The layout mentions it, but no instance has that id.")
        return
    }
    if (instance is RunningInstance.Failed) {
        ErrorCard(title = "'$instanceId' couldn't start", message = instance.reason)
        return
    }

    val widget = instance.valueFor(ExtensionPoints.Widgets)
    if (widget == null) {
        ErrorCard(title = "'$instanceId' isn't a widget", message = "It can't be placed in the layout.")
        return
    }

    val allowedLocations = state.registry.contribution(instance.config.type)?.widgetLocations.orEmpty()
    if (location !in allowedLocations) {
        val where = location.name.lowercase()
        ErrorCard(title = "'$instanceId' can't go in the $where", message = "Move it in the layout settings.")
        return
    }

    // Tap (or OK on a remote) opens the expanded view, if the widget has one; long-press opens the
    // menu, as everywhere else. Every widget can take D-pad focus, even without an expanded view:
    // focus is how a remote scrolls the sidebar, and holding OK on it opens the menu.
    val onClick = { if (widget.hasExpandedView) onExpand(instanceId) }

    if (widget.focusesOwnCards) {
        // Each of the widget's cards is its own focus stop (Modifier.widgetCardFocus), with these actions.
        CompositionLocalProvider(LocalWidgetCardActions provides WidgetCardActions(onClick, onLongPress)) {
            Box(modifier = Modifier.fillMaxWidth().focusGroup()) {
                widget.Content(location)
            }
        }
        return
    }

    val focusModifier = Modifier.sekundFocusable(
        onClick = onClick,
        onLongClick = onLongPress,
        shape = RoundedCornerShape(Sekund.theme.cardRadius),
    )
    Box(modifier = Modifier.fillMaxWidth().then(focusModifier)) {
        widget.Content(location)
    }
}
