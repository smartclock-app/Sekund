package uk.dnpk.sekund.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.protocol.config.DimDuring
import uk.dnpk.sekund.protocol.config.DisplayConfig
import uk.dnpk.sekund.runtime.AppGraph
import uk.dnpk.sekund.runtime.display.DisplayForm
import uk.dnpk.sekund.ui.components.SekundButton
import uk.dnpk.sekund.ui.components.SekundButtonStyle
import uk.dnpk.sekund.ui.theme.Sekund

/** The top bar title of [DisplayPage]. */
internal const val DISPLAY_PAGE_TITLE: String = "Night dimming and burn-in"

/**
 * Edits config.json's `display` (night dimming and pixel shift) with a generated form. Like the theme
 * pages, changes wait in a draft until "Save".
 */
@Composable
internal fun DisplayPage(
    graph: AppGraph,
    edit: ((AppConfig) -> AppConfig) -> Unit,
    onBack: () -> Unit,
) {
    val config by graph.config.config.collectAsState()
    val issues by graph.display.issues.collectAsState()
    var draft by remember { mutableStateOf(DisplayForm.formValue(config.display)) }

    SettingsGroup(title = DISPLAY_PAGE_TITLE) {
        FormPadding {
            SettingsForm(
                descriptor = DisplayForm.descriptor,
                value = draft,
                onChange = { changed -> draft = changed },
                choices = FormChoices(),
                issues = issues,
                pathPrefix = "",
            )
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(Sekund.theme.spacing), verticalAlignment = Alignment.CenterVertically) {
        SekundButton(
            text = "Save",
            onClick = {
                // The form's editors only produce values of the right kind, so this is never null in practice.
                val saved = DisplayForm.fromFormValue(draft)
                if (saved != null) edit { current -> current.copy(display = saved) }
                onBack()
            },
        )
        SekundButton(text = "Cancel", onClick = onBack, style = SekundButtonStyle.Tonal)
        Spacer(modifier = Modifier.weight(1f))
        SekundButton(
            text = "Reset to defaults",
            style = SekundButtonStyle.Text,
            onClick = {
                edit { current -> current.copy(display = DisplayConfig()) }
                onBack()
            },
        )
    }
}

/** One line about `display` for the Appearance link, e.g. "Dims to 30% · moves every 5 min". */
internal fun displaySummary(config: AppConfig): String {
    val display = config.display
    val dimming = when (display.dimDuring) {
        DimDuring.Never -> "Never dims"
        DimDuring.DarkHours -> "Dims to ${display.dimBrightness}% from ${config.theme.darkFrom} until ${config.theme.darkUntil}"
        DimDuring.OwnTimes -> "Dims to ${display.dimBrightness}% from ${display.dimFrom} until ${display.dimUntil}"
    }
    val shift = if (display.pixelShift) "moves every ${display.pixelShiftEvery} min" else "pixel shift off"
    return "$dimming · $shift"
}
