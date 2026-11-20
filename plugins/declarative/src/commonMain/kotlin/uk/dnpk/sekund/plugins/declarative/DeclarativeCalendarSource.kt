package uk.dnpk.sekund.plugins.declarative

import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonObject
import uk.dnpk.sekund.protocol.declarative.DeclarativeDefinition
import uk.dnpk.sekund.sdk.calendar.CalendarEvent
import uk.dnpk.sekund.sdk.calendar.CalendarSource
import uk.dnpk.sekund.sdk.context.InstanceContext
import uk.dnpk.sekund.sdk.context.Loadable
import uk.dnpk.sekund.sdk.settings.ColorHex

/**
 * Events for calendar widgets from a declarative definition (e.g. bin days, school terms, a club's
 * fixtures API). Each mapped row becomes a [CalendarEvent]; see [CalendarRows] for the fields.
 */
class DeclarativeCalendarSource(
    definition: DeclarativeDefinition,
    context: InstanceContext<JsonObject>,
) : CalendarSource {
    private val templates = TemplateEngine(
        lookups = definition.lookups,
        timeZone = { context.time.timeZone.value },
        preferences = { context.time.preferences.value },
    )
    private val runner = SourceRunner(definition, context.settings, context.http, context.auth, templates)

    override val events: StateFlow<Loadable<List<CalendarEvent>>> =
        context.refresher.poll(Refresh.policyFor(definition.source)) {
            CalendarRows.toEvents(runner.run(definition.source).rows, context.time.timeZone.value)
        }
}

/**
 * Turns mapped rows into calendar events. A row's fields:
 *
 * - `title` (required) and `start` (required, any date format the `|date` filter reads);
 * - `end`: when it finishes. Without it, an event lasts an hour, or a whole day if it's all-day;
 * - `allDay`: `true`/`false`. Without it, an event is all-day when `start` is a plain date like `2026-03-04`;
 * - `id`: unique within the source (default: start + title);
 * - `subtitle`: a second line under the title;
 * - `color`: the bar next to the event, `#RRGGBB`.
 *
 * Rows without a title or a readable start are skipped. Events come out in start order.
 */
object CalendarRows {
    fun toEvents(rows: List<Map<String, String>>, timeZone: TimeZone): List<CalendarEvent> {
        val events = mutableListOf<CalendarEvent>()
        for (row in rows) {
            val event = toEvent(row, timeZone) ?: continue
            events.add(event)
        }
        return events.sortedBy { event -> event.start }
    }

    private fun toEvent(row: Map<String, String>, timeZone: TimeZone): CalendarEvent? {
        val title = row["title"]?.trim()
        if (title.isNullOrEmpty()) return null
        val startText = row["start"]?.trim()
        if (startText.isNullOrEmpty()) return null
        val start = ValueFormat.parseDateTime(startText, timeZone) ?: return null

        val allDay = flag(row["allDay"]) ?: isPlainDate(startText)
        val end = row["end"]?.trim()?.ifEmpty { null }?.let { text -> ValueFormat.parseDateTime(text, timeZone) }
            ?: defaultEnd(start, allDay, timeZone)

        val subtitle = row["subtitle"]?.trim()?.ifEmpty { null }
        return CalendarEvent(
            id = row["id"]?.trim()?.ifEmpty { null } ?: "$startText $title",
            titleLines = listOfNotNull(title, subtitle),
            start = start,
            end = end,
            allDay = allDay,
            color = row["color"]?.trim()?.ifEmpty { null }?.let { text -> ColorHex.parse(text) },
        )
    }

    /** An hour later, or the start of the next day for an all-day event (as calendar APIs report it). */
    private fun defaultEnd(start: LocalDateTime, allDay: Boolean, timeZone: TimeZone): LocalDateTime {
        if (allDay) {
            val nextDay = start.date.plus(1, DateTimeUnit.DAY)
            return LocalDateTime(nextDay.year, nextDay.month, nextDay.day, 0, 0)
        }
        // Through an instant, so an hour is an hour even across a clock change.
        return start.toInstant(timeZone).plus(1, DateTimeUnit.HOUR).toLocalDateTime(timeZone)
    }

    /** `"2026-03-04"`: a date with no time of day. */
    private fun isPlainDate(text: String): Boolean = text.length == 10 && text[4] == '-' && text[7] == '-'

    /** Reads `true`/`false` (also `yes`/`no`, `1`/`0`); null when missing or something else. */
    private fun flag(text: String?): Boolean? = when (text?.trim()?.lowercase()) {
        "true", "yes", "1" -> true
        "false", "no", "0" -> false
        else -> null
    }
}
