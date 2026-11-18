package uk.dnpk.sekund.sdk.clock

import androidx.compose.runtime.Composable

/**
 * What fills the main square: the default digital clock, a photo slideshow with the time on top, etc.
 *
 * Exactly one clock face is shown at a time. If it fails, Sekund falls back to the default clock face,
 * so the main zone is never empty. Read the time from `context.time`.
 */
interface ClockFace {
    /**
     * True for a face that should fill the whole main panel, edge to edge, behind any main-zone
     * widgets (e.g. a photo slideshow). False (the default) puts it in the panel's padded
     * bottom-left corner, like the digital clock.
     */
    val fillsPanel: Boolean
        get() = false

    @Composable
    fun Content()
}
