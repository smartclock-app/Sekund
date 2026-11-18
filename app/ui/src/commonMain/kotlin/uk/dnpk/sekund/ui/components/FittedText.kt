package uk.dnpk.sekund.ui.components

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Text that shrinks until it fits its box, instead of being cut off. Good for the clock, big
 * stat values and titles that might be long ("Christmas Eve drinks at the Red Lion").
 *
 * It starts at [style]'s font size and steps down (never below [minFontSize]). Give it a size
 * to fit into with the [modifier], e.g. `Modifier.fillMaxWidth()` or a fixed height.
 *
 * @param maxLines how many lines it may wrap onto before it starts shrinking.
 * @param color defaults to the surrounding content colour, like `Text`.
 */
@Composable
fun FittedText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    maxLines: Int = 1,
    minFontSize: TextUnit = 12.sp,
) {
    // BasicText doesn't read LocalContentColor by itself, unlike Material's Text.
    val textColor = when {
        color != Color.Unspecified -> color
        style.color != Color.Unspecified -> style.color
        else -> LocalContentColor.current
    }
    val maxFontSize = if (style.fontSize != TextUnit.Unspecified) style.fontSize else 16.sp

    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = textColor),
        maxLines = maxLines,
        softWrap = maxLines > 1,
        autoSize = TextAutoSize.StepBased(
            minFontSize = minFontSize,
            maxFontSize = maxFontSize,
            stepSize = 1.sp,
        ),
    )
}
