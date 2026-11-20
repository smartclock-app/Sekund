package uk.dnpk.sekund.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import uk.dnpk.sekund.runtime.services.PendingConfirmation
import uk.dnpk.sekund.ui.components.SekundButton
import uk.dnpk.sekund.ui.components.SekundButtonStyle
import uk.dnpk.sekund.ui.components.SekundCard
import uk.dnpk.sekund.ui.components.rememberInitialFocus
import uk.dnpk.sekund.ui.theme.Sekund
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * One Allow/Deny question from the runtime's ConfirmationCenter (an install from a `sekund://` link or
 * from a companion), drawn as an overlay above everything else.
 *
 * Deny has the focus at first, so pressing OK on a remote by accident never installs anything. A
 * countdown shows when the question goes away by itself (that counts as Deny).
 */
@Composable
fun ConfirmationView(confirmation: PendingConfirmation, clock: Clock = Clock.System) {
    val colors = Sekund.theme.colors
    val denyFocus = rememberInitialFocus()
    val timeLeft = rememberTimeLeft(confirmation, clock)

    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        SekundCard(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), elevated = true) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(confirmation.title, style = Sekund.type.title, color = colors.onCard)
                for (line in confirmation.details) {
                    Text(line, style = Sekund.type.body, color = colors.onCardMuted)
                }
                Text("Denied automatically in ${minutesAndSeconds(timeLeft)}", style = Sekund.type.caption, color = colors.onCardMuted)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                ) {
                    SekundButton(
                        text = "Deny",
                        style = SekundButtonStyle.Tonal,
                        onClick = { confirmation.answer(allow = false) },
                        modifier = Modifier.focusRequester(denyFocus),
                    )
                    SekundButton(text = confirmation.allowLabel, onClick = { confirmation.answer(allow = true) })
                }
            }
        }
    }
}

/** Time until [confirmation] expires, updated every second. */
@Composable
private fun rememberTimeLeft(confirmation: PendingConfirmation, clock: Clock): Duration {
    var left by remember(confirmation.id) { mutableStateOf(confirmation.expiresAt - clock.now()) }
    LaunchedEffect(confirmation.id) {
        while (left > Duration.ZERO) {
            delay(1.seconds)
            left = confirmation.expiresAt - clock.now()
        }
    }
    return left
}

/** "1:05" */
private fun minutesAndSeconds(duration: Duration): String {
    val seconds = duration.inWholeSeconds.coerceAtLeast(0)
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
