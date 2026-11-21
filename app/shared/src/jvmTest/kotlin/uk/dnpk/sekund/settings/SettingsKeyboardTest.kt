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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import uk.dnpk.sekund.ui.components.sekundTextField
import uk.dnpk.sekund.ui.theme.SekundTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import uk.dnpk.sekund.ui.components.FocusVisibility
import kotlin.test.assertTrue
import kotlin.test.assertFalse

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

    @Test
    fun theFirstKeyOnlyShowsTheFocusRingAndItHidesAgainWhenIdle() = runComposeUiTest {
        val back = DirectNavigationEventInput()
        // The app's own behaviour: hidden at start, hidden again 10 s after the last key.
        val visibility = FocusVisibility(hideAfterMs = 10_000L)
        setContent { TestPage(back, onBack = {}, focusVisibility = visibility) }
        waitForIdle()
        onNodeWithText("24-hour clock").assertIsFocused()
        assertFalse(visibility.keysPressed)

        // The first Down only shows the ring; focus stays put.
        onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        onNodeWithText("24-hour clock").assertIsFocused()
        assertTrue(visibility.keysPressed)

        // Now it moves.
        onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        onNodeWithText("Config folder").assertIsFocused()

        // After 10 s without keys the ring hides, and the next Down only shows it again.
        mainClock.advanceTimeBy(11_000L)
        waitForIdle()
        assertFalse(visibility.keysPressed)
        onRoot().performKeyInput { pressKey(Key.DirectionUp) }
        onNodeWithText("Config folder").assertIsFocused()
    }

    @Test
    fun aTextBoxIsOneStopAndOkStartsTyping() = runComposeUiTest {
        val back = DirectNavigationEventInput()
        setContent { TestPage(back, onBack = {}, withTextBox = true) }

        // Down goes onto the text box (one stop), then past it, without getting stuck typing.
        onNodeWithText("24-hour clock").performKeyInput { pressKey(Key.DirectionDown) }
        onNodeWithText("Name").assertIsFocused()
        onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        onNodeWithText("Config folder").assertIsFocused()

        // Back up to it, OK starts editing (the box itself takes focus), Down leaves again.
        onNodeWithText("Config folder").performKeyInput { pressKey(Key.DirectionUp) }
        onRoot().performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        onNode(hasSetTextAction()).assertIsFocused()
        onNode(hasSetTextAction()).performKeyInput { pressKey(Key.DirectionDown) }
        onNodeWithText("Config folder").assertIsFocused()
    }

    @Test
    fun focusStartsOnChipsAboveAWideRowAndSkipsNoteRows() = runComposeUiTest {
        val back = DirectNavigationEventInput()
        setContent {
            TestScaffold(back) {
                SettingsPageScaffold(title = "Settings", onBack = {}) {
                    SettingsGroup(title = "General") {
                        // Like Settings → General: indented chips above a full-width switch row.
                        ChipsRow(title = "Orientation", options = listOf(PickOption("p", "Portrait"), PickOption("l", "Landscape")), selected = "p", onPick = {})
                        RowDivider()
                        SettingsSwitchRow(title = "24-hour clock", checked = false) {}
                        RowDivider()
                        SettingsRow(title = "Nothing here yet.", focusable = false)
                        RowDivider()
                        SettingsRow(title = "Config folder")
                    }
                }
            }
        }

        onNodeWithText("Portrait").assertIsFocused()
        onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        onNodeWithText("24-hour clock").assertIsFocused()
        // The note row is skipped.
        onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        onNodeWithText("Config folder").assertIsFocused()
    }

    @Test
    fun backFromASubPageFocusesTheRowYouCameFrom() = runComposeUiTest {
        val back = DirectNavigationEventInput()
        setContent {
            var page by remember { mutableStateOf<String?>(null) }
            TestScaffold(back) {
                val current = page
                SettingsPageScaffold(title = current ?: "Settings", onBack = { page = null }) {
                    if (current == null) {
                        SettingsGroup(title = null) {
                            for (name in listOf("First", "Second", "Third")) {
                                SettingsLinkRow(title = name, onClick = { page = name })
                            }
                        }
                    } else {
                        SettingsRow(title = "Inside $current")
                    }
                }
            }
        }

        onNodeWithText("First").assertIsFocused()
        onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        onNodeWithText("Third").assertIsFocused()
        onRoot().performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        onNodeWithText("Inside Third").assertIsFocused()

        back.backCompleted()
        waitForIdle()
        onNodeWithText("Third").assertIsFocused()
    }
}

/** The theme and a Back input around [content]. */
@Composable
private fun TestScaffold(backInput: DirectNavigationEventInput, content: @Composable () -> Unit) {
    val backOwner = rememberNavigationEventDispatcherOwner(parent = null)
    DisposableEffect(backOwner) {
        backOwner.navigationEventDispatcher.addInput(backInput)
        onDispose { backOwner.navigationEventDispatcher.removeInput(backInput) }
    }
    CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides backOwner) {
        SekundTheme(focusVisibility = remember { FocusVisibility.alwaysShown() }) { content() }
    }
}

@Composable
private fun TestPage(
    backInput: DirectNavigationEventInput,
    onBack: () -> Unit,
    withTextBox: Boolean = false,
    // Most tests want every key to act straight away, so the ring starts shown and never hides.
    focusVisibility: FocusVisibility = remember { FocusVisibility.alwaysShown() },
) {
    var on by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    val backOwner = rememberNavigationEventDispatcherOwner(parent = null)
    DisposableEffect(backOwner) {
        backOwner.navigationEventDispatcher.addInput(backInput)
        onDispose { backOwner.navigationEventDispatcher.removeInput(backInput) }
    }
    CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides backOwner) {
        SekundTheme(focusVisibility = focusVisibility) {
            SettingsPageScaffold(title = "Settings", onBack = onBack) {
                SettingsGroup(title = "General") {
                    SettingsSwitchRow(title = "24-hour clock", checked = on, subtitle = "24-hour clock: ${if (on) "on" else "off"}") { checked ->
                        on = checked
                    }
                    RowDivider()
                    if (withTextBox) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { typed -> name = typed },
                            label = { Text("Name") },
                            singleLine = true,
                            modifier = Modifier.sekundTextField(),
                        )
                    }
                    SettingsRow(title = "Config folder", subtitle = "/somewhere")
                }
            }
        }
    }
}
