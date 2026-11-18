package uk.dnpk.sekund.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.runtime.AppGraph
import uk.dnpk.sekund.runtime.theme.ThemeEdits
import uk.dnpk.sekund.runtime.theme.ThemePart
import uk.dnpk.sekund.ui.components.MessageCard
import uk.dnpk.sekund.ui.components.MessageKind
import uk.dnpk.sekund.ui.components.SekundButton
import uk.dnpk.sekund.ui.components.SekundButtonStyle
import uk.dnpk.sekund.ui.theme.Sekund

/** The top bar title of [part]'s page. */
internal fun titleOf(part: ThemePart): String = when (part) {
    ThemePart.General -> "Dark mode schedule"
    ThemePart.Light -> "Light mode colours"
    ThemePart.Dark -> "Dark mode colours"
    ThemePart.Shared -> "Sizes and text"
}

/**
 * Edits one part of the theme with a form generated from the theme descriptor (the same editors as
 * plugin settings). Changes are kept in a draft until "Save", so half-typed colours don't flash on
 * screen. Only values that differ from the defaults are written to config.json (see ThemeEdits).
 */
@Composable
internal fun ThemePartPage(
    graph: AppGraph,
    part: ThemePart,
    edit: ((AppConfig) -> AppConfig) -> Unit,
    onBack: () -> Unit,
) {
    val config by graph.config.config.collectAsState()
    val allIssues by graph.theme.issues.collectAsState()
    // Includes the installed plugins' tokens (e.g. the calendar's "today" colour).
    val descriptor = remember { graph.theme.descriptor() }
    val partDescriptor = ThemeEdits.descriptorOf(descriptor, part)
    var draft by remember(part) { mutableStateOf(ThemeEdits.formValue(config.theme, descriptor, part)) }

    val issues = issuesIn(allIssues, part)
    val prefix = ThemeEdits.issuePrefixOf(part)
    val fieldPaths = partDescriptor.fields.map { field -> if (prefix.isEmpty()) field.key else "$prefix.${field.key}" }.toSet()
    // Problems the form can't show next to a field (e.g. an unknown token name).
    val otherIssues = issues.filter { issue -> issue.path !in fieldPaths }
    if (otherIssues.isNotEmpty()) {
        MessageCard(
            title = "config.json has a problem here",
            message = otherIssues.joinToString("\n") { issue -> "${issue.path}: ${issue.message}" },
            kind = MessageKind.Warning,
        )
    }

    if (part == ThemePart.Light || part == ThemePart.Dark) {
        Text(
            "Colours you leave at their defaults follow future updates to Sekund's palette.",
            style = Sekund.type.caption,
            color = Sekund.theme.colors.onBackground,
        )
    }

    SettingsGroup(title = titleOf(part)) {
        FormPadding {
            SettingsForm(
                descriptor = partDescriptor,
                value = draft,
                onChange = { changed -> draft = changed },
                choices = FormChoices(),
                issues = issues,
                pathPrefix = prefix,
            )
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(Sekund.theme.spacing), verticalAlignment = Alignment.CenterVertically) {
        SekundButton(
            text = "Save",
            onClick = {
                val saved = draft
                edit { current -> current.copy(theme = ThemeEdits.withFormValue(current.theme, descriptor, part, saved)) }
                onBack()
            },
        )
        SekundButton(text = "Cancel", onClick = onBack, style = SekundButtonStyle.Tonal)
        Spacer(modifier = Modifier.weight(1f))
        SekundButton(
            text = "Reset to defaults",
            style = SekundButtonStyle.Text,
            onClick = {
                edit { current -> current.copy(theme = ThemeEdits.reset(current.theme, descriptor, part)) }
                onBack()
            },
        )
    }
}
