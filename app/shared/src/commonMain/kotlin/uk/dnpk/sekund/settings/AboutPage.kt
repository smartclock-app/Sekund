package uk.dnpk.sekund.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.protocol.plugin.Capability
import uk.dnpk.sekund.runtime.AppGraph

/**
 * Settings → About and diagnostics: which version this is, what the device can do, where its files
 * are, error reports and the diagnostics zip (docs/diagnostics.md).
 */
@Composable
internal fun AboutPage(graph: AppGraph, edit: ((AppConfig) -> AppConfig) -> Unit) {
    val config by graph.config.config.collectAsState()
    val reportsAvailable by graph.errorReporting.isAvailable.collectAsState()
    val platform = graph.api.platform
    val paths = graph.paths

    SettingsGroup(title = "Sekund") {
        SettingsRow(title = "Version", subtitle = platform.appVersion)
        RowDivider()
        SettingsRow(title = "Platform", subtitle = platform.name)
        RowDivider()
        SettingsRow(title = "Can", subtitle = capabilitiesText(platform.capabilities))
    }

    SettingsGroup(title = "Folders", footer = "config.json and the widget and auth provider definitions are in the config folder.") {
        SettingsRow(title = "Config", subtitle = paths.configDir.toString())
        RowDivider()
        SettingsRow(title = "Data", subtitle = paths.dataDir.toString())
        RowDivider()
        SettingsRow(title = "Cache", subtitle = paths.cacheDir.toString())
        RowDivider()
        SettingsRow(title = "Logs", subtitle = paths.logDir.toString())
    }

    DiagnosticsSection(
        config = config,
        reportsAvailable = reportsAvailable,
        edit = edit,
        export = { graph.diagnostics.export() },
        revealFile = graph.services.revealFile,
    )
}

/** What the device can do, in words, e.g. "Screen on/off, kiosk mode". */
internal fun capabilitiesText(capabilities: List<Capability>): String {
    if (capabilities.isEmpty()) return "Nothing beyond the basics"
    val words = capabilities.map { capability ->
        when (capability) {
            Capability.DisplayControl -> "screen on/off"
            Capability.Kiosk -> "kiosk mode"
            Capability.SelfUpdate -> "self-update"
            Capability.OpenBrowser -> "open a browser"
            Capability.VideoPlayback -> "video playback"
        }
    }
    return words.joinToString(", ").replaceFirstChar { first -> first.uppercase() }
}
