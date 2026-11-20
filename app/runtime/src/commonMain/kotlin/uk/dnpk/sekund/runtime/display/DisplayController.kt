package uk.dnpk.sekund.runtime.display

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.LocalDateTime
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.protocol.settings.SettingsIssue

/**
 * Night dimming and burn-in pixel shift, worked out again whenever config.json's `display` (or the
 * theme's dark hours) change, or a minute passes. The UI applies them (App.kt): Android lowers the
 * window's brightness, other platforms lay a dark see-through layer over everything.
 *
 * @param config the app config (ConfigRepository.config).
 * @param everyMinute the local time, ticking each minute (TimeService.everyMinute).
 */
class DisplayController(
    config: StateFlow<AppConfig>,
    everyMinute: StateFlow<LocalDateTime>,
    scope: CoroutineScope,
) {
    /** How bright the screen should be (0.05–1.0), or null when it isn't dimmed. */
    val brightness: StateFlow<Float?> = combine(config, everyMinute) { appConfig, now ->
        DisplayCare.brightnessAt(appConfig, now.time)
    }.stateIn(scope, SharingStarted.Eagerly, DisplayCare.brightnessAt(config.value, everyMinute.value.time))

    /** How far to move the whole screen right now (always [PixelShift.None] while pixel shift is off). */
    val pixelShift: StateFlow<PixelShift> = combine(config, everyMinute) { appConfig, now ->
        DisplayCare.shiftAt(appConfig.display, now.time)
    }.stateIn(scope, SharingStarted.Eagerly, DisplayCare.shiftAt(config.value.display, everyMinute.value.time))

    /** Problems with `display` in config.json, paths relative to it (shown on the settings page). */
    val issues: StateFlow<List<SettingsIssue>> = config
        .map { appConfig -> DisplayCare.issues(appConfig.display) }
        .stateIn(scope, SharingStarted.Eagerly, DisplayCare.issues(config.value.display))
}
