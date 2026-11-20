package uk.dnpk.sekund.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.io.files.Path
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.ui.components.SekundButton
import uk.dnpk.sekund.ui.components.SekundButtonStyle
import uk.dnpk.sekund.ui.theme.Sekund

/** Where the "Export diagnostics" button is up to. */
private sealed class ExportState {
    data object Idle : ExportState()

    data object Exporting : ExportState()

    data class Done(val file: Path) : ExportState()

    data class Failed(val reason: String) : ExportState()
}

/**
 * Error reports to the developer and the diagnostics zip (docs/diagnostics.md).
 *
 * The error reports switch only means something in builds with a Sentry project (release builds); other
 * builds say that they never send anything. "Export diagnostics" writes a zip of the config, definitions
 * and logs (never secrets) and shows where; on desktop it's also shown in the file manager.
 *
 * @param reportsAvailable whether this build has a Sentry project (`AppGraph.errorReporting.isAvailable`).
 * @param export writes the zip and returns where (`AppGraph.diagnostics.export`).
 * @param revealFile shows the zip in the file manager (`PlatformServices.revealFile`); null where there's none.
 */
@Composable
internal fun DiagnosticsSection(
    config: AppConfig,
    reportsAvailable: Boolean,
    edit: ((AppConfig) -> AppConfig) -> Unit,
    export: suspend () -> Path,
    revealFile: ((Path) -> Unit)? = null,
) {
    var state by remember { mutableStateOf<ExportState>(ExportState.Idle) }
    val scope = rememberCoroutineScope()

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
        RowDivider()
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Sekund.theme.cardPadding, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "A zip of config.json, the widget and auth provider definitions, the logs and device details, to send " +
                    "with a problem report. Accounts, passwords and keys are never included.",
                style = Sekund.type.caption,
                color = Sekund.theme.colors.onCardMuted,
            )
            SekundButton(
                text = if (state == ExportState.Exporting) "Exporting…" else "Export diagnostics",
                style = SekundButtonStyle.Tonal,
                enabled = state != ExportState.Exporting,
                onClick = {
                    state = ExportState.Exporting
                    scope.launch {
                        state = try {
                            val file = export()
                            revealFile?.invoke(file)
                            ExportState.Done(file)
                        } catch (error: IOException) {
                            ExportState.Failed(error.message ?: "The file couldn't be written")
                        }
                    }
                },
            )
            ExportResult(state, canReveal = revealFile != null)
        }
    }
}

/** Where the zip went (and how to fetch it from an Android device), or why it couldn't be written. */
@Composable
private fun ExportResult(state: ExportState, canReveal: Boolean) {
    val colors = Sekund.theme.colors
    when (state) {
        is ExportState.Done -> {
            Text("Saved to ${state.file}", style = Sekund.type.caption, color = colors.onCard)
            if (!canReveal) {
                Text("From a computer: adb pull ${state.file}", style = Sekund.type.caption, color = colors.onCardMuted)
            }
        }
        is ExportState.Failed -> Text("Couldn't export: ${state.reason}", style = Sekund.type.caption, color = colors.error)
        ExportState.Idle, ExportState.Exporting -> {}
    }
}
