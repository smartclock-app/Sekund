package uk.dnpk.sekund.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.serialization.json.JsonObject
import uk.dnpk.sekund.runtime.AppGraph
import uk.dnpk.sekund.runtime.auth.ConnectedAccount
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.runtime.config.ConfigEdits
import uk.dnpk.sekund.runtime.instances.RunningInstance
import uk.dnpk.sekund.runtime.plugins.PluginRegistry
import uk.dnpk.sekund.ui.components.ErrorCard
import uk.dnpk.sekund.ui.components.SekundButton
import uk.dnpk.sekund.ui.components.SekundButtonStyle
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * Edits one instance's settings with a form generated from its plugin's settings descriptor.
 *
 * Changes are kept in a draft until "Save", because saving recreates the instance (and so reloads its
 * data). The refresh interval is a core setting every instance has.
 */
@Composable
internal fun InstanceEditor(
    graph: AppGraph,
    instanceId: String,
    edit: ((AppConfig) -> AppConfig) -> Unit,
    onBack: () -> Unit,
) {
    val config by graph.config.config.collectAsState()
    val instances by graph.instances.instances.collectAsState()
    val accounts by graph.auth.accounts.collectAsState()
    val colors = Sekund.theme.colors

    val saved = config.instances.firstOrNull { instance -> instance.id == instanceId }
    if (saved == null) {
        Text("'$instanceId' no longer exists.", style = Sekund.type.body, color = colors.onBackground)
        SekundButton(text = "Back", onClick = onBack, style = SekundButtonStyle.Tonal)
        return
    }

    val contribution = graph.registry.contribution(saved.type)
    // Start from the saved settings, with defaults filled in for anything missing, so every field shows a value.
    val defaults = contribution?.settings?.defaults() ?: JsonObject(emptyMap())
    var draft by remember(instanceId) { mutableStateOf(JsonObject(defaults + saved.settings)) }
    var interval by remember(instanceId) { mutableStateOf(saved.refreshInterval ?: "") }
    var confirmDelete by remember(instanceId) { mutableStateOf(false) }

    // The top bar shows the instance id; this says what kind of thing it is.
    Text(contribution?.name ?: saved.type, style = Sekund.type.body, color = colors.onBackground.copy(alpha = 0.7f))

    val running = instances[instanceId]
    if (running is RunningInstance.Failed) {
        ErrorCard(title = "Not running", message = running.reason)
    }

    SettingsGroup(title = "Settings") {
        FormPadding {
            if (contribution == null) {
                Text("No installed plugin provides '${saved.type}', so its settings can't be shown.", color = colors.warning)
            } else {
                SettingsForm(
                    descriptor = contribution.settings.describe(),
                    value = draft,
                    onChange = { changed -> draft = changed },
                    choices = formChoices(accounts, instances, graph.registry),
                    issues = if (running is RunningInstance.Ready) running.issues else emptyList(),
                )
            }
        }
    }

    val intervalProblem = if (interval.isBlank()) null else durationProblem(interval, min = null)
    SettingsGroup(title = "Updates") {
        FormPadding {
            OutlinedTextField(
                value = interval,
                onValueChange = { text -> interval = text },
                label = { Text("Refresh every") },
                placeholder = { Text("Plugin default") },
                isError = intervalProblem != null,
                supportingText = { Text(intervalProblem ?: "Leave empty for the plugin's default, e.g. 30m") },
                singleLine = true,
                shape = fieldShape,
                colors = sekundFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(Sekund.theme.spacing), verticalAlignment = Alignment.CenterVertically) {
        SekundButton(
            text = "Save",
            enabled = intervalProblem == null,
            onClick = {
                val newInterval = if (interval.isBlank()) null else interval.trim()
                edit { current -> ConfigEdits.setSettings(current, instanceId, draft, newInterval) }
                onBack()
            },
        )
        SekundButton(text = "Cancel", onClick = onBack, style = SekundButtonStyle.Tonal)
        Spacer(modifier = Modifier.weight(1f))
        if (confirmDelete) {
            SekundButton(
                text = "Really delete",
                style = SekundButtonStyle.Tonal,
                onClick = {
                    edit { current -> ConfigEdits.removeInstance(current, instanceId) }
                    onBack()
                },
            )
        } else {
            SekundButton(text = "Delete", onClick = { confirmDelete = true }, style = SekundButtonStyle.Text)
        }
    }
}

/** Padding around a form inside a [SettingsGroup], whose card has none of its own. */
@Composable
private fun FormPadding(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().padding(Sekund.theme.cardPadding)) { content() }
}

/** What the form's account and instance pickers can choose from. */
internal fun formChoices(
    accounts: List<ConnectedAccount>,
    instances: Map<String, RunningInstance>,
    registry: PluginRegistry,
): FormChoices {
    val accountsByProvider = mutableMapOf<String, MutableList<PickOption>>()
    for (account in accounts) {
        accountsByProvider.getOrPut(account.provider) { mutableListOf() }.add(PickOption(account.id, account.label))
    }

    val instancesByPoint = mutableMapOf<String, MutableList<PickOption>>()
    for (instance in instances.values) {
        val point = registry.contribution(instance.config.type)?.point ?: continue
        instancesByPoint.getOrPut(point.id) { mutableListOf() }.add(PickOption(instance.id, instance.id))
    }
    return FormChoices(accountsByProvider, instancesByPoint)
}
