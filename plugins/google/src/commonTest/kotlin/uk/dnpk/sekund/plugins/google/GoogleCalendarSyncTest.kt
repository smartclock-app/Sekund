package uk.dnpk.sekund.plugins.google

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import uk.dnpk.sekund.sdk.context.Loadable
import uk.dnpk.sekund.sdk.context.get
import uk.dnpk.sekund.sdk.settings.AccountRef
import uk.dnpk.sekund.sdk.testing.FakeApi
import uk.dnpk.sekund.sdk.testing.FakeInstanceContext
import uk.dnpk.sekund.sdk.testing.json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GoogleCalendarSyncTest {
    private val settings = GoogleCalendarSettings(
        account = AccountRef(GooglePlugin.PROVIDER, "acc_1"),
        calendars = emptyList(),
        maxEventsPerCalendar = 50,
        showRepeatsOnce = false,
    )

    /** An event from [hour] to [hour]+1 on 19 June 2025 (the fake clock starts on the 18th). */
    private fun event(id: String, title: String, hour: Int, extra: String = "") =
        """{"id":"$id","summary":"$title","start":{"dateTime":"2025-06-19T${pad(hour)}:00:00Z"},""" +
            """"end":{"dateTime":"2025-06-19T${pad(hour + 1)}:00:00Z"}$extra}"""

    private fun cancelled(id: String) = """{"id":"$id","status":"cancelled"}"""

    private fun pad(hour: Int) = hour.toString().padStart(2, '0')

    /**
     * Pretends to be Google with one calendar, "work". Each events request is answered from [answers] by
     * its page token, else its sync token, else "full"; the answer "410" means 410 Gone.
     */
    private fun google(answers: Map<String, String>) = FakeApi { request ->
        val path = request.url.encodedPath
        val parameters = request.url.parameters
        when {
            path.endsWith("/calendarList") -> json("""{"items":[{"id":"work","summary":"Work"}]}""")
            path.endsWith("/calendars/work/events") -> {
                val key = parameters["pageToken"] ?: parameters["syncToken"] ?: "full"
                when (val answer = answers[key]) {
                    null -> null
                    "410" -> json("""{"error":{"code":410,"message":"Sync token is no longer valid"}}""", HttpStatusCode.Gone)
                    else -> json(answer)
                }
            }
            else -> null
        }
    }

    private fun titles(source: GoogleCalendarSource): List<String> {
        val state = source.events.value
        assertTrue(state is Loadable.Ready, "expected events, got $state")
        return state.data.map { event -> event.titleLines.single() }
    }

    private val FakeApi.eventRequests
        get() = requests.filter { request -> request.url.encodedPath.endsWith("/events") }

    @Test
    fun `a full sync, then only the changes, then a full sync again when the token expires`() = runTest {
        val answers = mutableMapOf(
            // The full sync comes in two pages; the sync token comes with the last one.
            "full" to """{"items":[${event("a", "Standup", 9)}],"nextPageToken":"p2"}""",
            "p2" to """{"items":[${event("b", "Lunch", 12)}],"nextSyncToken":"t1"}""",
        )
        val api = google(answers)
        val context = FakeInstanceContext(settings, backgroundScope, api = api)
        val source = GoogleCalendarSource(context)

        // 1. Full sync: a time range, no sync token; the token is saved.
        context.refresher.runAll()
        assertEquals(listOf("Standup", "Lunch"), titles(source))
        val full = api.eventRequests.first().url.parameters
        assertTrue(full["timeMin"] != null && full["timeMax"] != null && full["syncToken"] == null)
        assertEquals("t1", context.storage.get<GoogleSyncState>(GoogleCalendarSync.STATE_KEY)!!.calendars["work"]!!.syncToken)

        // 2. Incremental: only the changes are fetched and merged (a deletion, a moved event, a new one).
        answers["t1"] = """{"items":[${cancelled("a")},${event("b", "Lunch (moved)", 14)},${event("c", "Coffee", 11)}],"nextSyncToken":"t2"}"""
        api.requests.clear()
        context.refresher.runAll()
        assertEquals(listOf("Coffee", "Lunch (moved)"), titles(source))
        val incremental = api.eventRequests.single().url.parameters
        assertEquals("t1", incremental["syncToken"])
        assertTrue(incremental["timeMin"] == null && incremental["timeMax"] == null)

        // 3. The token has expired: 410 Gone, so the token is dropped and the calendar fully synced again.
        answers["t2"] = "410"
        answers["full"] = """{"items":[${event("d", "Dinner", 19)}],"nextSyncToken":"t3"}"""
        api.requests.clear()
        context.refresher.runAll()
        assertEquals(listOf("Dinner"), titles(source))
        assertEquals(listOf("t2", null), api.eventRequests.map { request -> request.url.parameters["syncToken"] })
        assertEquals("t3", context.storage.get<GoogleSyncState>(GoogleCalendarSync.STATE_KEY)!!.calendars["work"]!!.syncToken)
    }

    @Test
    fun `a restart carries on from the saved token`() = runTest {
        val answers = mapOf(
            "full" to """{"items":[${event("a", "Standup", 9)}],"nextSyncToken":"t1"}""",
            "t1" to """{"items":[],"nextSyncToken":"t2"}""",
        )
        val api = google(answers)
        val first = FakeInstanceContext(settings, backgroundScope, api = api)
        GoogleCalendarSource(first).let { first.refresher.runAll() }

        // A new instance (as after a restart) with the same storage.
        val second = FakeInstanceContext(settings, backgroundScope, api = api)
        second.storage.putJson(GoogleCalendarSync.STATE_KEY, first.storage.getJson(GoogleCalendarSync.STATE_KEY)!!)
        val source = GoogleCalendarSource(second)
        api.requests.clear()
        second.refresher.runAll()

        assertEquals(listOf("Standup"), titles(source))
        assertEquals("t1", api.eventRequests.single().url.parameters["syncToken"])
    }

    @Test
    fun `merging replaces changed events and removes cancelled ones with their occurrences`() {
        fun plain(id: String, recurring: String? = null) = GoogleEvent(id = id, summary = id, recurringEventId = recurring)
        val events = listOf(plain("one"), plain("gym_1", recurring = "gym"), plain("gym_2", recurring = "gym"), plain("two"))
        val changes = listOf(
            GoogleEvent(id = "gym", status = "cancelled"),
            GoogleEvent(id = "two", summary = "two (renamed)"),
            GoogleEvent(id = "three", summary = "three"),
        )

        val merged = GoogleCalendarSync.merge(events, changes)

        assertEquals(listOf("one", "two (renamed)", "three"), merged.map { event -> event.summary })
    }
}
