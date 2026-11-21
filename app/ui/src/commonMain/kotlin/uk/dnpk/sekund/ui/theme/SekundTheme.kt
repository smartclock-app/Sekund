package uk.dnpk.sekund.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import uk.dnpk.sekund.ui.components.FocusVisibility
import uk.dnpk.sekund.ui.components.LocalFocusVisibility

private val LocalSekundTheme = staticCompositionLocalOf { SekundThemeTokens() }
private val LocalSekundTypography = staticCompositionLocalOf<SekundTypography> {
    error("Sekund.type was read outside SekundTheme { }")
}

/** Read the current theme: `Sekund.theme.colors.card`, `Sekund.type.title`. */
object Sekund {
    /** Colours, sizes and spacing. */
    val theme: SekundThemeTokens
        @Composable
        get() = LocalSekundTheme.current

    /** The text styles (see [SekundTypography]). */
    val type: SekundTypography
        @Composable
        get() = LocalSekundTypography.current
}

/**
 * Makes [tokens] available to everything inside [content] (like a React context provider).
 *
 * It also sets up Material 3 with matching colours and fonts, so plain Material components
 * (`Text`, `Button`, `Switch`, …) follow the theme and the light/dark mode without extra work.
 */
@Composable
fun SekundTheme(
    tokens: SekundThemeTokens = SekundThemeTokens(),
    // One focus-ring state for everything inside, kept when the theme changes. Tests pass their own.
    focusVisibility: FocusVisibility = remember { FocusVisibility() },
    content: @Composable () -> Unit,
) {
    val colors = tokens.colors
    val materialColors = if (colors.isDark) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.background,
            onBackground = colors.onBackground,
            surface = colors.card,
            onSurface = colors.onCard,
            onSurfaceVariant = colors.onCardMuted,
            outline = colors.outline,
            error = colors.error,
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.background,
            onBackground = colors.onBackground,
            surface = colors.card,
            onSurface = colors.onCard,
            onSurfaceVariant = colors.onCardMuted,
            outline = colors.outline,
            error = colors.error,
        )
    }

    val type = sekundTypography(tokens.fontScale)
    // Material components pick their text style from these slots; map ours onto them.
    val materialType = Typography(
        displayLarge = type.display,
        headlineMedium = type.headline,
        titleLarge = type.headline,
        titleMedium = type.title,
        bodyLarge = type.body,
        bodyMedium = type.body,
        bodySmall = type.caption,
        labelLarge = type.title.copy(fontSize = type.body.fontSize),
        labelMedium = type.caption,
        labelSmall = type.label,
    )

    CompositionLocalProvider(
        LocalSekundTheme provides tokens,
        LocalSekundTypography provides type,
        LocalFocusVisibility provides focusVisibility,
    ) {
        MaterialTheme(colorScheme = materialColors, typography = materialType, content = content)
    }
}
