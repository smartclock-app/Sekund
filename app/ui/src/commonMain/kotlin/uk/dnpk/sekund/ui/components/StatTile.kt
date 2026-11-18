package uk.dnpk.sekund.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * One big number with its unit and a label, e.g. the temperature:
 *
 * ```
 *  ☀  21°C
 *     London
 * ```
 *
 * It has no card of its own, so put it inside a [SekundCard] (or a row of them).
 *
 * @param value the number, already formatted ("21", "7.5").
 * @param unit an optional smaller unit drawn after the value ("°C", "km/h").
 * @param label an optional muted line underneath.
 * @param icon an optional icon to the left, sized to match the value.
 * @param valueStyle the value's text style; defaults to `Sekund.type.display`. Pass a bigger one
 *   where there's room, e.g. in the main panel.
 */
@Composable
fun StatTile(
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    label: String? = null,
    icon: ImageVector? = null,
    valueStyle: TextStyle = Sekund.type.display,
) {
    val colors = Sekund.theme.colors
    val type = Sekund.type

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(48.dp))
        }
        Column {
            // The unit sits on the same baseline as the value, just smaller.
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, style = valueStyle, maxLines = 1, modifier = Modifier.alignByBaseline())
                if (unit != null) {
                    Text(
                        unit,
                        style = type.title,
                        color = colors.onCardMuted,
                        maxLines = 1,
                        modifier = Modifier.alignByBaseline().padding(start = 4.dp),
                    )
                }
            }
            if (label != null) {
                Text(label, style = type.caption, color = colors.onCardMuted, maxLines = 1)
            }
        }
    }
}
