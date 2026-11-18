// :app:ui: the design system: theme tokens and reusable components (Card, FittedText, ...).
// Used by the shell and by plugins (through :app:sdk).
plugins {
    id("sekund.compose-library")
}

kotlin {
    android {
        // Lets the bundled fonts (composeResources/font) be packaged on Android.
        androidResources {
            enable = true
        }
    }
}

// The generated `Res` class (used to load the bundled fonts in SekundFonts).
compose.resources {
    packageOfResClass = "uk.dnpk.sekund.ui.resources"
}
