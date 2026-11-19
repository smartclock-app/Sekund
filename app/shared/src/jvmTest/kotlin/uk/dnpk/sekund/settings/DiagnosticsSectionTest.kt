package uk.dnpk.sekund.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.ui.theme.SekundTheme
import kotlin.test.Test

/** The error reports switch: shown only in builds that can send reports, and it edits config.json. */
@OptIn(ExperimentalTestApi::class)
class DiagnosticsSectionTest {
    @Test
    fun theSwitchTurnsReportsOffInTheConfig() = runComposeUiTest {
        setContent {
            SekundTheme {
                var config by remember { mutableStateOf(AppConfig()) }
                Column {
                    DiagnosticsSection(config = config, reportsAvailable = true, edit = { change -> config = change(config) })
                    // The switch only displays its state, so show what the config says.
                    Text("sendErrorReports: ${config.diagnostics.sendErrorReports}")
                }
            }
        }

        onNodeWithText("sendErrorReports: true").assertExists()
        onNodeWithText("Send error reports").performClick()
        onNodeWithText("sendErrorReports: false").assertExists()
    }

    @Test
    fun aBuildWithoutSentrySaysSo() = runComposeUiTest {
        setContent {
            SekundTheme {
                Column {
                    DiagnosticsSection(config = AppConfig(), reportsAvailable = false, edit = {})
                }
            }
        }

        onNodeWithText("This build doesn't send any.").assertExists()
    }
}
