package uk.dnpk.sekund.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Every colour the app uses, by role rather than by hue (so "card", not "white").
 *
 * The two ready-made sets are [SekundPalettes.Light] (the default) and [SekundPalettes.Dark].
 * Screens and plugins read these through `Sekund.theme.colors`, never with hard-coded `Color(0x…)`,
 * so switching between light and dark mode recolours everything.
 *
 * "onX" means "text or icons drawn on top of X", e.g. [onCard] is the text colour inside a card.
 */
data class SekundColors(
    /** True for the dark palette. Lets a component choose e.g. whether to draw a shadow. */
    val isDark: Boolean,

    /** Behind everything: the screen itself. */
    val background: Color,
    val onBackground: Color,

    /** The large rounded panel the clock face sits on (the main zone). */
    val surfaceTint: Color,

    /** Cards in the sidebar and the menus. */
    val card: Color,
    /** A card that sits on top of another surface, e.g. a dialog over the shell. */
    val cardElevated: Color,
    val onCard: Color,
    /** Secondary text inside a card: subtitles, times, labels. */
    val onCardMuted: Color,
    /** Thin dividers and card borders. */
    val outline: Color,

    /** The one highlight colour: buttons, progress bars, "today". */
    val accent: Color,
    val onAccent: Color,

    val success: Color,
    val warning: Color,
    val error: Color,

    /** Darkens what's behind a menu or overlay. Already partly transparent. */
    val scrim: Color,
    /** Text drawn straight onto a photo (the slideshow clock face). */
    val onPhoto: Color,
    /** The gradient behind [onPhoto] text so it stays readable on bright photos. Partly transparent. */
    val photoScrim: Color,

    /** The outline around whatever has focus when using a TV remote or the keyboard. */
    val focusRing: Color,
)
