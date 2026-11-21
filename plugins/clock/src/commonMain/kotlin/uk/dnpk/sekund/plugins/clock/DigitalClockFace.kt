package uk.dnpk.sekund.plugins.clock

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import uk.dnpk.sekund.sdk.clock.ClockFace
import uk.dnpk.sekund.sdk.clock.DigitalClock
import uk.dnpk.sekund.sdk.context.TimeService
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * The shared [DigitalClock] in the middle of its area, sized from the area's width so it fills the
 * main square on any screen. The theme's `clockScale` makes it bigger or smaller.
 */
class DigitalClockFace(private val time: TimeService) : ClockFace {

    @Composable
    override fun Content() {
        BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            DigitalClock(
                time = time,
                timeSize = maxWidth * 0.26f * Sekund.theme.clockScale,
                color = Sekund.theme.colors.onBackground,
            )
        }
    }
}
