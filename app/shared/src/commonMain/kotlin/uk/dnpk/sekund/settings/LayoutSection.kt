package uk.dnpk.sekund.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.runtime.config.ConfigEdits
import uk.dnpk.sekund.runtime.instances.RunningInstance
import uk.dnpk.sekund.runtime.plugins.PluginRegistry
import uk.dnpk.sekund.sdk.plugin.ExtensionPoints
import uk.dnpk.sekund.sdk.widget.WidgetLocation
import uk.dnpk.sekund.ui.components.SekundButton
import uk.dnpk.sekund.ui.components.SekundButtonStyle
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * Which widgets appear in the main square and the sidebar, in order. Each placed widget can be moved
 * up, down or taken out; widgets that are allowed somewhere but not placed there are offered as chips.
 */
@Composable
internal fun LayoutSection(
    config: AppConfig,
    instances: Map<String, RunningInstance>,
    registry: PluginRegistry,
    edit: ((AppConfig) -> AppConfig) -> Unit,
) {
    for (location in WidgetLocation.entries) {
        LocationEditor(location, config, instances, registry, edit)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocationEditor(
    location: WidgetLocation,
    config: AppConfig,
    instances: Map<String, RunningInstance>,
    registry: PluginRegistry,
    edit: ((AppConfig) -> AppConfig) -> Unit,
) {
    val theme = Sekund.theme
    val placed = ConfigEdits.idsAt(config.layout, location)
    val placeable = instances.values.filter { instance ->
        val contribution = registry.contribution(instance.config.type)
        contribution != null &&
            contribution.point == ExtensionPoints.Widgets &&
            location in contribution.widgetLocations &&
            instance.id !in placed
    }

    SettingsGroup(title = "Layout: ${locationName(location)}") {
        if (placed.isEmpty()) SettingsRow(title = "Nothing here yet.", focusable = false)

        for ((index, instanceId) in placed.withIndex()) {
            if (index > 0) RowDivider()
            SettingsRow(title = instanceId) {
                Row {
                    SekundButton(
                        text = "Up",
                        style = SekundButtonStyle.Text,
                        enabled = index > 0,
                        onClick = { edit { current -> ConfigEdits.move(current, location, instanceId, -1) } },
                    )
                    SekundButton(
                        text = "Down",
                        style = SekundButtonStyle.Text,
                        enabled = index < placed.size - 1,
                        onClick = { edit { current -> ConfigEdits.move(current, location, instanceId, 1) } },
                    )
                    SekundButton(
                        text = "Remove",
                        style = SekundButtonStyle.Text,
                        onClick = { edit { current -> ConfigEdits.removeFromLayout(current, location, instanceId) } },
                    )
                }
            }
        }

        if (placeable.isNotEmpty()) {
            RowDivider()
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = theme.cardPadding, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Add to the ${locationName(location).lowercase()}", style = Sekund.type.caption, color = theme.colors.onCardMuted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (instance in placeable) {
                        SekundChip(
                            label = "+ ${instance.id}",
                            selected = false,
                            onClick = { edit { current -> ConfigEdits.addToLayout(current, location, instance.id) } },
                        )
                    }
                }
            }
        }
    }
}

internal fun locationName(location: WidgetLocation): String = when (location) {
    WidgetLocation.Main -> "Main square"
    WidgetLocation.Sidebar -> "Sidebar"
}
