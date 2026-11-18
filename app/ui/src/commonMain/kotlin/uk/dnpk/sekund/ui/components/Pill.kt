package uk.dnpk.sekund.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import uk.dnpk.sekund.ui.theme.Sekund
import uk.dnpk.sekund.ui.theme.SekundColors

/** What a [Pill] is saying, which picks its colour. */
enum class PillTone {
    /** Nothing special: grey. */
    Neutral,
    /** Something live or highlighted, e.g. "Live" or a running timer: the accent colour. */
    Accent,
    Success,
    /** E.g. "Stale": data that's old but still shown. */
    Warning,
    /** E.g. "Offline". */
    Error,
    ;

    /** The colour of the pill's dot or icon (and, faintly, its background). */
    fun color(colors: SekundColors): Color = when (this) {
        Neutral -> colors.onCardMuted
        Accent -> colors.accent
        Success -> colors.success
        Warning -> colors.warning
        Error -> colors.error
    }
}

/**
 * A small rounded status label such as "Offline", "Stale" or "Live".
 *
 * The text stays in the normal text colour (so it's always readable); the tone shows in a
 * coloured dot (or [icon]) and a faint tint behind it.
 *
 * @param icon replaces the dot, e.g. `SekundIcons.WifiOff`.
 */
@Composable
fun Pill(
    text: String,
    modifier: Modifier = Modifier,
    tone: PillTone = PillTone.Neutral,
    icon: ImageVector? = null,
) {
    val colors = Sekund.theme.colors
    val toneColor = tone.color(colors)

    Row(
        modifier = modifier
            .background(toneColor.copy(alpha = 0.16f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = toneColor, modifier = Modifier.size(16.dp))
        } else {
            Box(modifier = Modifier.size(8.dp).background(toneColor, CircleShape))
        }
        Text(text, style = Sekund.type.label, color = colors.onCard, maxLines = 1)
    }
}
