package uk.dnpk.sekund.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import uk.dnpk.sekund.ui.icons.SekundIcons
import uk.dnpk.sekund.ui.theme.Sekund
import uk.dnpk.sekund.ui.theme.SekundColors

/** The four flavours of [MessageCard]. Each has its own colour and icon. */
enum class MessageKind {
    /** Neutral news: "Loading…", "No calendars chosen". */
    Info,
    /** Something needs attention but still works: "Alexa is slow to respond". */
    Warning,
    /** Something is broken: "Weather couldn't start". */
    Error,
    /** Something worked: "Saved". */
    Success,
    ;

    fun color(colors: SekundColors): Color = when (this) {
        Info -> colors.accent
        Warning -> colors.warning
        Error -> colors.error
        Success -> colors.success
    }

    val icon: ImageVector
        @Composable get() = when (this) {
            Info -> SekundIcons.Info
            Warning -> SekundIcons.Warning
            Error -> SekundIcons.Error
            Success -> SekundIcons.Success
        }
}

/**
 * A card with a coloured icon, a title and an optional message, for status, problems and
 * empty states.
 *
 * ```
 * MessageCard("Weather couldn't start", message = "Check the API key", kind = MessageKind.Error)
 * ```
 *
 * @param barColor overrides the kind's colour. Kept so older callers still compile; prefer [kind].
 */
@Composable
fun MessageCard(
    title: String,
    message: String? = null,
    kind: MessageKind = MessageKind.Info,
    modifier: Modifier = Modifier,
    barColor: Color? = null,
) {
    val colors = Sekund.theme.colors
    val tint = barColor ?: kind.color(colors)

    SekundCard(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(kind.icon, contentDescription = kind.name, tint = tint, modifier = Modifier.size(28.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = Sekund.type.title)
                if (message != null) {
                    Text(message, style = Sekund.type.body, color = colors.onCardMuted)
                }
            }
        }
    }
}
