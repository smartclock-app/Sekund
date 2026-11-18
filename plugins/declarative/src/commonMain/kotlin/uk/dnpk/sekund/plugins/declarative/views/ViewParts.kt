package uk.dnpk.sekund.plugins.declarative.views

// Small pieces shared by several of the view templates.

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import uk.dnpk.sekund.ui.components.CardHeader
import uk.dnpk.sekund.ui.icons.SekundIcons
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * What a filled-in `icon` template turned out to be. Definitions can name a bundled icon
 * (`"rainy"`, see `SekundIcons.names`) or, as older definitions do, give an emoji or any short text.
 */
internal sealed class TemplateIcon {
    /** One of Sekund's own icons, drawn in the text colour like the built-in widgets. */
    data class Vector(val image: ImageVector) : TemplateIcon()

    /** Anything else (usually an emoji), drawn as text. */
    data class Glyph(val text: String) : TemplateIcon()
}

/** Turns filled-in icon [text] into a [TemplateIcon]; null when there's nothing to draw. */
@Composable
internal fun templateIcon(text: String?): TemplateIcon? {
    if (text.isNullOrBlank()) return null
    val vector = SekundIcons.named(text)
    return if (vector != null) TemplateIcon.Vector(vector) else TemplateIcon.Glyph(text.trim())
}

/**
 * One "label  value" line, used by `keyValue` and the smaller lines under a `stat`: the label muted
 * on the left, the value on the right.
 */
@Composable
internal fun LabelValueRow(label: String, value: String, modifier: Modifier = Modifier) {
    val type = Sekund.type
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Sekund.theme.spacing),
    ) {
        Text(
            label,
            style = type.body,
            color = Sekund.theme.colors.onCardMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(value, style = type.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
    }
}

/** A text style for [TemplateIcon.Glyph]s, the same size as the text beside them. */
internal fun glyphStyle(beside: TextStyle): TextStyle = beside.copy(fontWeight = FontWeight.Normal)

/** A [CardHeader] for [title], or no header at all when the definition has no title. */
internal fun optionalHeader(title: String?): (@Composable () -> Unit)? {
    if (title.isNullOrEmpty()) return null
    return { CardHeader(title) }
}
