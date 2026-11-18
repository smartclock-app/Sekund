package uk.dnpk.sekund.plugins.calendar

import androidx.compose.runtime.Composable
import uk.dnpk.sekund.sdk.calendar.CalendarEvent
import uk.dnpk.sekund.sdk.theme.pluginToken
import uk.dnpk.sekund.ui.components.ListRow
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * One event as a [ListRow]: the source's colour bar on the left (or the theme accent), the first
 * title line as the title, and everything else (extra title lines such as a Trakt episode, then
 * when it happens) joined into the muted subtitle. Events happening today have their subtitle in the
 * "today" colour ([CalendarTokens.TodayColor], changeable in Settings → Appearance).
 */
@Composable
internal fun EventRow(event: CalendarEvent, timeText: EventWhen, isToday: Boolean) {
    val barColor = event.color ?: Sekund.theme.colors.accent

    val details = mutableListOf<String>()
    details.addAll(event.titleLines.drop(1))
    details.add(timeText.firstLine)
    val secondLine = timeText.secondLine
    if (secondLine != null) details.add(secondLine)

    ListRow(
        title = event.titleLines.firstOrNull() ?: "",
        subtitle = details.joinToString(" · "),
        subtitleColor = if (isToday) Sekund.pluginToken(CalendarTokens.TodayColor) else null,
        leadingColor = barColor,
    )
}
