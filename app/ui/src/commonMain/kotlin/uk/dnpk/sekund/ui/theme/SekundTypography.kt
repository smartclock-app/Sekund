package uk.dnpk.sekund.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * The type scale: a small, fixed set of text styles so every screen looks related.
 * Read them with `Sekund.type.title` and pass to `Text(style = …)`.
 *
 * Sizes are larger than a phone app's because Sekund is read from across a room.
 * None of these set a colour: the colour comes from where the text sits (card, background, …).
 */
data class SekundTypography(
    /**
     * The clock digits. Clock faces usually work out their own font size from the space
     * they have and use `clock.copy(fontSize = …)`; the figures are tabular, so the time
     * doesn't wobble sideways as digits change.
     */
    val clock: TextStyle,
    /** Big numbers and headline values, e.g. the temperature. */
    val display: TextStyle,
    /** Screen titles and the date under the clock. */
    val headline: TextStyle,
    /** Card titles and the main line of a list row. */
    val title: TextStyle,
    /** Ordinary text. */
    val body: TextStyle,
    /** Small uppercase labels such as card headers ("CALENDAR"). */
    val label: TextStyle,
    /** The smallest text: times, footnotes, secondary details. */
    val caption: TextStyle,
)

/**
 * Builds the type scale with the bundled fonts.
 *
 * @param fontScale multiplies every size (1.0 = normal), from the theme's `fontScale` token.
 */
@Composable
fun sekundTypography(fontScale: Float): SekundTypography {
    val text = SekundFonts.inter
    val display = SekundFonts.interDisplay

    // A small helper so each line below reads as "size, weight".
    fun style(size: Int, weight: FontWeight, letterSpacing: TextUnit = TextUnit.Unspecified): TextStyle =
        TextStyle(fontFamily = text, fontSize = (size * fontScale).sp, fontWeight = weight, letterSpacing = letterSpacing)

    return SekundTypography(
        clock = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Light,
            fontSize = (140 * fontScale).sp,
            fontFeatureSettings = "tnum",      // tabular (equal-width) digits
            letterSpacing = (-0.02).em,
        ),
        display = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Normal,
            fontSize = (52 * fontScale).sp,
            fontFeatureSettings = "tnum",
        ),
        headline = style(30, FontWeight.SemiBold),
        title = style(21, FontWeight.SemiBold),
        body = style(18, FontWeight.Normal),
        label = style(13, FontWeight.SemiBold, letterSpacing = 0.08.em),
        caption = style(15, FontWeight.Medium),
    )
}
