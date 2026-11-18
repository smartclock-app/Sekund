package uk.dnpk.sekund.plugins.declarative.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uk.dnpk.sekund.protocol.declarative.ViewDefinition
import uk.dnpk.sekund.ui.components.SekundCard
import uk.dnpk.sekund.ui.components.StatTile
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * A big value (e.g. the temperature) with an icon and label, and smaller "label  value" lines
 * underneath. Drawn with the same [StatTile] the built-in widgets use.
 *
 * @param large true in the main panel, where the value is drawn half as big again.
 */
@Composable
internal fun StatView(view: ViewDefinition.Stat, context: ViewContext, large: Boolean) {
    val display = Sekund.type.display
    val valueStyle = if (large) display.copy(fontSize = display.fontSize * 1.5f) else display
    val icon = templateIcon(context.text(view.icon))
    val label = context.text(view.label)?.takeIf { it.isNotEmpty() }

    SekundCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (icon) {
                is TemplateIcon.Vector -> StatTile(
                    value = context.text(view.value) ?: "",
                    label = label,
                    icon = icon.image,
                    valueStyle = valueStyle,
                )
                // StatTile only takes vector icons, so an emoji sits beside it as text.
                is TemplateIcon.Glyph -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(icon.text, style = glyphStyle(valueStyle))
                    StatTile(value = context.text(view.value) ?: "", label = label, valueStyle = valueStyle)
                }
                null -> StatTile(value = context.text(view.value) ?: "", label = label, valueStyle = valueStyle)
            }

            if (view.secondary.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (line in view.secondary) {
                        LabelValueRow(
                            label = context.text(line.label) ?: "",
                            value = context.text(line.value) ?: "",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
