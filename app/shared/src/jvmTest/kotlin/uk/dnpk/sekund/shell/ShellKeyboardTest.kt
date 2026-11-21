package uk.dnpk.sekund.shell

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.protocol.config.InstanceConfig
import uk.dnpk.sekund.protocol.config.LayoutConfig
import uk.dnpk.sekund.protocol.plugin.PluginManifest
import uk.dnpk.sekund.runtime.instances.RunningInstance
import uk.dnpk.sekund.runtime.plugins.PluginRegistry
import uk.dnpk.sekund.sdk.clock.ClockFace
import uk.dnpk.sekund.sdk.plugin.Contribution
import uk.dnpk.sekund.sdk.plugin.ExtensionPoints
import uk.dnpk.sekund.sdk.plugin.PluginRegistrar
import uk.dnpk.sekund.sdk.plugin.SekundPlugin
import uk.dnpk.sekund.sdk.settings.NoSettings
import uk.dnpk.sekund.sdk.widget.Widget
import uk.dnpk.sekund.sdk.widget.WidgetLocation
import uk.dnpk.sekund.ui.theme.SekundTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import uk.dnpk.sekund.ui.components.FocusVisibility
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Column
import uk.dnpk.sekund.sdk.widget.widgetCardFocus

/**
 * Drives the shell with key presses, the way a TV remote (or a keyboard on the desktop/Pi) does:
 * focus starts on the first sidebar widget, the arrows move it, Menu or holding OK opens the menu,
 * and Back closes what's on top.
 *
 * These run on the desktop JVM with no window: `runComposeUiTest` draws off screen.
 */
@OptIn(ExperimentalTestApi::class)
class ShellKeyboardTest {
    @Test
    fun focusStartsOnTheFirstSidebarWidgetAndArrowsMoveIt() = runComposeUiTest {
        setContent { TestShell() }

        onNodeWithText("Widget A").assertIsFocused()
        onNodeWithText("Widget A").performKeyInput { pressKey(Key.DirectionDown) }
        onNodeWithText("Widget B").assertIsFocused()
        onNodeWithText("Widget B").performKeyInput { pressKey(Key.DirectionUp) }
        onNodeWithText("Widget A").assertIsFocused()
    }

    @Test
    fun aWidgetThatFocusesItsOwnCardsGetsAStopPerCard() = runComposeUiTest {
        setContent { TestShell(sidebar = listOf("a", "cards", "b")) }

        onNodeWithText("Widget A").assertIsFocused()
        onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        onNodeWithText("Card 1").assertIsFocused()
        onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        onNodeWithText("Card 2").assertIsFocused()
        onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        onNodeWithText("Widget B").assertIsFocused()
    }

    @Test
    fun okOpensTheExpandedViewAndBackClosesIt() = runComposeUiTest {
        val back = DirectNavigationEventInput()
        setContent { TestShell(backInput = back) }

        // Widget A has an expanded view; OK opens it with focus on its Back button.
        onNodeWithText("Widget A").performKeyInput { pressKey(Key.Enter) }
        onNodeWithText("Widget A expanded").assertExists()
        onNodeWithText("Back").assertIsFocused()

        back.backCompleted()
        waitForIdle()
        onNodeWithText("Widget A expanded").assertDoesNotExist()
        // Focus comes back to the shell.
        onNodeWithText("Widget A").assertIsFocused()
    }

    @Test
    fun menuKeyOpensTheMenuAndBackClosesIt() = runComposeUiTest {
        val back = DirectNavigationEventInput()
        val picked = mutableListOf<String>()
        setContent { TestShell(backInput = back, onPick = { label -> picked.add(label) }) }

        onNodeWithText("Widget A").performKeyInput { pressKey(Key.Menu) }
        // Focus goes to the first tile; Right moves to the next and OK picks it.
        onNodeWithText("Reload").assertIsFocused()
        onNodeWithText("Reload").performKeyInput { pressKey(Key.DirectionRight) }
        onNodeWithText("Settings").assertIsFocused()

        // Arrows can't leave the menu for the screen underneath.
        onNodeWithText("Settings").performKeyInput { pressKey(Key.DirectionUp) }
        onNodeWithText("Settings").assertIsFocused()

        back.backCompleted()
        waitForIdle()
        onNodeWithText("Reload").assertDoesNotExist()
        onNodeWithText("Widget A").assertIsFocused()

        // Open it again and pick Settings with OK.
        onNodeWithText("Widget A").performKeyInput { pressKey(Key.Menu) }
        onNodeWithText("Reload").performKeyInput { pressKey(Key.DirectionRight) }
        onNodeWithText("Settings").performKeyInput { pressKey(Key.Enter) }
        assertEquals(listOf("Settings"), picked)
        onNodeWithText("Reload").assertDoesNotExist()
    }

    @Test
    fun holdingOkOpensTheMenuWithoutClickingTheWidget() = runComposeUiTest {
        setContent { TestShell() }

        onNodeWithText("Widget A").performKeyInput {
            keyDown(Key.Enter)
            // Long enough for the key to repeat, as a held key does.
            advanceEventTime(1_000)
            keyUp(Key.Enter)
        }
        onNodeWithText("Reload").assertExists()
        // The release didn't also open Widget A's expanded view.
        onNodeWithText("Widget A expanded").assertDoesNotExist()
    }

    @Test
    fun okOnTheMainPanelOpensTheMenuWhenNoWidgetCanBeFocused() = runComposeUiTest {
        setContent { TestShell(sidebar = emptyList()) }

        onNodeWithText("12:00").performKeyInput { pressKey(Key.Enter) }
        onNodeWithText("Reload").assertIsFocused()
    }
}

/** A sidebar widget with two cards, each its own focus stop. */
private class CardsWidget : Widget {
    override val focusesOwnCards: Boolean = true

    @Composable
    override fun Content(location: WidgetLocation) {
        Column {
            Text("Card 1", modifier = Modifier.widgetCardFocus())
            Text("Card 2", modifier = Modifier.widgetCardFocus())
        }
    }
}

/** A sidebar widget that just shows [label]; it has an expanded view when [expandable]. */
private class LabelWidget(private val label: String, private val expandable: Boolean) : Widget {
    @Composable
    override fun Content(location: WidgetLocation) {
        Text(label)
    }

    override val hasExpandedView: Boolean
        get() = expandable

    @Composable
    override fun ExpandedContent() {
        Text("$label expanded")
    }
}

/** Registers the "label" widget type, so the shell lets it into the sidebar. */
private object LabelPlugin : SekundPlugin {
    override val manifest = PluginManifest(id = "test", name = "Test", version = "1.0.0")

    override fun register(registrar: PluginRegistrar) {
        registrar.contribute(
            Contribution(
                point = ExtensionPoints.Widgets,
                type = "label",
                name = "Label",
                settings = NoSettings,
                widgetLocations = setOf(WidgetLocation.Sidebar),
                create = { LabelWidget("unused", expandable = false) },
            ),
        )
    }
}

private object TestClockFace : ClockFace {
    @Composable
    override fun Content() {
        Text("12:00")
    }
}

/**
 * The shell with two sidebar widgets (A has an expanded view, B doesn't) and a three-item menu,
 * inside the theme and a back-event source the test controls.
 */
@Composable
private fun TestShell(
    backInput: DirectNavigationEventInput = DirectNavigationEventInput(),
    sidebar: List<String> = listOf("a", "b"),
    onPick: (String) -> Unit = {},
) {
    val scope = remember { CoroutineScope(Job()) }
    val widgets = mapOf(
        "a" to LabelWidget("Widget A", expandable = true),
        "b" to LabelWidget("Widget B", expandable = false),
        "cards" to CardsWidget(),
    )
    val instances = widgets.mapValues { (id, widget) ->
        RunningInstance.Ready(
            config = InstanceConfig(id = id, type = "label"),
            point = ExtensionPoints.Widgets,
            value = widget,
            issues = emptyList(),
            scope = scope,
            contribution = null,
        )
    }
    val state = ShellState(
        config = AppConfig(layout = LayoutConfig(sidebar = sidebar)),
        instances = instances,
        alerts = emptyMap(),
        configProblem = null,
        registry = PluginRegistry(listOf(LabelPlugin)),
    )
    val menu = listOf("Reload", "Settings", "Accounts").map { label -> MenuItem(label) { onPick(label) } }

    // On a real window the platform supplies this (Esc on desktop, Back on Android); here the test does.
    val backOwner = rememberNavigationEventDispatcherOwner(parent = null)
    DisposableEffect(backOwner) {
        backOwner.navigationEventDispatcher.addInput(backInput)
        onDispose { backOwner.navigationEventDispatcher.removeInput(backInput) }
    }
    CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides backOwner) {
        SekundTheme(focusVisibility = remember { FocusVisibility.alwaysShown() }) {
            Shell(state = state, fallbackClockFace = TestClockFace, menuItems = { menu }, onInstallUpdate = {})
        }
    }
}
