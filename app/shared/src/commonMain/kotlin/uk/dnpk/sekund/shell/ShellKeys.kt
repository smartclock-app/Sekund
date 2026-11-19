package uk.dnpk.sekund.shell

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

/**
 * The shell's own remote/keyboard shortcuts, on top of what Compose does by itself (arrows move
 * focus, OK/Enter clicks the focused thing):
 *
 * - **Menu** (the ≡ key on a remote, the context-menu key on a PC keyboard) opens the long-press
 *   menu, or closes it if it's open.
 * - **Holding OK/Enter** opens the menu too, like long-pressing the screen. "Holding" means held
 *   long enough for the key to start repeating (about half a second), which needs no clock.
 *
 * Back is not here: it's handled by SekundBackHandler in whatever is open, because Back on
 * Android doesn't always arrive as a key event.
 *
 * Plain class (not Compose state): it only remembers where a key press is up to.
 *
 * @param isMenuOpen whether the menu is showing right now.
 * @param setMenuOpen opens (true) or closes (false) the menu.
 */
class ShellKeys(
    private val isMenuOpen: () -> Boolean,
    private val setMenuOpen: (Boolean) -> Unit,
) {
    /** True between OK going down and coming back up. */
    private var okIsDown = false

    /** True once this OK press has opened the menu, so its release mustn't also click something. */
    private var okOpenedMenu = false

    /**
     * Looks at a key event before the focused element gets it (use it in `onPreviewKeyEvent`).
     *
     * @return true if the shell used the event, so nothing else should.
     */
    fun handle(event: KeyEvent): Boolean {
        if (event.key == Key.Menu) {
            // Act on release, so holding the key doesn't flap the menu open and shut.
            if (event.type == KeyEventType.KeyUp) setMenuOpen(!isMenuOpen())
            return true
        }
        if (isOkKey(event)) {
            return handleOk(event)
        }
        return false
    }

    private fun handleOk(event: KeyEvent): Boolean {
        if (event.type == KeyEventType.KeyDown) {
            if (!okIsDown) {
                // The first "down": a normal press so far. Let the focused element see it.
                okIsDown = true
                okOpenedMenu = false
                return false
            }
            // Another "down" without an "up" in between: the key is repeating, i.e. being held.
            if (!okOpenedMenu && !isMenuOpen()) {
                okOpenedMenu = true
                setMenuOpen(true)
            }
            // Repeats never reach the focused element, so it can't click over and over.
            return true
        }
        if (event.type == KeyEventType.KeyUp) {
            val consumed = okOpenedMenu
            okIsDown = false
            okOpenedMenu = false
            // After a hold, swallow the release: it would otherwise press the menu's first tile.
            return consumed
        }
        return false
    }
}

/** OK on a remote, or Enter on a keyboard. */
internal fun isOkKey(event: KeyEvent): Boolean {
    val key = event.key
    return key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter
}

/** OK/Enter being let go: the moment a key "click" happens. */
internal fun isOkRelease(event: KeyEvent): Boolean {
    return isOkKey(event) && event.type == KeyEventType.KeyUp
}
