package uk.dnpk.sekund.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * The rounded card most sidebar content sits in. Text and icons inside it automatically use the
 * card text colour.
 *
 * In the light theme the card floats on a soft shadow; in the dark theme shadows don't show,
 * so an [elevated] card uses the lighter `cardElevated` colour instead.
 *
 * ```
 * SekundCard(header = { CardHeader("Calendar", icon = SekundIcons.Calendar) }) {
 *     Text("Dentist at 3pm")
 * }
 * ```
 *
 * @param padded false for content that should reach the edges (e.g. a photo). The header, if
 *   any, is still padded.
 * @param elevated true for a card drawn on top of another card or panel (dialogs, menus).
 * @param header an optional line above the content, usually a [CardHeader].
 */
@Composable
fun SekundCard(
    modifier: Modifier = Modifier,
    padded: Boolean = true,
    elevated: Boolean = false,
    header: (@Composable () -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val theme = Sekund.theme
    val colors = theme.colors
    val shape = RoundedCornerShape(theme.cardRadius)

    // Light: shadow (bigger when elevated). Dark: no shadow, colour does the work.
    val shadow = when {
        colors.isDark -> 0.dp
        elevated -> theme.cardShadow * 2
        else -> theme.cardShadow
    }
    val background = if (elevated) colors.cardElevated else colors.card

    val cardModifier = modifier
        .fillMaxWidth()
        // shadow() also clips the content to the rounded shape.
        .shadow(elevation = shadow, shape = shape, clip = true)
        .background(background, shape)

    CompositionLocalProvider(LocalContentColor provides colors.onCard) {
        if (header == null) {
            val boxModifier = if (padded) cardModifier.padding(theme.cardPadding) else cardModifier
            Box(modifier = boxModifier, content = content)
        } else {
            Column(modifier = cardModifier) {
                // The header always gets padding; underneath, only the content follows `padded`.
                Box(
                    modifier = Modifier.padding(
                        start = theme.cardPadding,
                        end = theme.cardPadding,
                        top = theme.cardPadding,
                        bottom = if (padded) 12.dp else theme.cardPadding,
                    ),
                ) {
                    header()
                }
                val contentModifier = if (padded) {
                    Modifier.padding(start = theme.cardPadding, end = theme.cardPadding, bottom = theme.cardPadding)
                } else {
                    Modifier
                }
                Box(modifier = contentModifier, content = content)
            }
        }
    }
}
