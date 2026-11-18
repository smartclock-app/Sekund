package uk.dnpk.sekund.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import uk.dnpk.sekund.runtime.updates.AvailableUpdate
import uk.dnpk.sekund.runtime.updates.InstallState
import uk.dnpk.sekund.ui.components.CardHeader
import uk.dnpk.sekund.ui.components.SekundButton
import uk.dnpk.sekund.ui.components.SekundCard
import uk.dnpk.sekund.ui.icons.SekundIcons
import uk.dnpk.sekund.ui.theme.Sekund

/** "Sekund X is available", with an Install button, then the download's progress. */
@Composable
fun UpdateCard(update: AvailableUpdate, install: InstallState, onInstall: () -> Unit) {
    SekundCard(header = { CardHeader("Update", icon = SekundIcons.Update) }) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Sekund.theme.spacing)) {
            Text("Sekund ${update.version} is available", style = Sekund.type.title)
            val notes = update.notes
            if (notes != null) Text(notes, style = Sekund.type.body, color = Sekund.theme.colors.onCardMuted)
            InstallLine(install, onInstall)
        }
    }
}

@Composable
private fun InstallLine(install: InstallState, onInstall: () -> Unit) {
    val colors = Sekund.theme.colors
    val track = colors.onCardMuted.copy(alpha = 0.2f)
    when (install) {
        is InstallState.Idle -> SekundButton("Install", onClick = onInstall, icon = SekundIcons.Update)
        is InstallState.Downloading -> {
            val fraction = install.fraction
            if (fraction == null) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = colors.accent, trackColor = track)
            } else {
                LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(), color = colors.accent, trackColor = track)
            }
        }
        is InstallState.Installing -> Text("Installing… Sekund will restart.", style = Sekund.type.body)
        is InstallState.WaitingForUser -> Text("Finish the installation on screen.", style = Sekund.type.body)
        is InstallState.NotSupported -> Text(install.reason, style = Sekund.type.body, color = colors.onCardMuted)
        is InstallState.Failed -> {
            Text(install.message, style = Sekund.type.body, color = colors.warning)
            SekundButton("Try again", onClick = onInstall, icon = SekundIcons.Refresh)
        }
    }
}
