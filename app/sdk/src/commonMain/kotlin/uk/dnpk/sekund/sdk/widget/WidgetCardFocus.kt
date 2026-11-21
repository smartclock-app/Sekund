package uk.dnpk.sekund.sdk.widget

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import uk.dnpk.sekund.ui.components.sekundFocusable
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * What a focused card does: OK or a tap calls [onClick] (opens the widget's expanded view, if it has
 * one), holding OK or a long press calls [onLongClick] (opens the menu). The shell provides these.
 */
class WidgetCardActions(val onClick: () -> Unit, val onLongClick: () -> Unit)

/** Set by the shell around a widget that [focuses its own cards][Widget.focusesOwnCards]. */
val LocalWidgetCardActions = staticCompositionLocalOf<WidgetCardActions?> { null }

/**
 * Makes one card of a widget its own D-pad focus stop, with the focus ring, for widgets that show
 * several cards ([Widget.focusesOwnCards]), e.g. the calendar's "This week" and "Next week":
 *
 * ```kotlin
 * SekundCard(modifier = Modifier.widgetCardFocus()) { ... }
 * ```
 *
 * Does nothing outside the shell (e.g. in a preview).
 */
fun Modifier.widgetCardFocus(): Modifier = composed {
    val actions = LocalWidgetCardActions.current ?: return@composed this
    sekundFocusable(
        onClick = actions.onClick,
        onLongClick = actions.onLongClick,
        shape = RoundedCornerShape(Sekund.theme.cardRadius),
    )
}
