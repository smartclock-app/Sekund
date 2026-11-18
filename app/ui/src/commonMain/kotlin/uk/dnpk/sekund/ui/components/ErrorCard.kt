package uk.dnpk.sekund.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Shorthand for `MessageCard(kind = MessageKind.Error)`: for something that's broken.
 */
@Composable
fun ErrorCard(title: String, message: String? = null, modifier: Modifier = Modifier) {
    MessageCard(title = title, message = message, kind = MessageKind.Error, modifier = modifier)
}
