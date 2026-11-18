package uk.dnpk.sekund.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import org.jetbrains.compose.resources.Font
import uk.dnpk.sekund.ui.resources.Res
import uk.dnpk.sekund.ui.resources.inter_bold
import uk.dnpk.sekund.ui.resources.inter_display_light
import uk.dnpk.sekund.ui.resources.inter_display_regular
import uk.dnpk.sekund.ui.resources.inter_medium
import uk.dnpk.sekund.ui.resources.inter_regular
import uk.dnpk.sekund.ui.resources.inter_semibold

/**
 * The bundled typefaces (files in composeResources/font, licence in FONT-LICENSE-Inter.txt).
 *
 * These are `@Composable` because Compose loads resource fonts while drawing, not up front.
 */
object SekundFonts {
    /** Inter: the text face for everything except the clock. */
    val inter: FontFamily
        @Composable
        get() = FontFamily(
            Font(Res.font.inter_regular, FontWeight.Normal),
            Font(Res.font.inter_medium, FontWeight.Medium),
            Font(Res.font.inter_semibold, FontWeight.SemiBold),
            Font(Res.font.inter_bold, FontWeight.Bold),
        )

    /** Inter Display: the same design drawn for very large sizes. Used for the clock. */
    val interDisplay: FontFamily
        @Composable
        get() = FontFamily(
            Font(Res.font.inter_display_light, FontWeight.Light),
            Font(Res.font.inter_display_regular, FontWeight.Normal),
        )
}
