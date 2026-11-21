package uk.dnpk.sekund.sdk.clock

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.Text
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import uk.dnpk.sekund.sdk.context.TimeService
import uk.dnpk.sekund.sdk.time.TimeFormat
import uk.dnpk.sekund.ui.theme.Sekund
import kotlin.math.roundToInt

/**
 * The big digital time with the seconds and AM/PM beside it and the long date underneath, for any
 * clock face that wants it (the digital clock, the photo slideshow...):
 *
 * ```
 *  09:41 41
 *        PM
 *  Monday 3rd March 2025
 * ```
 *
 * - The seconds and AM/PM are centred on each other and together exactly as tall as the digits:
 *   the top of the seconds is level with the top of the digits, the bottom of AM/PM with their baseline.
 * - The ordinal ("rd") is smaller and raised like a <sup>.
 *
 * The fonts come from the theme (`clock` for the time, `display` beside it, `title` for the date).
 * Everything else is sized from [timeSize]; the caller works that out from the space it has
 * (and the theme's `clockScale`).
 *
 * @param time where the time and the 12/24-hour and seconds preferences come from.
 * @param timeSize the font size of the hours and minutes.
 * @param color the text colour, e.g. the theme's `onBackground`, or `onPhoto` over a photo.
 */
@Composable
fun DigitalClock(time: TimeService, timeSize: Dp, color: Color, modifier: Modifier = Modifier) {
    val preferences by time.preferences.collectAsState()
    // Only redraw every minute if seconds aren't shown.
    val nowFlow = if (preferences.showSeconds) time.everySecond else time.everyMinute
    val now by nowFlow.collectAsState()

    val clock = TimeFormat.clock(now, preferences)
    val date = TimeFormat.longDate(now.date)
    val type = Sekund.type
    val density = LocalDensity.current
    val timeStyle = type.clock.copy(fontSize = with(density) { timeSize.toSp() }, color = color)
    // Sized so the seconds, the gap and AM/PM together are exactly as tall as the big digits.
    val sideStyle = type.display.copy(fontSize = timeStyle.fontSize / (2 + SIDE_GAP), color = color)
    val dateStyle = type.title.copy(fontSize = with(density) { (timeSize * DATE_SIZE).toSp() }, color = color)

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        TimeWithSideText(
            hoursAndMinutes = clock.hoursAndMinutes,
            seconds = clock.seconds,
            amPm = clock.amPm,
            timeStyle = timeStyle,
            sideStyle = sideStyle,
            gap = timeSize * SIDE_SPACING,
        )
        DateWithOrdinal(
            before = "${date.weekday} ${date.day}",
            ordinal = date.ordinal,
            after = " ${date.month} ${date.year}",
            style = dateStyle,
        )
    }
}

/**
 * The time with the seconds and AM/PM stacked to its right:
 * - the two are centred on each other, with a small gap between them;
 * - the stack is centred on the height of the digits.
 *
 * Positions use the digits' real height (from the baseline up), not the text boxes, which
 * include room for accents and descenders. Either side text can be missing (no seconds, or the
 * 24-hour clock); one on its own is centred on the digits.
 */
@Composable
private fun TimeWithSideText(
    hoursAndMinutes: String,
    seconds: String?,
    amPm: String?,
    timeStyle: TextStyle,
    sideStyle: TextStyle,
    gap: Dp,
) {
    Layout(
        content = {
            Text(hoursAndMinutes, style = timeStyle, maxLines = 1)
            if (seconds != null) Text(seconds, style = sideStyle, maxLines = 1)
            if (amPm != null) Text(amPm, style = sideStyle, maxLines = 1)
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val time = measurables.first().measure(loose)
        // The seconds and/or AM/PM, top to bottom.
        val side = measurables.drop(1).map { measurable -> measurable.measure(loose) }

        // The digits' top and height, measured from the top of the time's box.
        val digitHeight = DIGIT_HEIGHT * timeStyle.fontSize.toPx()
        val digitTop = time[FirstBaseline] - digitHeight
        val sideDigitHeight = DIGIT_HEIGHT * sideStyle.fontSize.toPx()
        val sideGap = SIDE_GAP * sideDigitHeight

        // The stack's visible height, then where its top goes so it's centred on the digits.
        val stackHeight = side.size * sideDigitHeight + (side.size - 1).coerceAtLeast(0) * sideGap
        var inkTop = digitTop + (digitHeight - stackHeight) / 2

        val sideX = time.width + gap.roundToPx()
        val sideWidth = side.maxOfOrNull { placeable -> placeable.width } ?: 0
        val width = if (side.isEmpty()) time.width else sideX + sideWidth
        // Nothing pokes out of the time's box, so its height is the whole height.
        layout(width, time.height) {
            time.place(0, 0)
            for (text in side) {
                // Line the text's own digit top up with inkTop, and centre it in the column.
                val y = (inkTop + sideDigitHeight - text[FirstBaseline]).roundToInt()
                text.place(sideX + (sideWidth - text.width) / 2, y.coerceAtLeast(0))
                inkTop += sideDigitHeight + sideGap
            }
        }
    }
}

/**
 * The date with its ordinal ("rd") smaller and raised, like a <sup>: the top of its small letters is
 * level with the top of the date's digits.
 *
 * Laid out by hand rather than with a `BaselineShift` span, which the desktop ignores.
 */
@Composable
private fun DateWithOrdinal(before: String, ordinal: String, after: String, style: TextStyle) {
    val ordinalStyle = style.copy(fontSize = style.fontSize * ORDINAL_SIZE)
    Layout(
        content = {
            Text(before, style = style, maxLines = 1)
            Text(ordinal, style = ordinalStyle, maxLines = 1)
            Text(after, style = style, maxLines = 1)
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val (first, small, rest) = measurables.map { measurable -> measurable.measure(loose) }

        val baseline = first[FirstBaseline]
        // Where the ordinal's baseline goes, so its x-height reaches the top of the digits.
        val raise = DIGIT_HEIGHT * style.fontSize.toPx() - X_HEIGHT * ordinalStyle.fontSize.toPx()
        val smallY = (baseline - raise - small[FirstBaseline]).roundToInt()
        // If the ordinal pokes above the date's box, move everything down to make room.
        val shift = (-smallY).coerceAtLeast(0)

        val width = first.width + small.width + rest.width
        layout(width, first.height + shift) {
            first.place(0, shift)
            small.place(first.width, smallY + shift)
            rest.place(first.width + small.width, shift)
        }
    }
}

/**
 * How tall digits are, as a fraction of the font size. Inter's digits are as tall as its capitals
 * (cap height 1490 / 2048 units ≈ 0.727). Other fonts are close enough for lining text up.
 */
private const val DIGIT_HEIGHT = 0.727f

/** The gap between the seconds and AM/PM, as a fraction of their digit height. */
private const val SIDE_GAP = 0.3f

/** How tall Inter's small letters are (x-height 1118 / 2048 units), as a fraction of the font size. */
private const val X_HEIGHT = 0.546f

/** The ordinal's size, as a fraction of the date's. */
private const val ORDINAL_SIZE = 0.6f

/** The date's font size, as a fraction of the time's. */
private const val DATE_SIZE = 0.21f

/** The space between the time and the seconds/AM-PM, as a fraction of the time's font size. */
private const val SIDE_SPACING = 0.077f
