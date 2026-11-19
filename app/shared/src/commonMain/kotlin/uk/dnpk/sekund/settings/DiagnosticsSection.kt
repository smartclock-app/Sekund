package uk.dnpk.sekund.settings

import androidx.compose.runtime.Composable
import uk.dnpk.sekund.protocol.config.AppConfig

/**
 * Error reports to the developer (docs/diagnostics.md). The switch only means something in builds with
 * a Sentry project (release builds); other builds say that they never send anything.
 *
 * @param reportsAvailable whether this build has a Sentry project (`AppGraph.errorReporting.isAvailable`).
 */
@Composable
internal fun DiagnosticsSection(
    config: AppConfig,
    reportsAvailable: Boolean,
    edit: ((AppConfig) -> AppConfig) -> Unit,
) {
    SettingsGroup(title = "Diagnostics") {
        if (reportsAvailable) {
            SettingsSwitchRow(
                title = "Send error reports",
                checked = config.diagnostics.sendErrorReports,
                subtitle = "Crashes and errors go to the developer. Your settings and accounts are never included.",
            ) { on ->
                edit { current -> current.copy(diagnostics = current.diagnostics.copy(sendErrorReports = on)) }
            }
        } else {
            SettingsRow(title = "Error reports", subtitle = "This build doesn't send any.")
        }
    }
}
