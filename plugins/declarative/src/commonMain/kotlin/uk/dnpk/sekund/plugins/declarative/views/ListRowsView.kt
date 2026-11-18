package uk.dnpk.sekund.plugins.declarative.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import uk.dnpk.sekund.protocol.declarative.ViewDefinition
import uk.dnpk.sekund.ui.components.ListRow
import uk.dnpk.sekund.ui.components.SekundCard
import uk.dnpk.sekund.ui.theme.Sekund

/** One [ListRow] per row (e.g. train departures), at most `maxRows`, under an optional card header. */
@Composable
internal fun ListRowsView(view: ViewDefinition.ListView, context: ViewContext) {
    SekundCard(header = optionalHeader(context.text(view.title))) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (context.data.rows.isEmpty()) {
                Text("Nothing to show", style = Sekund.type.body, color = Sekund.theme.colors.onCardMuted)
            }

            for (row in context.data.rows.take(view.maxRows)) {
                val title = context.rowText(view.rowTitle, row) ?: ""
                val icon = templateIcon(context.rowText(view.rowIcon, row))
                ListRow(
                    // ListRow only takes vector icons, so an emoji goes in front of the title instead.
                    title = if (icon is TemplateIcon.Glyph) "${icon.text}  $title" else title,
                    leadingIcon = (icon as? TemplateIcon.Vector)?.image,
                    subtitle = context.rowText(view.rowSubtitle, row)?.takeIf { it.isNotEmpty() },
                    trailingText = context.rowText(view.rowTrailing, row)?.takeIf { it.isNotEmpty() },
                )
            }
        }
    }
}

