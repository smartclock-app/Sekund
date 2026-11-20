package uk.dnpk.sekund.plugins.declarative

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

class CalendarRowsTest {
    @Test
    fun aDefinitionsRowsBecomeEventsInStartOrder() = runTest {
        // A made-up bin collection API: one entry per collection, dates only.
        val definition = definitionOf(
            """
            {
              "manifest": { "id": "bins", "name": "Bin days", "version": "1" },
              "kind": "calendarSource",
              "hosts": ["https://bins.example.com/"],
              "source": {
                "url": "https://bins.example.com/api/collections",
                "map": { "rows": { "path": "$.collections", "fields": {
                  "title": "{$.bin} bin",
                  "start": "{$.date}",
                  "color": "{$.colour}"
                } } }
              }
            }
            """,
        )
        val api = RecordingApi {
            respondJson(
                """{ "collections": [
                  { "bin": "Green", "date": "2026-11-27", "colour": "#2E7D32" },
                  { "bin": "Black", "date": "2026-11-24", "colour": "" }
                ] }""",
            )
        }
        val runner = SourceRunner(definition, JsonObject(emptyMap()), api.client, FakeAuth(api.client), testTemplates(definition))

        val events = CalendarRows.toEvents(runner.run(definition.source).rows, TimeZone.UTC)

        assertEquals(listOf("Black bin", "Green bin"), events.map { event -> event.titleLines.single() })
        val black = events[0]
        // A plain date is an all-day event, ending at the start of the next day.
        assertEquals(true, black.allDay)
        assertEquals(LocalDateTime(2026, 11, 24, 0, 0), black.start)
        assertEquals(LocalDateTime(2026, 11, 25, 0, 0), black.end)
        assertEquals(null, black.color)
        assertEquals(Color(0xFF2E7D32), events[1].color)
    }

    @Test
    fun timedEventsUseEndOrLastAnHour() {
        val rows = listOf(
            mapOf("id" to "m1", "title" to "Match", "subtitle" to "Home", "start" to "2026-11-28T15:00:00Z", "end" to "2026-11-28T16:45:00Z"),
            mapOf("title" to "Training", "start" to "2026-11-26T18:30:00"),
            mapOf("title" to "Holiday", "start" to "2026-12-21T00:00:00", "allDay" to "yes", "end" to "2027-01-05"),
        )

        val events = CalendarRows.toEvents(rows, TimeZone.UTC)

        val training = events[0]
        assertEquals("2026-11-26T18:30:00 Training", training.id)
        assertEquals(false, training.allDay)
        assertEquals(LocalDateTime(2026, 11, 26, 19, 30), training.end)

        val match = events[1]
        assertEquals(listOf("Match", "Home"), match.titleLines)
        assertEquals(LocalDateTime(2026, 11, 28, 16, 45), match.end)

        val holiday = events[2]
        assertEquals(true, holiday.allDay)
        assertEquals(LocalDateTime(2027, 1, 5, 0, 0), holiday.end)
    }

    @Test
    fun rowsWithoutATitleOrAReadableStartAreSkipped() {
        val rows = listOf(
            mapOf("title" to "", "start" to "2026-11-26"),
            mapOf("title" to "No date", "start" to "soon"),
            mapOf("title" to "Kept", "start" to "2026-11-26"),
        )
        assertEquals(listOf("Kept"), CalendarRows.toEvents(rows, TimeZone.UTC).map { event -> event.titleLines.single() })
    }
}
