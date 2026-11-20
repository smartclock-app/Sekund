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
import kotlinx.io.IOException
import kotlinx.io.files.Path
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.protocol.plugin.Capability
import uk.dnpk.sekund.ui.theme.SekundTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Settings → About and diagnostics: the error reports switch (only in builds that can send reports; it
 * edits config.json) and the "Export diagnostics" button.
 */
@OptIn(ExperimentalTestApi::class)
class DiagnosticsSectionTest {
    private val zip = Path("/data/exports/sekund-diagnostics-1.zip")

    @Test
    fun theSwitchTurnsReportsOffInTheConfig() = runComposeUiTest {
        setContent {
            SekundTheme {
                var config by remember { mutableStateOf(AppConfig()) }
                Column {
                    DiagnosticsSection(config = config, reportsAvailable = true, edit = { change -> config = change(config) }, export = { zip })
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
                    DiagnosticsSection(config = AppConfig(), reportsAvailable = false, edit = {}, export = { zip })
                }
            }
        }

        onNodeWithText("This build doesn't send any.").assertExists()
    }

    @Test
    fun exportingShowsWhereTheZipWentAndRevealsIt() = runComposeUiTest {
        val revealed = mutableListOf<Path>()
        setContent {
            SekundTheme {
                Column {
                    DiagnosticsSection(config = AppConfig(), reportsAvailable = false, edit = {}, export = { zip }, revealFile = { file -> revealed.add(file) })
                }
            }
        }

        onNodeWithText("Export diagnostics").performClick()

        onNodeWithText("Saved to $zip").assertExists()
        onNodeWithText("adb pull", substring = true).assertDoesNotExist()
        assertEquals(listOf(zip), revealed)
    }

    @Test
    fun withoutAFileManagerItSaysHowToFetchTheZip() = runComposeUiTest {
        setContent {
            SekundTheme {
                Column {
                    DiagnosticsSection(config = AppConfig(), reportsAvailable = false, edit = {}, export = { zip })
                }
            }
        }

        onNodeWithText("Export diagnostics").performClick()

        onNodeWithText("From a computer: adb pull $zip").assertExists()
    }

    @Test
    fun aFailedExportSaysWhy() = runComposeUiTest {
        setContent {
            SekundTheme {
                Column {
                    DiagnosticsSection(config = AppConfig(), reportsAvailable = false, edit = {}, export = { throw IOException("Disk full") })
                }
            }
        }

        onNodeWithText("Export diagnostics").performClick()

        onNodeWithText("Couldn't export: Disk full").assertExists()
    }

    @Test
    fun capabilitiesAreListedInWords() {
        assertEquals("Screen on/off, kiosk mode", capabilitiesText(listOf(Capability.DisplayControl, Capability.Kiosk)))
        assertEquals("Nothing beyond the basics", capabilitiesText(emptyList()))
    }
}
