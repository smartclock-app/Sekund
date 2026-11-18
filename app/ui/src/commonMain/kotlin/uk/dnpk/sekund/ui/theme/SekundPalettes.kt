package uk.dnpk.sekund.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * The built-in colour sets. Light is the default; dark is for night time or dim rooms.
 *
 * Text colours are chosen so every "onX" colour has at least a 4.5:1 contrast ratio against
 * its background (the WCAG AA level for normal text). `SekundPalettesTest` checks this, so
 * a tweak here that makes text hard to read fails the build.
 */
object SekundPalettes {
    /** Warm off-white screen with white cards and near-black text. */
    val Light = SekundColors(
        isDark = false,
        background = Color(0xFFF5F3EF),
        onBackground = Color(0xFF1B1C1E),
        surfaceTint = Color(0xFFEBE7E0),
        card = Color(0xFFFFFFFF),
        cardElevated = Color(0xFFFFFFFF),
        onCard = Color(0xFF1B1C1E),
        onCardMuted = Color(0xFF6B6F76),
        outline = Color(0xFFE3DFD8),
        accent = Color(0xFF2563EB),
        onAccent = Color(0xFFFFFFFF),
        success = Color(0xFF2E7D32),
        warning = Color(0xFF9A5B00),
        error = Color(0xFFC62828),
        scrim = Color(0x73000000),
        onPhoto = Color(0xFFFFFFFF),
        photoScrim = Color(0x8C000000),
        focusRing = Color(0xFF2563EB),
    )

    /** Near-black screen with charcoal cards and soft white text. */
    val Dark = SekundColors(
        isDark = true,
        background = Color(0xFF0E1013),
        onBackground = Color(0xFFECEDEF),
        surfaceTint = Color(0xFF15181C),
        card = Color(0xFF1A1D22),
        cardElevated = Color(0xFF22262C),
        onCard = Color(0xFFECEDEF),
        onCardMuted = Color(0xFF9AA0A8),
        outline = Color(0xFF2C3036),
        accent = Color(0xFF6EA0FF),
        onAccent = Color(0xFF0E1013),
        success = Color(0xFF6FCF7F),
        warning = Color(0xFFF2B24C),
        error = Color(0xFFFF7A7A),
        scrim = Color(0x99000000),
        onPhoto = Color(0xFFFFFFFF),
        photoScrim = Color(0x8C000000),
        focusRing = Color(0xFF8DB4FF),
    )
}
