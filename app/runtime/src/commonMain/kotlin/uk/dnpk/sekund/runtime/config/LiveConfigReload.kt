package uk.dnpk.sekund.runtime.config

import co.touchlab.kermit.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** What happened when Sekund re-read one area after a change on disk. */
data class ReloadOutcome(val area: ConfigArea, val result: ReloadResult)

/** The result of re-reading a file (or folder) after it changed on disk. */
enum class ReloadResult {
    /** The content is what Sekund already has (usually its own write), so nothing was done. */
    Unchanged,

    /** The new content was read and applied. */
    Reloaded,

    /** The new content couldn't be used. The last good version stays in use and the problem is shown. */
    Invalid,
}

/**
 * Applies hand edits to the config folder while the app runs.
 *
 * Editors often write a file in several steps (or save it twice), so changes are collected until
 * [quietPeriod] passes with no more, and then each changed area is re-read once:
 * - config.json through [ConfigRepository.reload] (a broken edit raises the config problem card and
 *   the file is left alone),
 * - `widgets/` through [reloadWidgets],
 * - `auth-providers/` through [reloadAuthProviders].
 *
 * @param changes what changed, usually [ConfigFileWatcher.changes].
 * @param reloadWidgets re-reads the declarative definitions; returns false if nothing had changed.
 * @param reloadAuthProviders re-reads the auth provider files; returns false if nothing had changed.
 */
class LiveConfigReload(
    private val changes: Flow<ConfigArea>,
    private val config: ConfigRepository,
    private val reloadWidgets: suspend () -> Boolean,
    private val reloadAuthProviders: suspend () -> Boolean,
    private val quietPeriod: Duration = 300.milliseconds,
) {
    private val log = Logger.withTag("LiveConfig")
    private val outcomes = MutableSharedFlow<ReloadOutcome>(extraBufferCapacity = 16)

    /** Every re-read and what came of it (for tests and logging). */
    val reloads: SharedFlow<ReloadOutcome> = outcomes

    /** Starts watching in [scope], until [scope] (or the returned job) is cancelled. */
    fun start(scope: CoroutineScope): Job = scope.launch {
        val events = changes.produceIn(this)
        while (true) {
            val areas = nextBatch(events)
            for (area in ConfigArea.entries) {
                if (area in areas) apply(area)
            }
        }
    }

    /** Waits for a change, then keeps collecting until [quietPeriod] passes without another one. */
    private suspend fun nextBatch(events: ReceiveChannel<ConfigArea>): Set<ConfigArea> {
        val areas = mutableSetOf(events.receive())
        while (true) {
            val next = withTimeoutOrNull(quietPeriod) { events.receive() } ?: return areas
            areas.add(next)
        }
    }

    private suspend fun apply(area: ConfigArea) {
        val result = when (area) {
            ConfigArea.Config -> config.reload()
            ConfigArea.Widgets -> resultOf(reloadWidgets())
            ConfigArea.AuthProviders -> resultOf(reloadAuthProviders())
        }
        if (result != ReloadResult.Unchanged) log.i { "Hand edit in $area: $result" }
        outcomes.emit(ReloadOutcome(area, result))
    }

    private fun resultOf(changed: Boolean): ReloadResult = if (changed) ReloadResult.Reloaded else ReloadResult.Unchanged
}
