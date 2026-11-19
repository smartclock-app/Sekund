package uk.dnpk.sekund.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import uk.dnpk.sekund.ui.theme.SekundTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A settings page driven by key presses: focus starts on the first row, OK flips a switch row,
 * the back arrow is reachable, plain info rows can be focused (so a remote can scroll to them),
 * and Back does what the back arrow does.
 */
@OptIn(ExperimentalTestApi::class)
class SettingsKeyboardTest {
    @Test
    fun everyRowIsReachableAndBackLeavesThePage() = runComposeUiTest {
        val back = DirectNavigationEventInput()
        var backs = 0
        setContent { TestPage(back, onBack = { backs++ }) }

        // Focus starts on the first row, not the back arrow.
        onNodeWithText("24-hour clock").assertIsFocused()

        // OK flips the switch row.
        onNodeWithText("24-hour clock").performKeyInput { pressKey(Key.Enter) }
        onNodeWithText("24-hour clock: on").assertExists()

        // Down reaches the info row; Up twice reaches the back arrow.
        onNodeWithText("24-hour clock").performKeyInput { pressKey(Key.DirectionDown) }
        onNodeWithText("Config folder").assertIsFocused()
        onNodeWithText("Config folder").performKeyInput { pressKey(Key.DirectionUp) }
        onNodeWithText("24-hour clock").performKeyInput { pressKey(Key.DirectionUp) }
        onNodeWithContentDescription("Back").assertIsFocused()

        // OK on the arrow, and Back, both go back.
        onNodeWithContentDescription("Back").performKeyInput { pressKey(Key.Enter) }
        back.backCompleted()
        waitForIdle()
        assertEquals(2, backs)
    }
}

@Composable
private fun TestPage(backInput: DirectNavigationEventInput, onBack: () -> Unit) {
    var on by remember { mutableStateOf(false) }
    val backOwner = rememberNavigationEventDispatcherOwner(parent = null)
    DisposableEffect(backOwner) {
        backOwner.navigationEventDispatcher.addInput(backInput)
        onDispose { backOwner.navigationEventDispatcher.removeInput(backInput) }
    }
    CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides backOwner) {
        SekundTheme {
            SettingsPageScaffold(title = "Settings", onBack = onBack) {
                SettingsGroup(title = "General") {
                    SettingsSwitchRow(title = "24-hour clock", checked = on, subtitle = "24-hour clock: ${if (on) "on" else "off"}") { checked ->
                        on = checked
                    }
                    RowDivider()
                    SettingsRow(title = "Config folder", subtitle = "/somewhere")
                }
            }
        }
    }
}
