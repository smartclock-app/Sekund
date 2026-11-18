package uk.dnpk.sekund.shell

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import uk.dnpk.sekund.ui.components.Pill
import uk.dnpk.sekund.ui.components.PillTone
import uk.dnpk.sekund.ui.icons.SekundIcons

/** A small "Offline" pill in the corner of the screen while the internet doesn't work. */
@Composable
fun OfflineBadge(modifier: Modifier = Modifier) {
    Pill(text = "Offline", tone = PillTone.Warning, icon = SekundIcons.WifiOff, modifier = modifier)
}
