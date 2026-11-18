package uk.dnpk.sekund.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * One line in a list inside a card: a calendar event, a show, a setting.
 *
 * ```
 *  ▌ Dentist                 3:00pm
 *  ▌ High Street surgery
 * ```
 *
 * @param subtitle an optional second, muted line.
 * @param subtitleColor colours the subtitle instead of the muted text colour, e.g. to highlight today.
 * @param trailingText optional muted text on the right, e.g. a time.
 * @param leadingColor draws a thin coloured bar on the left (e.g. the calendar's colour).
 * @param leadingIcon draws an icon on the left instead; ignored if [leadingColor] is set.
 * @param onClick makes the row tappable (and gives it a bit more height for fingers and TV remotes).
 */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleColor: Color? = null,
    trailingText: String? = null,
    leadingColor: Color? = null,
    leadingIcon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = Sekund.theme.colors
    var rowModifier = modifier.fillMaxWidth()
    if (onClick != null) {
        rowModifier = rowModifier.clickable(onClick = onClick).padding(vertical = 8.dp)
    }

    Row(
        // IntrinsicSize.Min lets the colour bar stretch to the height of the text next to it.
        modifier = rowModifier.height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when {
            leadingColor != null -> Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(leadingColor, RoundedCornerShape(2.dp)),
            )
            leadingIcon != null -> Icon(
                leadingIcon,
                contentDescription = null,
                tint = colors.onCardMuted,
                modifier = Modifier.size(24.dp),
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = Sekund.type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = Sekund.type.caption,
                    color = subtitleColor ?: colors.onCardMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (trailingText != null) {
            Text(trailingText, style = Sekund.type.caption, color = colors.onCardMuted, maxLines = 1)
        }
    }
}
