package uk.dnpk.sekund.settings

import androidx.compose.runtime.Composable
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.protocol.config.Orientation
import uk.dnpk.sekund.runtime.instances.RunningInstance
import uk.dnpk.sekund.runtime.plugins.PluginRegistry
import uk.dnpk.sekund.sdk.plugin.ExtensionPoints

/** Orientation, how times are shown, which clock face fills the main square, and updates. */
@Composable
internal fun GeneralSection(
    config: AppConfig,
    instances: Map<String, RunningInstance>,
    registry: PluginRegistry,
    edit: ((AppConfig) -> AppConfig) -> Unit,
) {
    // Any configured instance whose type is a clock face can fill the main square.
    val clockFaces = instances.values.filter { instance -> registry.contribution(instance.config.type)?.point == ExtensionPoints.ClockFaces }

    SettingsGroup(title = "General") {
        ChipsRow(
            title = "Orientation",
            options = Orientation.entries.map { orientation -> PickOption(orientation.name, orientation.name) },
            selected = config.orientation.name,
            onPick = { name -> edit { current -> current.copy(orientation = Orientation.valueOf(name)) } },
        )
        RowDivider()
        SettingsSwitchRow("24-hour clock", config.clock.use24Hour) { on ->
            edit { current -> current.copy(clock = current.clock.copy(use24Hour = on)) }
        }
        RowDivider()
        SettingsSwitchRow("Show seconds", config.clock.showSeconds) { on ->
            edit { current -> current.copy(clock = current.clock.copy(showSeconds = on)) }
        }
        RowDivider()
        ChipsRow(
            title = "Clock face",
            options = clockFaces.map { face -> PickOption(face.id, face.id) },
            selected = config.clockFace,
            onPick = { id -> edit { current -> current.copy(clockFace = id) } },
        )
        RowDivider()
        // Sekund always checks for new versions; this only decides whether to wait for a tap.
        SettingsSwitchRow(
            title = "Install updates by themselves",
            checked = config.updates.installAutomatically,
            subtitle = "Sekund always checks for updates. Off: it waits for you to tap Install.",
        ) { on ->
            edit { current -> current.copy(updates = current.updates.copy(installAutomatically = on)) }
        }
    }
}
