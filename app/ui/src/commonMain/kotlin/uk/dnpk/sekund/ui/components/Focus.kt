package uk.dnpk.sekund.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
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
//   Modifier.sekundTextField()     a text box you can move past with a remote: OK starts typing

/** How much a focused element grows, so it stands out even without looking at the ring. */
private const val FOCUSED_SCALE = 1.03f

/** The thickness of the focus ring. */
private val RingWidth = 3.dp

/**
 * Whether the focus ring should show, a bit like a web page's `:focus-visible`:
 * - hidden at startup, although something has focus (the shell's main panel);
 * - shown when a key is pressed;
 * - hidden again after [hideAfterMs] without a key press, or when a mouse or finger presses.
 *
 * While it's hidden, the first arrow or OK press only brings it back (see [sekundArrowKeys]).
 *
 * One is shared by everything inside a [SekundTheme][uk.dnpk.sekund.ui.theme.SekundTheme]
 * ([LocalFocusVisibility]); [sekundArrowKeys], on the root of every full-screen layer, keeps it up to date.
 *
 * @param hideAfterMs how long the ring stays after the last key press; null to keep it.
 * @param shownAtStart true to show the ring (and let the first key act) from the start.
 */
class FocusVisibility(
    val hideAfterMs: Long? = 10_000L,
    shownAtStart: Boolean = false,
) {
    /** True while the ring should show around whatever has focus. */
    var keysPressed by mutableStateOf(shownAtStart)
        internal set

    /** Goes up on every key press, so the hide timer starts again. */
    internal var lastKeyPress by mutableStateOf(0L)

    companion object {
        /** Always shows the ring and never swallows a key: for tests that drive the UI with keys. */
        fun alwaysShown(): FocusVisibility = FocusVisibility(hideAfterMs = null, shownAtStart = true)
    }
}

/** The [FocusVisibility] for this part of the UI. [SekundTheme][uk.dnpk.sekund.ui.theme.SekundTheme] provides a fresh one. */
val LocalFocusVisibility = staticCompositionLocalOf { FocusVisibility() }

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
 * The ring only shows once a remote or keyboard key has been pressed ([FocusVisibility]): something
 * has focus from startup (the shell's main panel), but there's no point showing it until then, and a
 * tap or click hides it again.
 *
 * @param shape the ring's shape; by default rounded like a card.
 * @param zoom false to keep the size (e.g. for wide rows, where zooming would overlap neighbours).
 */
fun Modifier.sekundFocusRing(shape: Shape? = null, zoom: Boolean = true): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    // InputMode.Keyboard = the last input came from keys (a D-pad counts); Touch = from a finger.
    val usingKeys = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val showRing = focused && usingKeys && LocalFocusVisibility.current.keysPressed
    val theme = Sekund.theme
    val ringShape = shape ?: RoundedCornerShape(theme.cardRadius)
    val targetScale = if (showRing && zoom) FOCUSED_SCALE else 1f
    val scale by animateFloatAsState(targetScale)

    var result = this
        .onFocusChanged { state -> focused = state.isFocused }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    if (showRing) {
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
 *
 * It also notes whether keys or a pointer were used last, so the focus ring only shows after a key
 * press ([FocusVisibility]).
 */
fun Modifier.sekundArrowKeys(): Modifier = composed {
    val focusManager = LocalFocusManager.current
    val visibility = LocalFocusVisibility.current
    // Hide the ring once no key has been pressed for a while. Restarts on every key press.
    val hideAfter = visibility.hideAfterMs
    if (hideAfter != null) {
        LaunchedEffect(visibility, visibility.lastKeyPress) {
            delay(hideAfter)
            visibility.keysPressed = false
        }
    }
    this
        .onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val wasHidden = !visibility.keysPressed
            visibility.keysPressed = true
            visibility.lastKeyPress += 1
            // While the ring was hidden, an arrow or OK only brings it back, so you see where focus
            // is before anything moves or is pressed. Other keys (Back, Menu...) work as usual.
            wasHidden && (focusDirectionFor(event.key) != null || isOk(event.key))
        }
        .pointerInput(visibility) {
            awaitEachGesture {
                // Initial pass and not consumed: taps and clicks still work as before.
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                visibility.keysPressed = false
            }
        }
        .onKeyEvent { event ->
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
 * Makes a text box (e.g. an `OutlinedTextField`) friendly to a TV remote. Put it first in the text
 * box's `modifier`.
 *
 * Without it, moving focus onto a text box opens the on-screen keyboard straight away, which
 * covers the screen and takes over the D-pad, and Up/Down then move the cursor instead of focus:
 * you can't get past the box. With it, while keys are in use (InputMode.Keyboard):
 *
 * - the box is a single focus stop with the focus ring; nothing opens yet;
 * - OK/Enter (or a click) starts editing: the box really takes focus, so the keyboard opens;
 * - Up/Down while editing leave the box (Left/Right still move the cursor);
 * - as soon as the box loses focus it goes back to being a single stop.
 *
 * With touch it does nothing: tapping the box edits it, as usual.
 */
fun Modifier.sekundTextField(): Modifier = composed {
    val usingKeys = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    var editing by remember { mutableStateOf(false) }
    val fieldFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    // Once editing starts, hand focus to the text box itself (≈ input.focus() in the browser).
    LaunchedEffect(editing) {
        if (editing) requestFocusWhenReady(listOf(fieldFocus))
    }

    if (!usingKeys) {
        this
    } else {
        this
            .sekundFocusRing(shape = RoundedCornerShape(Sekund.theme.cardRadius / 2), zoom = false)
            // A click with a mouse also starts editing. Initial pass: see the press before the
            // text box (which can't take focus yet) uses it.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    editing = true
                }
            }
            .onPreviewKeyEvent { event -> textFieldKey(event, editing, focusManager, startEditing = { editing = true }) }
            // The single focus stop, while not editing.
            .focusable(enabled = !editing)
            // The text box inside can only take focus while editing...
            .focusProperties { canFocus = editing }
            .focusRequester(fieldFocus)
            // ...and stops editing when it loses focus.
            .onFocusChanged { state -> if (!state.hasFocus) editing = false }
    }
}

/**
 * The keys a [sekundTextField] cares about.
 *
 * @return true if the key was used.
 */
private fun textFieldKey(
    event: KeyEvent,
    editing: Boolean,
    focusManager: FocusManager,
    startEditing: () -> Unit,
): Boolean {
    if (event.type != KeyEventType.KeyDown) {
        // Swallow the release of an OK that started editing, so it doesn't reach the text box.
        return !editing && isOk(event.key)
    }
    if (!editing) {
        if (isOk(event.key)) {
            startEditing()
            return true
        }
        return false
    }
    // While editing, Up/Down leave the box.
    return when (event.key) {
        Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
        Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
        else -> false
    }
}

private fun isOk(key: Key): Boolean {
    return key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter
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
 * @param direction which child gets focus when a requester is on a group (e.g. a `focusGroup()`
 *   column). The default, [FocusDirection.Enter], looks rightwards from the group's top-left corner,
 *   which can pick a full-width row before an indented control above it; [FocusDirection.Down]
 *   picks the top-most child.
 * @return true if one of them got focus.
 */
suspend fun requestFocusWhenReady(
    requesters: List<FocusRequester>,
    direction: FocusDirection = FocusDirection.Enter,
): Boolean {
    repeat(FOCUS_ATTEMPTS) {
        // Wait for the next frame (≈ requestAnimationFrame) first. Things composed during layout
        // (inside BoxWithConstraints, say) aren't attached before then, and asking a requester that
        // isn't attached yet logs a "FocusRequester is not initialized" warning.
        withFrameNanos { }
        for (requester in requesters) {
            if (requestFocusSafely(requester, direction)) return true
        }
    }
    return false
}

/**
 * Asks [requester] for focus once, ignoring the case where it isn't attached to anything (yet),
 * which Compose reports by throwing.
 *
 * @return true if something got focus.
 */
private fun requestFocusSafely(requester: FocusRequester, direction: FocusDirection): Boolean {
    return try {
        requester.requestFocus(direction)
    } catch (notAttached: IllegalStateException) {
        false
    }
}
