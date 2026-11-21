package uk.dnpk.sekund.plugins.slideshow

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap
import uk.dnpk.sekund.sdk.actions.HasActions
import uk.dnpk.sekund.sdk.actions.PluginAction
import uk.dnpk.sekund.sdk.clock.ClockFace
import uk.dnpk.sekund.sdk.clock.DigitalClock
import uk.dnpk.sekund.sdk.context.InstanceContext
import uk.dnpk.sekund.sdk.theme.pluginToken
import uk.dnpk.sekund.ui.components.ErrorCard
import uk.dnpk.sekund.ui.theme.Sekund

/**
 * Photos filling the main square, with the time and date on a dark gradient along the bottom. Photos
 * crossfade into each other. Offers a "skip" action (`<instanceId>.skip`).
 */
class SlideshowFace(private val context: InstanceContext<SlideshowSettings>) : ClockFace, HasActions {
    private val player = SlideshowPlayer(context)

    /** Photos fill the whole main panel, edge to edge, with its rounded corners. */
    override val fillsPanel: Boolean = true

    override val actions = listOf(PluginAction("skip", "Show the next photo") { player.skip() })

    @Composable
    override fun Content() {
        val shown by player.shown.collectAsState()
        val problem by player.problem.collectAsState()
        val picture = decoded(shown)
        val colors = Sekund.theme.colors

        // Until the first photo arrives the panel's own tint shows through.
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            // Crossfade ≈ a CSS opacity transition between the old and new photo.
            Crossfade(targetState = picture, animationSpec = tween(durationMillis = 1200)) { image ->
                if (image != null) {
                    Image(bitmap = image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }

            // No photo to show and a reason why: say so in an error card. (Once a photo has loaded, a later
            // failure just keeps showing it.)
            val note = problem
            if (picture == null && note != null) {
                ErrorCard(
                    title = "Photos couldn't load",
                    message = note,
                    modifier = Modifier.align(Alignment.Center).padding(maxWidth * 0.05f),
                )
            }

            TimeOverlay(width = maxWidth, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }

    /**
     * Turns the shown photo's bytes into a picture, off the main thread. Keeps the previous picture
     * while the next decodes, and if a photo can't be decoded.
     */
    @Composable
    private fun decoded(shown: ShownPhoto?): ImageBitmap? {
        val state = produceState<ImageBitmap?>(initialValue = null, shown) {
            if (shown == null) return@produceState
            try {
                value = withContext(Dispatchers.Default) { shown.bytes.decodeToImageBitmap() }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                context.log.warn("Couldn't decode photo ${shown.key}", error)
            }
        }
        return state.value
    }

    /** The shared [DigitalClock] in the photo text colour, on the photo scrim gradient fading up to clear. */
    @Composable
    private fun TimeOverlay(width: Dp, modifier: Modifier) {
        val theme = Sekund.theme
        // The theme's photo scrim, made stronger or weaker by the slideshow's own token.
        val strength = Sekund.pluginToken(SlideshowTokens.ScrimStrength) / 100f
        val baseScrim = theme.colors.photoScrim
        val scrim = baseScrim.copy(alpha = (baseScrim.alpha * strength).coerceAtMost(1f))

        // Clear at the top, the scrim in the middle, and a bit darker at the very bottom.
        val gradient = Brush.verticalGradient(
            listOf(Color.Transparent, scrim, scrim.copy(alpha = (scrim.alpha * 1.4f).coerceAtMost(1f))),
        )
        Box(
            modifier = modifier.fillMaxWidth().background(gradient).padding(top = width * 0.08f, bottom = width * 0.04f),
            contentAlignment = Alignment.Center,
        ) {
            DigitalClock(time = context.time, timeSize = width * 0.2f * theme.clockScale, color = theme.colors.onPhoto)
        }
    }
}
