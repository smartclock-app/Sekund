package uk.dnpk.sekund.plugins.google

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import uk.dnpk.sekund.sdk.context.KeyValueStore
import uk.dnpk.sekund.sdk.context.PluginLog
import uk.dnpk.sekund.sdk.context.get
import uk.dnpk.sekund.sdk.context.put
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * What one calendar looked like after its last sync.
 *
 * @property syncToken Google's `nextSyncToken`: the next sync asks only for what changed since. Null = do a full sync.
 * @property fullSyncAtMillis when the last full sync was (epoch milliseconds).
 * @property events the calendar's events (repeats expanded) that hadn't ended at the last sync.
 */
@Serializable
data class CalendarSyncState(
    val syncToken: String? = null,
    val fullSyncAtMillis: Long = 0,
    val events: List<GoogleEvent> = emptyList(),
)

/** Every shown calendar's [CalendarSyncState], for one account (a different account starts afresh). */
@Serializable
data class GoogleSyncState(
    val accountId: String,
    val calendars: Map<String, CalendarSyncState> = emptyMap(),
)

/**
 * Keeps the shown calendars' events up to date with Google's incremental sync, so a refresh (polled,
 * pushed or asked for) normally fetches only what changed rather than every event again.
 *
 * - The first sync of a calendar is a full one: every event in the next [WINDOW_DAYS] days.
 * - Later syncs pass the saved sync token and merge the changes, deletions included.
 * - If Google says the token has expired (410 Gone), it's dropped and that calendar is fully synced again.
 * - Once a day a calendar is fully synced anyway, so the window moves on (events that were further away
 *   than the window at the last full sync come into view).
 *
 * The state (tokens and events) is kept in the instance's [storage], so a restart carries on incrementally.
 */
class GoogleCalendarSync(
    private val storage: KeyValueStore,
    private val log: PluginLog,
) {
    /**
     * Brings [calendars] up to date, saves the result, and returns each calendar's events (soonest first,
     * not yet ended at [now]) by calendar id. Calendars that are no longer shown are forgotten.
     */
    suspend fun sync(
        api: GoogleCalendarApi,
        accountId: String,
        calendars: List<GoogleCalendarListEntry>,
        now: Instant,
        tidy: (List<GoogleEvent>) -> List<GoogleEvent>,
    ): Map<String, List<GoogleEvent>> {
        val saved = storage.get<GoogleSyncState>(STATE_KEY)?.takeIf { state -> state.accountId == accountId }

        // Every calendar at once, failing if any one fails (then nothing is saved, and the next try
        // starts from the same tokens).
        val synced = coroutineScope {
            calendars.map { calendar ->
                async {
                    val state = syncCalendar(api, calendar.id, saved?.calendars?.get(calendar.id), now)
                    calendar.id to state.copy(events = tidy(state.events))
                }
            }.awaitAll()
        }.toMap()

        storage.put(STATE_KEY, GoogleSyncState(accountId, synced))
        return synced.mapValues { (_, state) -> state.events }
    }

    private suspend fun syncCalendar(
        api: GoogleCalendarApi,
        calendarId: String,
        saved: CalendarSyncState?,
        now: Instant,
    ): CalendarSyncState {
        val token = saved?.syncToken
        val fullSyncDue = saved == null || now.toEpochMilliseconds() - saved.fullSyncAtMillis >= FULL_SYNC_EVERY.inWholeMilliseconds
        if (token != null && !fullSyncDue) {
            try {
                val changes = api.syncEvents(calendarId, token, from = now, until = now + WINDOW_DAYS.days)
                return saved.copy(syncToken = changes.nextSyncToken, events = merge(saved.events, changes.events))
            } catch (expired: SyncTokenExpiredException) {
                log.info("${expired.message}; syncing it in full")
            }
        }
        val all = api.syncEvents(calendarId, syncToken = null, from = now, until = now + WINDOW_DAYS.days)
        return CalendarSyncState(
            syncToken = all.nextSyncToken,
            fullSyncAtMillis = now.toEpochMilliseconds(),
            events = all.events.filter { event -> event.status != "cancelled" },
        )
    }

    companion object {
        /** Where the [GoogleSyncState] is stored. */
        const val STATE_KEY = "sync"

        /** How far ahead a full sync looks. */
        const val WINDOW_DAYS = 365

        private val FULL_SYNC_EVERY = 1.days

        /**
         * Applies [changes] from an incremental sync to [events]: a changed event replaces the old one
         * (or is added), a cancelled one is removed. Cancelling a repeating event removes all its
         * occurrences too.
         */
        fun merge(events: List<GoogleEvent>, changes: List<GoogleEvent>): List<GoogleEvent> {
            // LinkedHashMap keeps the order, so unchanged events stay where they were.
            val byId = LinkedHashMap<String, GoogleEvent>()
            for (event in events) byId[event.id] = event
            for (change in changes) {
                if (change.status == "cancelled") {
                    byId.remove(change.id)
                    byId.values.removeAll { event -> event.recurringEventId == change.id }
                } else {
                    byId[change.id] = change
                }
            }
            return byId.values.toList()
        }
    }
}
