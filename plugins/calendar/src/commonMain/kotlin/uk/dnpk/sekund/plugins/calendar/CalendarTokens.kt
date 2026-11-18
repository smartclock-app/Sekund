package uk.dnpk.sekund.plugins.calendar

import androidx.compose.ui.graphics.Color
import uk.dnpk.sekund.sdk.theme.ColorToken

/** The calendar's own theme tokens, registered in [CalendarPlugin] and editable in Settings → Appearance. */
object CalendarTokens {
    /** The "when" line of events happening today. Defaults to the built-in accent colours. */
    val TodayColor = ColorToken(
        name = "calendar.todayColor",
        label = "Calendar: today's events",
        light = Color(0xFF2563EB),
        dark = Color(0xFF6EA0FF),
    )

    val all = listOf(TodayColor)
}
