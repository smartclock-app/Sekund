package uk.dnpk.sekund.plugins.slideshow

import uk.dnpk.sekund.sdk.theme.NumberToken

/** The slideshow's own theme tokens, registered in [SlideshowPlugin] and editable in Settings → Appearance. */
object SlideshowTokens {
    /**
     * How dark the shade behind the clock is, as a percentage of the theme's `photoScrim` colour:
     * 100 is normal, 0 is no shade, 200 is twice as dark (for very bright photos).
     */
    val ScrimStrength = NumberToken(
        name = "slideshow.scrimStrength",
        label = "Slideshow: shade behind the clock (%)",
        light = 100,
        dark = 100,
        min = 0,
        max = 200,
    )

    val all = listOf(ScrimStrength)
}
