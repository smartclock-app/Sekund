package uk.dnpk.sekund.protocol.config

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Looking after the screen: dimming it at night, and moving the picture a little now and then so a
 * screen that's always on doesn't burn in.
 *
 * Example:
 * ```json
 * "display": {
 *   "dimDuring": "darkHours",
 *   "dimBrightness": 20,
 *   "pixelShift": true,
 *   "pixelShiftEvery": 5
 * }
 * ```
 *
 * @property dimDuring when to dim: never (the default), during dark mode's hours (`theme.darkFrom` →
 *   `theme.darkUntil`, whatever the mode), or between [dimFrom] and [dimUntil].
 * @property dimFrom with [DimDuring.OwnTimes], when dimming starts, as `"HH:MM"` (24-hour).
 * @property dimUntil with [DimDuring.OwnTimes], when it ends. May be earlier than [dimFrom] (overnight).
 * @property dimBrightness how bright the screen is while dimmed, in percent (5–100). On Android this is
 *   the screen's brightness; on a computer the picture is darkened by this much.
 * @property pixelShift move the whole screen by a few pixels every [pixelShiftEvery] minutes. Off by
 *   default; worth turning on for OLED and plasma screens.
 * @property pixelShiftEvery minutes between moves (1–60).
 */
@Serializable
data class DisplayConfig(
    val dimDuring: DimDuring = DimDuring.Never,
    val dimFrom: String = "22:00",
    val dimUntil: String = "07:00",
    val dimBrightness: Int = 30,
    val pixelShift: Boolean = false,
    val pixelShiftEvery: Int = 5,
)

/** When the screen dims (see [DisplayConfig.dimDuring]). */
@Serializable
enum class DimDuring {
    @SerialName("never")
    Never,

    /** The same hours as Auto dark mode (`theme.darkFrom` → `theme.darkUntil`). */
    @SerialName("darkHours")
    DarkHours,

    /** `display.dimFrom` → `display.dimUntil`. */
    @SerialName("ownTimes")
    OwnTimes,
}
