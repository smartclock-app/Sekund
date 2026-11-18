package uk.dnpk.sekund.runtime.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import uk.dnpk.sekund.ui.theme.SekundColors
import uk.dnpk.sekund.ui.theme.SekundThemeTokens

/**
 * One of Sekund's own colour tokens: its name in config.json, its label in Settings, and how to read
 * it from / write it into a [SekundColors]. (Written out by hand for each colour rather than found by
 * reflection, so renaming a colour is a compile error here instead of a silent bug.)
 */
class CoreColorToken(
    val name: String,
    val label: String,
    val read: (SekundColors) -> Color,
    val write: (SekundColors, Color) -> SekundColors,
)

/**
 * One of Sekund's own size tokens. Sizes are the same in light and dark mode.
 *
 * @property isScale true for multipliers like 1.25 (text size); false for sizes in dp (whole numbers).
 * @property min the smallest value allowed. [max] the largest.
 */
class CoreSizeToken(
    val name: String,
    val label: String,
    val isScale: Boolean,
    val min: Float,
    val max: Float,
    val read: (SekundThemeTokens) -> Float,
    val write: (SekundThemeTokens, Float) -> SekundThemeTokens,
)

/** Every token Sekund itself defines, in the order Settings shows them. */
object CoreThemeTokens {
    val colors: List<CoreColorToken> = listOf(
        CoreColorToken("background", "Background", { c -> c.background }, { c, v -> c.copy(background = v) }),
        CoreColorToken("onBackground", "Text on the background", { c -> c.onBackground }, { c, v -> c.copy(onBackground = v) }),
        CoreColorToken("surfaceTint", "Clock panel", { c -> c.surfaceTint }, { c, v -> c.copy(surfaceTint = v) }),
        CoreColorToken("card", "Cards", { c -> c.card }, { c, v -> c.copy(card = v) }),
        CoreColorToken("cardElevated", "Raised cards and dialogs", { c -> c.cardElevated }, { c, v -> c.copy(cardElevated = v) }),
        CoreColorToken("onCard", "Text on cards", { c -> c.onCard }, { c, v -> c.copy(onCard = v) }),
        CoreColorToken("onCardMuted", "Secondary text on cards", { c -> c.onCardMuted }, { c, v -> c.copy(onCardMuted = v) }),
        CoreColorToken("outline", "Dividers and borders", { c -> c.outline }, { c, v -> c.copy(outline = v) }),
        CoreColorToken("accent", "Accent", { c -> c.accent }, { c, v -> c.copy(accent = v) }),
        CoreColorToken("onAccent", "Text on the accent", { c -> c.onAccent }, { c, v -> c.copy(onAccent = v) }),
        CoreColorToken("success", "Success", { c -> c.success }, { c, v -> c.copy(success = v) }),
        CoreColorToken("warning", "Warning", { c -> c.warning }, { c, v -> c.copy(warning = v) }),
        CoreColorToken("error", "Error", { c -> c.error }, { c, v -> c.copy(error = v) }),
        CoreColorToken("scrim", "Behind menus", { c -> c.scrim }, { c, v -> c.copy(scrim = v) }),
        CoreColorToken("onPhoto", "Text on photos", { c -> c.onPhoto }, { c, v -> c.copy(onPhoto = v) }),
        CoreColorToken("photoScrim", "Shade behind text on photos", { c -> c.photoScrim }, { c, v -> c.copy(photoScrim = v) }),
        CoreColorToken("focusRing", "Focus outline (TV remote)", { c -> c.focusRing }, { c, v -> c.copy(focusRing = v) }),
    )

    val sizes: List<CoreSizeToken> = listOf(
        CoreSizeToken("cardRadius", "Card corner radius (dp)", isScale = false, min = 0f, max = 64f, { t -> t.cardRadius.value }, { t, v -> t.copy(cardRadius = v.dp) }),
        CoreSizeToken("cardPadding", "Space inside cards (dp)", isScale = false, min = 0f, max = 64f, { t -> t.cardPadding.value }, { t, v -> t.copy(cardPadding = v.dp) }),
        CoreSizeToken("spacing", "Space between cards (dp)", isScale = false, min = 0f, max = 64f, { t -> t.spacing.value }, { t, v -> t.copy(spacing = v.dp) }),
        CoreSizeToken("panelRadius", "Clock panel corner radius (dp)", isScale = false, min = 0f, max = 96f, { t -> t.panelRadius.value }, { t, v -> t.copy(panelRadius = v.dp) }),
        CoreSizeToken("cardShadow", "Card shadow, light mode (dp)", isScale = false, min = 0f, max = 32f, { t -> t.cardShadow.value }, { t, v -> t.copy(cardShadow = v.dp) }),
        CoreSizeToken("clockScale", "Clock size", isScale = true, min = 0.5f, max = 3f, { t -> t.clockScale }, { t, v -> t.copy(clockScale = v) }),
        CoreSizeToken("fontScale", "Text size", isScale = true, min = 0.5f, max = 3f, { t -> t.fontScale }, { t, v -> t.copy(fontScale = v) }),
    )

    fun color(name: String): CoreColorToken? = colors.firstOrNull { token -> token.name == name }

    fun size(name: String): CoreSizeToken? = sizes.firstOrNull { token -> token.name == name }
}
