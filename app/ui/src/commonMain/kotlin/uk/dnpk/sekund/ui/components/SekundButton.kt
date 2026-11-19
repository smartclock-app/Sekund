package uk.dnpk.sekund.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import uk.dnpk.sekund.ui.theme.Sekund

/** How loud a [SekundButton] is. Use one [Primary] per screen at most. */
enum class SekundButtonStyle {
    /** Filled with the accent colour: the main action ("Save", "Sign in"). */
    Primary,
    /** A soft tinted background: secondary actions ("Refresh", "Test"). */
    Tonal,
    /** Just accent-coloured text: the least important actions ("Cancel", "Remove"). */
    Text,
}

/**
 * Sekund's button, in three [styles][SekundButtonStyle]. It's taller than a phone button so
 * it's easy to hit on a wall-mounted touch screen.
 *
 * ```
 * SekundButton("Save", onClick = ::save)
 * SekundButton("Refresh", onClick = ::refresh, style = SekundButtonStyle.Tonal, icon = SekundIcons.Refresh)
 * ```
 */
@Composable
fun SekundButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: SekundButtonStyle = SekundButtonStyle.Primary,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val colors = Sekund.theme.colors
    val padding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
    // The ring is pill-shaped like the buttons; it shows while a remote or keyboard has focus here.
    val sizedModifier = modifier.sekundFocusRing(shape = RoundedCornerShape(50)).heightIn(min = 52.dp)

    // The same label for every style: optional icon, then the text.
    val label: @Composable () -> Unit = {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(text, style = Sekund.type.body.copy(fontWeight = Sekund.type.title.fontWeight))
    }

    when (style) {
        SekundButtonStyle.Primary -> Button(
            onClick = onClick,
            modifier = sizedModifier,
            enabled = enabled,
            contentPadding = padding,
            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
        ) { label() }

        SekundButtonStyle.Tonal -> Button(
            onClick = onClick,
            modifier = sizedModifier,
            enabled = enabled,
            contentPadding = padding,
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent.copy(alpha = 0.14f),
                contentColor = colors.onCard,
            ),
        ) { label() }

        SekundButtonStyle.Text -> TextButton(
            onClick = onClick,
            modifier = sizedModifier,
            enabled = enabled,
            contentPadding = padding,
            colors = ButtonDefaults.textButtonColors(contentColor = colors.accent),
        ) { label() }
    }
}
