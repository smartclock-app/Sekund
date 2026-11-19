package uk.dnpk.sekund.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.alexzhirkevich.qrose.options.QrBrush
import io.github.alexzhirkevich.qrose.options.solid
import io.github.alexzhirkevich.qrose.rememberQrCodePainter

/**
 * A square QR code for [data] (usually a link), [size] wide including its white border.
 *
 * It's always black on white, even in dark mode: many phone cameras can't read light-on-dark codes.
 * The white border (the "quiet zone") is what lets the camera find the code's edges.
 *
 * ```
 * QrCode("https://example.org/device", size = 160.dp)
 * ```
 *
 * @param description read out by screen readers instead of the (meaningless) pattern.
 */
@Composable
fun QrCode(
    data: String,
    size: Dp,
    modifier: Modifier = Modifier,
    description: String? = "QR code",
) {
    val painter = rememberQrCodePainter(data) {
        colors {
            dark = QrBrush.solid(Color.Black)
            light = QrBrush.solid(Color.White)
        }
    }
    // About 4 modules of a typical code, which is what the QR standard asks for.
    val quietZone = size * 0.08f
    Box(
        modifier = modifier
            .size(size)
            .background(Color.White, RoundedCornerShape(8.dp))
            .padding(quietZone),
    ) {
        Image(painter = painter, contentDescription = description, modifier = Modifier.fillMaxSize())
    }
}
