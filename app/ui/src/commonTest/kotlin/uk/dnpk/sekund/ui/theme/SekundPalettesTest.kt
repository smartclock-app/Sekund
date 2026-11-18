package uk.dnpk.sekund.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Every text colour must be readable on the surface it's drawn on, in both palettes.
 * Uses the WCAG contrast ratio: 1:1 (no contrast) to 21:1 (black on white); 4.5:1 is the AA level.
 */
class SekundPalettesTest {

    @Test
    fun lightPaletteTextIsReadable() = checkReadable("Light", SekundPalettes.Light)

    @Test
    fun darkPaletteTextIsReadable() = checkReadable("Dark", SekundPalettes.Dark)

    private fun checkReadable(name: String, colors: SekundColors) {
        // Pairs of (what's being checked, text colour, background colour).
        val pairs = listOf(
            Triple("onBackground on background", colors.onBackground, colors.background),
            Triple("onBackground on surfaceTint", colors.onBackground, colors.surfaceTint),
            Triple("onCard on card", colors.onCard, colors.card),
            Triple("onCard on cardElevated", colors.onCard, colors.cardElevated),
            Triple("onCardMuted on card", colors.onCardMuted, colors.card),
            Triple("onCardMuted on cardElevated", colors.onCardMuted, colors.cardElevated),
            Triple("onCardMuted on background", colors.onCardMuted, colors.background),
            Triple("accent on card", colors.accent, colors.card),
            Triple("onAccent on accent", colors.onAccent, colors.accent),
            Triple("success on card", colors.success, colors.card),
            Triple("warning on card", colors.warning, colors.card),
            Triple("error on card", colors.error, colors.card),
        )
        for ((what, text, background) in pairs) {
            val ratio = contrastRatio(text, background)
            assertTrue(ratio >= 4.5, "$name palette: $what has contrast $ratio, needs at least 4.5")
        }
    }

    private fun contrastRatio(a: Color, b: Color): Double {
        val lighter = maxOf(a.luminance(), b.luminance())
        val darker = minOf(a.luminance(), b.luminance())
        return (lighter + 0.05) / (darker + 0.05)
    }
}
