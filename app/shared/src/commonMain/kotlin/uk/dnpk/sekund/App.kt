package uk.dnpk.sekund

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import uk.dnpk.sekund.accounts.AccountsScreen
import uk.dnpk.sekund.plugins.clock.DigitalClockFace
import uk.dnpk.sekund.runtime.AppGraph
import uk.dnpk.sekund.settings.SettingsScreen
import uk.dnpk.sekund.shell.MenuItem
import uk.dnpk.sekund.shell.OverlayLayer
import uk.dnpk.sekund.shell.Shell
import uk.dnpk.sekund.shell.ShellState
import uk.dnpk.sekund.ui.theme.SekundTheme

/**
 * The root of the UI, shown by both the Android and Desktop apps.
 *
 * It reads the app's state from [graph] (each `collectAsState()` redraws the UI when that state changes)
 * and hands it to the [Shell], which does the actual layout.
 *
 * @param onQuit closes the app. Null on platforms where an app shouldn't quit itself (Android).
 * @param setWindowBrightness sets the screen's brightness for night dimming (0.05–1.0, or null to give it
 *   back to the system). Android passes one; without it, dimming darkens the picture instead.
 */
@Composable
fun App(
    graph: AppGraph,
    onQuit: (() -> Unit)? = null,
    setWindowBrightness: ((Float?) -> Unit)? = null,
) {
    val config by graph.config.config.collectAsState()
    val instances by graph.instances.instances.collectAsState()
    val alerts by graph.alerts.alerts.collectAsState()
    val overlays by graph.overlays.entries.collectAsState()
    val update by graph.updater.status.collectAsState()
    val configProblem by graph.config.loadProblem.collectAsState()
    val authProblems by graph.authProblems.collectAsState()
    val isOnline by graph.isOnline.collectAsState()
    // Light or dark, plus any token changes from config.json; switches live (e.g. at the Auto times).
    val themeTokens by graph.theme.tokens.collectAsState()
    // Night dimming and burn-in pixel shift (config.json's `display`); both change at most once a minute.
    val brightness by graph.display.brightness.collectAsState()
    val pixelShift by graph.display.pixelShift.collectAsState()
    var accountsOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }

    // Shown if the configured clock face is missing or broken, so the main square is never empty.
    val fallbackClockFace = remember(graph) { DigitalClockFace(graph.time) }

    val state = ShellState(
        config = config,
        instances = instances,
        alerts = alerts,
        configProblem = configProblem,
        registry = graph.registry,
        update = update,
        isOnline = isOnline,
    )

    if (setWindowBrightness != null) {
        LaunchedEffect(brightness) { setWindowBrightness(brightness) }
    }

    SekundTheme(tokens = themeTokens) {
        // Everything moves together when pixel shift is on, so no pixel shows the same thing all day.
        Box(modifier = Modifier.fillMaxSize().offset(x = pixelShift.x.dp, y = pixelShift.y.dp)) {
            Shell(
                state = state,
                fallbackClockFace = fallbackClockFace,
                menuItems = {
                    menuItems(
                        graph = graph,
                        openSettings = { settingsOpen = true },
                        openAccounts = { accountsOpen = true },
                        onQuit = onQuit,
                    )
                },
                onInstallUpdate = { graph.updater.installNow() },
                // While one of these covers the shell, the shell leaves D-pad focus alone.
                isCovered = settingsOpen || accountsOpen || overlays.isNotEmpty(),
            )
            if (settingsOpen) {
                SettingsScreen(graph = graph, onClose = { settingsOpen = false })
            }
            if (accountsOpen) {
                AccountsScreen(
                    auth = graph.auth,
                    alerts = graph.alerts,
                    serverSignIns = graph.serverSignIns,
                    authCodes = graph.authCodeSignIns,
                    deviceId = graph.api.identity.id,
                    problems = authProblems,
                    onClose = { accountsOpen = false },
                )
            }
            // Last, so it covers everything: overlays are interruptions such as a doorbell camera.
            OverlayLayer(entries = overlays, onDismiss = { owner -> graph.overlays.dismiss(owner) })
        }
        // Without control of the screen's brightness, darken the picture instead (desktop).
        val dimTo = brightness
        if (setWindowBrightness == null && dimTo != null) NightDimLayer(brightness = dimTo)
    }
}

/** A see-through black layer over everything, so the picture looks [brightness] (0.05–1.0) as bright. Taps pass through. */
@Composable
private fun NightDimLayer(brightness: Float) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 1f - brightness)))
}

/**
 * The long-press menu's buttons. Platform buttons (browser, display, kiosk) only appear where
 * the platform provides them (see PlatformServices).
 */
private fun menuItems(
    graph: AppGraph,
    openSettings: () -> Unit,
    openAccounts: () -> Unit,
    onQuit: (() -> Unit)?,
): List<MenuItem> {
    val services = graph.services
    val items = mutableListOf(
        MenuItem("Reload") { graph.instances.reloadAll() },
        MenuItem("Settings", openSettings),
        MenuItem("Accounts", openAccounts),
    )
    val openBrowser = services.openBrowser
    if (openBrowser != null) items.add(MenuItem("Browser", openBrowser))
    val openSystemSettings = services.openSystemSettings
    if (openSystemSettings != null) items.add(MenuItem("System settings", openSystemSettings))
    val display = services.display
    if (display != null && !display.isReady()) {
        items.add(MenuItem("Enable display control") { display.requestSetup() })
    }
    val kiosk = services.kiosk
    if (kiosk != null) {
        if (kiosk.isLocked()) {
            items.add(MenuItem("Exit kiosk") { kiosk.exit() })
        } else {
            items.add(MenuItem("Enter kiosk") { kiosk.enter() })
        }
    }
    if (onQuit != null) items.add(MenuItem("Quit", onQuit))
    return items
}
