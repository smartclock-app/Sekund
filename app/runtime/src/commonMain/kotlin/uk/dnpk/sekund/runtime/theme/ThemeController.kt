package uk.dnpk.sekund.runtime.theme

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.protocol.settings.SettingsIssue
import uk.dnpk.sekund.protocol.settings.ThemeDescriptor
import uk.dnpk.sekund.sdk.context.EventBus
import uk.dnpk.sekund.sdk.context.ThemeChanged
import uk.dnpk.sekund.sdk.theme.ThemeToken
import uk.dnpk.sekund.ui.theme.SekundThemeTokens

/**
 * Keeps the app's theme up to date: re-works it out whenever config.json's `theme` changes, plugins
 * change, or a minute passes (so Auto mode switches on time), and tells plugins when light/dark flips.
 *
 * The UI collects [tokens] and passes them to `SekundTheme`. (Think of [tokens] as a store the whole
 * UI subscribes to.)
 *
 * @param config the app config (ConfigRepository.config).
 * @param everyMinute the local time, ticking each minute (TimeService.everyMinute).
 * @param pluginTokens the theme tokens installed plugins declared.
 */
class ThemeController(
    config: StateFlow<AppConfig>,
    everyMinute: StateFlow<LocalDateTime>,
    private val pluginTokens: StateFlow<List<ThemeToken>>,
    private val events: EventBus,
    private val scope: CoroutineScope,
) {
    private val resolved: StateFlow<ResolvedTheme> = combine(config, everyMinute, pluginTokens) { appConfig, now, tokens ->
        ThemeResolver.resolve(appConfig.theme, now.time, tokens)
    }.stateIn(
        scope,
        SharingStarted.Eagerly,
        ThemeResolver.resolve(config.value.theme, everyMinute.value.time, pluginTokens.value),
    )

    /** What the UI draws with. (A StateFlow only emits when the value really changes, so ticks are cheap.) */
    val tokens: StateFlow<SekundThemeTokens> = resolved
        .map { theme -> theme.tokens }
        .stateIn(scope, SharingStarted.Eagerly, resolved.value.tokens)

    /** True while dark mode is showing. */
    val isDark: StateFlow<Boolean> = resolved
        .map { theme -> theme.isDark }
        .stateIn(scope, SharingStarted.Eagerly, resolved.value.isDark)

    /** Problems with `theme` in config.json (shown in Settings → Appearance and by the device API). */
    val issues: StateFlow<List<SettingsIssue>> = resolved
        .map { theme -> theme.issues }
        .stateIn(scope, SharingStarted.Eagerly, resolved.value.issues)

    /** The Appearance settings as forms, including the installed plugins' tokens. */
    fun descriptor(): ThemeDescriptor = ThemeDescriptors.build(pluginTokens.value)

    /** Starts publishing [ThemeChanged] whenever the mode flips. Call once, from AppGraph.start(). */
    fun start() {
        scope.launch {
            // drop(1): the first value is how the app started, not a change.
            isDark.drop(1).collect { dark -> events.publish(ThemeChanged(dark)) }
        }
    }
}
