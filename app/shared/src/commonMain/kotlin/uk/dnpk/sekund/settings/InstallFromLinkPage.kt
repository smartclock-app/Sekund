package uk.dnpk.sekund.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uk.dnpk.sekund.runtime.links.LinkResult
import uk.dnpk.sekund.ui.components.SekundButton
import uk.dnpk.sekund.ui.components.sekundTextField
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * Settings → Install from a link: type the address of a widget, photo source or sign-in provider
 * definition. Like a `sekund://import` link it's checked, summarised and installed only after Allow on
 * the question that follows (the same one a companion's `definitions.installFromUrl` gets).
 *
 * @param install fetches, asks and installs (`AppGraph.links.installFromUrl`).
 */
@Composable
internal fun InstallFromLinkPage(install: suspend (url: String) -> LinkResult) {
    var url by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<LinkResult?>(null) }
    val scope = rememberCoroutineScope()
    val colors = Sekund.theme.colors

    SettingsGroup(
        title = "Install from a link",
        footer = "Widgets (*.widget.json), photo sources (*.photos.json) and sign-in providers (*.auth.json). " +
            "You'll see what it is and which servers it contacts before anything is installed.",
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Sekund.theme.cardPadding, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = url,
                onValueChange = { text -> url = text },
                label = { Text("Address") },
                placeholder = { Text("https://example.com/bins.widget.json") },
                singleLine = true,
                shape = fieldShape,
                colors = sekundFieldColors(),
                modifier = Modifier.sekundTextField().fillMaxWidth(),
            )
            SekundButton(
                text = if (busy) "Checking…" else "Install",
                enabled = !busy && url.isNotBlank(),
                onClick = {
                    busy = true
                    result = null
                    scope.launch {
                        result = install(url.trim())
                        busy = false
                    }
                },
            )
            val shown = result
            if (shown != null) {
                Text(shown.message, style = Sekund.type.caption, color = if (shown.ok) colors.onCard else colors.error)
            }
        }
    }
}
