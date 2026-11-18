package uk.dnpk.sekund.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * The small heading at the top of a card, Echo Show style: a little icon and a muted, uppercase
 * label ("CALENDAR"), with optional content on the right (e.g. a [Pill] or "Updated 2m ago").
 *
 * Usually passed as [SekundCard]'s `header`.
 *
 * @param title shown in upper case; pass it in normal case.
 * @param icon an optional icon from `SekundIcons`.
 * @param trailing optional content at the far right of the line.
 */
@Composable
fun CardHeader(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val muted = Sekund.theme.colors.onCardMuted
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = muted, modifier = Modifier.size(18.dp))
        }
        Text(
            text = title.uppercase(),
            style = Sekund.type.label,
            color = muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Box { trailing() }
        }
    }
}
