package uk.dnpk.sekund.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import uk.dnpk.sekund.ui.theme.Sekund

// D-pad and keyboard focus, for TV remotes and for a keyboard on the desktop/Raspberry Pi.
//
// Compose moves focus with the arrow keys by itself, and a focused `clickable` already clicks on
// OK/Enter. What it doesn't do is make the focused element easy to see from across a room: that's
// what these helpers add.
//
//   Modifier.sekundFocusRing()     a thick ring and a slight zoom while focused (for buttons, rows...)
//   Modifier.sekundFocusable(...)  clickable + the ring: for whole cards and tiles
//   Modifier.sekundFocusTrap(...)  keeps focus inside a full-screen page or menu while it's open
//   Modifier.sekundArrowKeys()     the arrow keys move focus on the desktop too, as the D-pad does on Android

/** How much a focused element grows, so it stands out even without looking at the ring. */
private const val FOCUSED_SCALE = 1.03f

/** The thickness of the focus ring. */
private val RingWidth = 3.dp

/**
 * Draws a ring in the theme's `focusRing` colour around this element while it has D-pad/keyboard
 * focus, and zooms it slightly.
 *
 * Put it in front of whatever makes the element focusable (`clickable`, a Button...), because
 * `onFocusChanged` watches the focusable thing that comes *after* it in the chain:
 *
 * ```
 * Modifier.sekundFocusRing().clickable { ... }
 * ```
 *
 * On a touch screen nothing changes: tapping doesn't give focus to buttons, so the ring never shows.
 *
 * @param shape the ring's shape; by default rounded like a card.
 * @param zoom false to keep the size (e.g. for wide rows, where zooming would overlap neighbours).
 */
fun Modifier.sekundFocusRing(shape: Shape? = null, zoom: Boolean = true): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val theme = Sekund.theme
    val ringShape = shape ?: RoundedCornerShape(theme.cardRadius)
    val targetScale = if (focused && zoom) FOCUSED_SCALE else 1f
    val scale by animateFloatAsState(targetScale)

    var result = this
        .onFocusChanged { state -> focused = state.isFocused }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    if (focused) {
        result = result.border(RingWidth, theme.colors.focusRing, ringShape)
    }
    result
}

/**
 * Makes a whole card or tile focusable with the D-pad, with the [focus ring][sekundFocusRing].
 * OK/Enter (or a tap) calls [onClick]; a long press (finger or held OK) calls [onLongClick].
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.sekundFocusable(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    shape: Shape? = null,
    zoom: Boolean = true,
): Modifier = this
    .sekundFocusRing(shape = shape, zoom = zoom)
    .combinedClickable(onClick = onClick, onLongClick = onLongClick)

/**
 * Makes the arrow keys move focus between focusable things, on every platform.
 *
 * Android already does this for a remote's D-pad, but the desktop only moves focus with Tab. Put
 * it on the root of each full-screen layer (the shell, a settings page, an overlay). Text boxes
 * see the arrows first (to move the cursor), so this only acts when they don't use them.
 */
fun Modifier.sekundArrowKeys(): Modifier = composed {
    val focusManager = LocalFocusManager.current
    onKeyEvent { event ->
        val direction = focusDirectionFor(event.key)
        if (direction == null || event.type != KeyEventType.KeyDown) {
            false
        } else {
            focusManager.moveFocus(direction)
        }
    }
}

/** The way an arrow key moves focus, or null for any other key. */
private fun focusDirectionFor(key: Key): FocusDirection? {
    return when (key) {
        Key.DirectionUp -> FocusDirection.Up
        Key.DirectionDown -> FocusDirection.Down
        Key.DirectionLeft -> FocusDirection.Left
        Key.DirectionRight -> FocusDirection.Right
        else -> null
    }
}

/**
 * Keeps D-pad focus inside this element while it's on screen: the arrow keys stop at its edges
 * instead of wandering to whatever is drawn underneath (the shell behind the settings, say).
 * Back is how you leave it.
 *
 * Pass the [FocusRequester] from [rememberInitialFocus] to put focus on the first thing inside
 * as soon as it opens:
 *
 * ```
 * val initialFocus = rememberInitialFocus()
 * Column(modifier = Modifier.sekundFocusTrap(initialFocus)) { ... }
 * ```
 */
fun Modifier.sekundFocusTrap(initialFocus: FocusRequester? = null): Modifier {
    var result = this
    if (initialFocus != null) result = result.focusRequester(initialFocus)
    return result
        // cancelFocusChange() refuses any move that would leave the group.
        .focusProperties { onExit = { cancelFocusChange() } }
        // focusGroup(): the children count as one group; asking the group for focus focuses its first child.
        .focusGroup()
}

/**
 * A [FocusRequester] that asks for focus once, as soon as the element it's attached to is on
 * screen. Attach it with `Modifier.focusRequester(...)`, or pass it to [sekundFocusTrap].
 *
 * @param key ask again whenever this changes (e.g. the page shown inside a screen).
 */
@Composable
fun rememberInitialFocus(key: Any? = Unit): FocusRequester {
    val requester = remember { FocusRequester() }
    LaunchedEffect(key) {
        requestFocusWhenReady(listOf(requester))
    }
    return requester
}

/** How many frames [requestFocusWhenReady] keeps trying for. */
private const val FOCUS_ATTEMPTS = 10

/**
 * Gives focus to the first of [requesters] that can take it, trying again on the next few frames
 * if none can yet: right after a screen appears (or the window opens) focus requests can be
 * refused until everything is laid out and the window itself has focus.
 *
 * @return true if one of them got focus.
 */
suspend fun requestFocusWhenReady(requesters: List<FocusRequester>): Boolean {
    repeat(FOCUS_ATTEMPTS) {
        for (requester in requesters) {
            if (requestFocusSafely(requester)) return true
        }
        // Wait for the next frame (≈ requestAnimationFrame) and try again.
        withFrameNanos { }
    }
    return false
}

/**
 * Asks [requester] for focus once, ignoring the case where it isn't attached to anything (yet),
 * which Compose reports by throwing.
 *
 * @return true if something got focus.
 */
private fun requestFocusSafely(requester: FocusRequester): Boolean {
    return try {
        requester.requestFocus()
    } catch (notAttached: IllegalStateException) {
        false
    }
}
