package uk.dnpk.sekund.plugins.declarative.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uk.dnpk.sekund.protocol.declarative.ViewDefinition
import uk.dnpk.sekund.ui.components.SekundCard
import uk.dnpk.sekund.ui.theme.Sekund
import kotlin.math.roundToInt

/** A label and a rounded bar filled to value / max (e.g. budget spent), with the percentage. */
@Composable
internal fun ProgressView(view: ViewDefinition.Progress, context: ViewContext) {
    val value = context.number(view.value) ?: 0.0
    val max = context.number(view.max) ?: 1.0
    val fraction = if (max <= 0.0) 0f else (value / max).toFloat().coerceIn(0f, 1f)
    val colors = Sekund.theme.colors
    val type = Sekund.type

    SekundCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    context.text(view.label) ?: "",
                    style = type.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text("${(fraction * 100).roundToInt()}%", style = type.caption, color = colors.onCardMuted)
            }
            LinearProgressIndicator(
                progress = { fraction },
                color = colors.accent,
                trackColor = colors.outline,
                strokeCap = StrokeCap.Round,
                // No gap or end dot: one plain rounded bar, like the rest of the UI.
                gapSize = 0.dp,
                drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
            )
            val detail = context.text(view.detail)
            if (!detail.isNullOrEmpty()) Text(detail, style = type.caption, color = colors.onCardMuted)
        }
    }
}
