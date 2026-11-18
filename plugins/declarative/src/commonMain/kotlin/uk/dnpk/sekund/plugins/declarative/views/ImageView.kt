package uk.dnpk.sekund.plugins.declarative.views

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import uk.dnpk.sekund.protocol.declarative.ViewDefinition
import uk.dnpk.sekund.ui.components.SekundCard
import uk.dnpk.sekund.ui.theme.Sekund

/** A picture reaching the card's edges, with an optional caption. The picture is downloaded in the background. */
@Composable
internal fun ImageView(view: ViewDefinition.Image, context: ViewContext) {
    val url = context.text(view.url) ?: ""
    // produceState ≈ a React useEffect that sets state: runs the block again whenever `url` changes.
    val result by produceState<ImageResult>(ImageResult.Loading, url) {
        value = context.images.load(url)
    }
    val colors = Sekund.theme.colors
    val padding = Modifier.padding(Sekund.theme.cardPadding)
    val caption = context.text(view.caption)

    SekundCard(padded = false) {
        Column {
            when (val current = result) {
                ImageResult.Loading -> Text("Loading…", style = Sekund.type.body, color = colors.onCardMuted, modifier = padding)
                is ImageResult.Failed -> Text(current.message, style = Sekund.type.body, color = colors.error, modifier = padding)
                is ImageResult.Loaded -> Image(
                    bitmap = current.bitmap,
                    contentDescription = caption,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (!caption.isNullOrEmpty()) Text(caption, style = Sekund.type.caption, color = colors.onCardMuted, modifier = padding)
        }
    }
}

/** Where an image download has got to. */
sealed class ImageResult {
    data object Loading : ImageResult()

    data class Loaded(val bitmap: ImageBitmap) : ImageResult()

    data class Failed(val message: String) : ImageResult()
}
