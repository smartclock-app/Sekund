package uk.dnpk.sekund.plugins.declarative.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uk.dnpk.sekund.protocol.declarative.ViewDefinition
import uk.dnpk.sekund.ui.components.SekundCard

/** "Label  value" lines: the fixed `items` first, then one per row if `rowLabel` is set. */
@Composable
internal fun KeyValueView(view: ViewDefinition.KeyValue, context: ViewContext) {
    SekundCard(header = optionalHeader(context.text(view.title))) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (item in view.items) {
                LabelValueRow(context.text(item.label) ?: "", context.text(item.value) ?: "", Modifier.fillMaxWidth())
            }
            if (view.rowLabel != null) {
                for (row in context.data.rows) {
                    LabelValueRow(
                        context.rowText(view.rowLabel, row) ?: "",
                        context.rowText(view.rowValue, row) ?: "",
                        Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
