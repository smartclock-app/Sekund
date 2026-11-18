package uk.dnpk.sekund.ui.icons

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.vectorResource
import uk.dnpk.sekund.ui.resources.Res
import uk.dnpk.sekund.ui.resources.ic_account_circle
import uk.dnpk.sekund.ui.resources.ic_alarm
import uk.dnpk.sekund.ui.resources.ic_calendar_month
import uk.dnpk.sekund.ui.resources.ic_check_circle
import uk.dnpk.sekund.ui.resources.ic_chevron_left
import uk.dnpk.sekund.ui.resources.ic_chevron_right
import uk.dnpk.sekund.ui.resources.ic_clear_day
import uk.dnpk.sekund.ui.resources.ic_clear_night
import uk.dnpk.sekund.ui.resources.ic_close
import uk.dnpk.sekund.ui.resources.ic_cloud
import uk.dnpk.sekund.ui.resources.ic_error
import uk.dnpk.sekund.ui.resources.ic_foggy
import uk.dnpk.sekund.ui.resources.ic_info
import uk.dnpk.sekund.ui.resources.ic_menu
import uk.dnpk.sekund.ui.resources.ic_partly_cloudy_day
import uk.dnpk.sekund.ui.resources.ic_pause
import uk.dnpk.sekund.ui.resources.ic_play_arrow
import uk.dnpk.sekund.ui.resources.ic_qr_code
import uk.dnpk.sekund.ui.resources.ic_rainy
import uk.dnpk.sekund.ui.resources.ic_refresh
import uk.dnpk.sekund.ui.resources.ic_settings
import uk.dnpk.sekund.ui.resources.ic_skip_next
import uk.dnpk.sekund.ui.resources.ic_thunderstorm
import uk.dnpk.sekund.ui.resources.ic_timer
import uk.dnpk.sekund.ui.resources.ic_update
import uk.dnpk.sekund.ui.resources.ic_warning
import uk.dnpk.sekund.ui.resources.ic_weather_snowy
import uk.dnpk.sekund.ui.resources.ic_wifi_off

/**
 * Sekund's icon set: a small pick of Google's Material Symbols (Rounded style), bundled as
 * vector XML files in `composeResources/drawable/` (named `ic_<name>.xml`).
 *
 * Use them with Material's `Icon`:
 * ```
 * Icon(SekundIcons.Settings, contentDescription = "Settings")
 * ```
 * The icons are black shapes; `Icon` tints them with the current text colour, so they follow
 * light and dark mode automatically.
 *
 * Declarative widgets (and anything else that only has a string) can look an icon up by its
 * name with [named], e.g. `"rainy"` or `"skip_next"`. [names] lists every valid name.
 *
 * To add an icon: download the Rounded, 24px SVG from fonts.google.com/icons, convert it to an
 * `ic_<name>.xml` vector like the others, then add a property below and a line in [byName].
 */
object SekundIcons {
    // Each property is a @Composable getter because loading a resource needs a composition.

    // App chrome
    val Menu: ImageVector @Composable get() = vectorResource(Res.drawable.ic_menu)
    val Settings: ImageVector @Composable get() = vectorResource(Res.drawable.ic_settings)
    val Refresh: ImageVector @Composable get() = vectorResource(Res.drawable.ic_refresh)
    val WifiOff: ImageVector @Composable get() = vectorResource(Res.drawable.ic_wifi_off)
    val Update: ImageVector @Composable get() = vectorResource(Res.drawable.ic_update)
    val Account: ImageVector @Composable get() = vectorResource(Res.drawable.ic_account_circle)
    val QrCode: ImageVector @Composable get() = vectorResource(Res.drawable.ic_qr_code)
    val Close: ImageVector @Composable get() = vectorResource(Res.drawable.ic_close)
    val ChevronLeft: ImageVector @Composable get() = vectorResource(Res.drawable.ic_chevron_left)
    val ChevronRight: ImageVector @Composable get() = vectorResource(Res.drawable.ic_chevron_right)

    // Status (used by MessageCard)
    val Info: ImageVector @Composable get() = vectorResource(Res.drawable.ic_info)
    val Warning: ImageVector @Composable get() = vectorResource(Res.drawable.ic_warning)
    val Error: ImageVector @Composable get() = vectorResource(Res.drawable.ic_error)
    val Success: ImageVector @Composable get() = vectorResource(Res.drawable.ic_check_circle)

    // Widgets
    val Calendar: ImageVector @Composable get() = vectorResource(Res.drawable.ic_calendar_month)
    val Timer: ImageVector @Composable get() = vectorResource(Res.drawable.ic_timer)
    val Alarm: ImageVector @Composable get() = vectorResource(Res.drawable.ic_alarm)

    // Media controls
    val Play: ImageVector @Composable get() = vectorResource(Res.drawable.ic_play_arrow)
    val Pause: ImageVector @Composable get() = vectorResource(Res.drawable.ic_pause)
    val SkipNext: ImageVector @Composable get() = vectorResource(Res.drawable.ic_skip_next)

    // Weather
    val ClearDay: ImageVector @Composable get() = vectorResource(Res.drawable.ic_clear_day)
    val ClearNight: ImageVector @Composable get() = vectorResource(Res.drawable.ic_clear_night)
    val PartlyCloudy: ImageVector @Composable get() = vectorResource(Res.drawable.ic_partly_cloudy_day)
    val Cloud: ImageVector @Composable get() = vectorResource(Res.drawable.ic_cloud)
    val Rain: ImageVector @Composable get() = vectorResource(Res.drawable.ic_rainy)
    val Snow: ImageVector @Composable get() = vectorResource(Res.drawable.ic_weather_snowy)
    val Thunderstorm: ImageVector @Composable get() = vectorResource(Res.drawable.ic_thunderstorm)
    val Fog: ImageVector @Composable get() = vectorResource(Res.drawable.ic_foggy)

    /**
     * Every icon by its Material Symbols name. These names are what declarative widgets write,
     * so they must not change once released (adding new ones is fine).
     */
    private val byName: Map<String, DrawableResource> = mapOf(
        "menu" to Res.drawable.ic_menu,
        "settings" to Res.drawable.ic_settings,
        "refresh" to Res.drawable.ic_refresh,
        "wifi_off" to Res.drawable.ic_wifi_off,
        "update" to Res.drawable.ic_update,
        "account_circle" to Res.drawable.ic_account_circle,
        "qr_code" to Res.drawable.ic_qr_code,
        "close" to Res.drawable.ic_close,
        "chevron_left" to Res.drawable.ic_chevron_left,
        "chevron_right" to Res.drawable.ic_chevron_right,
        "info" to Res.drawable.ic_info,
        "warning" to Res.drawable.ic_warning,
        "error" to Res.drawable.ic_error,
        "check_circle" to Res.drawable.ic_check_circle,
        "calendar_month" to Res.drawable.ic_calendar_month,
        "timer" to Res.drawable.ic_timer,
        "alarm" to Res.drawable.ic_alarm,
        "play_arrow" to Res.drawable.ic_play_arrow,
        "pause" to Res.drawable.ic_pause,
        "skip_next" to Res.drawable.ic_skip_next,
        "clear_day" to Res.drawable.ic_clear_day,
        "clear_night" to Res.drawable.ic_clear_night,
        "partly_cloudy_day" to Res.drawable.ic_partly_cloudy_day,
        "cloud" to Res.drawable.ic_cloud,
        "rainy" to Res.drawable.ic_rainy,
        "weather_snowy" to Res.drawable.ic_weather_snowy,
        "thunderstorm" to Res.drawable.ic_thunderstorm,
        "foggy" to Res.drawable.ic_foggy,
    )

    /** All the names [named] understands, e.g. for listing them in docs or a settings picker. */
    val names: Set<String> get() = byName.keys

    /**
     * The icon called [name] (a Material Symbols name such as `"rainy"`), or null if Sekund
     * doesn't bundle it. Surrounding spaces and upper case are ignored.
     */
    @Composable
    fun named(name: String): ImageVector? {
        val resource = resourceFor(name) ?: return null
        return vectorResource(resource)
    }

    /** The non-composable half of [named], split out so it can be unit tested. */
    internal fun resourceFor(name: String): DrawableResource? = byName[name.trim().lowercase()]
}
