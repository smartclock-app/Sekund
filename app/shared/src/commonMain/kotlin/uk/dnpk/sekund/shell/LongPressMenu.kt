package uk.dnpk.sekund.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import uk.dnpk.sekund.ui.components.SekundBackHandler
import uk.dnpk.sekund.ui.components.rememberInitialFocus
import uk.dnpk.sekund.ui.components.sekundFocusRing
import uk.dnpk.sekund.ui.components.sekundFocusTrap
import uk.dnpk.sekund.ui.theme.Sekund
import kotlin.time.Duration.Companion.seconds

/** How long the menu stays open if nothing is pressed. */
private val AUTO_HIDE_AFTER = 8.seconds

/**
 * The menu opened by long-pressing the screen: a sheet along the bottom with one large tile per
 * [items] entry, over a dimmed screen.
 *
 * ```
 * +--------------------------------------+
 * |          (dimmed screen)             |
 * |  +--------------------------------+  |
 * |  | [Reload] [Settings] [Accounts] |  |
 * +--+--------------------------------+--+
 * ```
 *
 * Tapping outside the sheet closes it, and it closes by itself after a few seconds.
 *
 * With a remote: focus starts on the first tile and can't leave the sheet; OK picks a tile and
 * Back closes the menu.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LongPressMenu(items: List<MenuItem>, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(AUTO_HIDE_AFTER)
        onDismiss()
    }

    SekundBackHandler(onBack = onDismiss)
    val initialFocus = rememberInitialFocus()

    val theme = Sekund.theme
    // Only the top corners are rounded: the sheet sits on the bottom edge of the screen.
    val sheetShape = RoundedCornerShape(topStart = theme.panelRadius, topEnd = theme.panelRadius)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.colors.scrim)
            // A tap handler rather than `clickable`, so the scrim isn't a D-pad focus stop.
            .pointerInput(Unit) { detectTapGestures(onTap = { onDismiss() }) },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(theme.colors.card, sheetShape)
                // Swallow taps on the sheet itself, so only taps on the scrim close the menu.
                .pointerInput(Unit) { detectTapGestures() }
                .sekundFocusTrap(initialFocus)
                .padding(theme.cardPadding),
        ) {
            // FlowRow wraps onto a new line when the tiles don't fit across (e.g. a portrait tablet).
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(theme.spacing, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(theme.spacing),
                modifier = Modifier.fillMaxWidth(),
            ) {
                for (item in items) {
                    MenuTile(item, onClick = { item.onClick(); onDismiss() })
                }
            }
        }
    }
}

/** One large, easy-to-hit tile in the menu sheet. */
@Composable
private fun MenuTile(item: MenuItem, onClick: () -> Unit) {
    val theme = Sekund.theme
    val shape = RoundedCornerShape(theme.cardRadius)
    Box(
        modifier = Modifier
            .widthIn(min = 160.dp)
            .heightIn(min = 96.dp)
            .sekundFocusRing(shape = shape)
            .clip(shape)
            .background(theme.colors.surfaceTint)
            .clickable(onClick = onClick)
            .padding(theme.spacing),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = item.label,
            style = Sekund.type.title,
            color = theme.colors.onCard,
            textAlign = TextAlign.Center,
        )
    }
}
