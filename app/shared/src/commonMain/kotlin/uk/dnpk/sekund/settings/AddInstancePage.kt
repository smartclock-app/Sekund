package uk.dnpk.sekund.settings

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import uk.dnpk.sekund.runtime.AppGraph
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.runtime.config.ConfigEdits
import uk.dnpk.sekund.protocol.config.InstanceConfig
import uk.dnpk.sekund.sdk.plugin.Contribution
import uk.dnpk.sekund.sdk.plugin.ExtensionPoints
import uk.dnpk.sekund.sdk.widget.WidgetLocation
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * Lists everything the installed plugins can provide, grouped by kind (widgets, clock faces, calendar
 * sources...). Picking one adds an instance with default settings and opens its editor.
 *
 * New widgets are placed in the sidebar if they're allowed there, otherwise in the main square.
 */
@Composable
internal fun AddInstancePage(
    graph: AppGraph,
    edit: ((AppConfig) -> AppConfig) -> Unit,
    onAdded: (instanceId: String) -> Unit,
) {
    val config by graph.config.config.collectAsState()
    val colors = Sekund.theme.colors
    val contributions = graph.registry.allContributions()

    // Group by extension point, keeping the order in which points first appear.
    val points = contributions.map { contribution -> contribution.point }.distinct()
    for (point in points) {
        SettingsGroup(title = point.name) {
            val ofThisPoint = contributions.filter { candidate -> candidate.point == point }
            for ((index, contribution) in ofThisPoint.withIndex()) {
                if (index > 0) RowDivider()
                val unavailable = graph.registry.unavailableReason(contribution.type, graph.auth.providers.value.keys)
                SettingsRow(
                    title = contribution.name,
                    // A reason it can't work yet matters more than the description, so it wins.
                    subtitle = unavailable ?: contribution.description,
                    subtitleColor = if (unavailable != null) colors.warning else null,
                    onClick = {
                        val id = ConfigEdits.newInstanceId(config, contribution.type)
                        val instance = InstanceConfig(id = id, type = contribution.type, settings = contribution.settings.defaults())
                        edit { current -> ConfigEdits.addInstance(current, instance, placementFor(contribution)) }
                        onAdded(id)
                    },
                ) {
                    Text("Add", style = Sekund.type.body, color = colors.accent)
                }
            }
        }
    }
}

/** Where a newly added contribution goes in the layout: widgets get placed, everything else doesn't. */
private fun placementFor(contribution: Contribution<*, *>): WidgetLocation? {
    if (contribution.point != ExtensionPoints.Widgets) return null
    if (WidgetLocation.Sidebar in contribution.widgetLocations) return WidgetLocation.Sidebar
    return WidgetLocation.Main
}
