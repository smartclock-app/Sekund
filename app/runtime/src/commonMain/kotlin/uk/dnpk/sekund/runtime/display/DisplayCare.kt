package uk.dnpk.sekund.runtime.display

import kotlinx.datetime.LocalTime
import uk.dnpk.sekund.protocol.config.AppConfig
import uk.dnpk.sekund.protocol.config.DimDuring
import uk.dnpk.sekund.protocol.config.DisplayConfig
import uk.dnpk.sekund.protocol.settings.SettingsIssue
import uk.dnpk.sekund.runtime.theme.DarkSchedule

/**
 * How far to move the whole screen, in dp, for burn-in protection. (0, 0) means "where it belongs".
 */
data class PixelShift(val x: Int, val y: Int) {
    companion object {
        val None: PixelShift = PixelShift(0, 0)
    }
}

/**
 * The rules behind night dimming and pixel shift, as plain functions of the config and the time, so
 * they're easy to test. [DisplayController] runs them every minute.
 */
object DisplayCare {
    /** Dimmed brightness is kept between these (percent), so the screen never goes fully black. */
    const val MIN_BRIGHTNESS: Int = 5
    const val MAX_BRIGHTNESS: Int = 100

    /** Minutes between pixel shifts, at least and at most. */
    const val MIN_SHIFT_EVERY: Int = 1
    const val MAX_SHIFT_EVERY: Int = 60

    /**
     * The places the screen visits in turn, in dp: the middle, then round a small square. Kept to a few
     * dp so the edges hardly change, but enough that no pixel shows the same thing all day.
     */
    val shiftPattern: List<PixelShift> = listOf(
        PixelShift(0, 0),
        PixelShift(3, 0),
        PixelShift(3, 3),
        PixelShift(0, 3),
        PixelShift(-3, 3),
        PixelShift(-3, 0),
        PixelShift(-3, -3),
        PixelShift(0, -3),
        PixelShift(3, -3),
    )

    /**
     * How bright the screen should be at [time], from 0.05 to 1.0, or null when it isn't dimmed (the
     * screen keeps whatever brightness the system chose).
     */
    fun brightnessAt(config: AppConfig, time: LocalTime): Float? {
        val display = config.display
        val schedule = scheduleOf(config) ?: return null
        if (!schedule.isDarkAt(time)) return null
        return display.dimBrightness.coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS) / 100f
    }

    /**
     * Where the screen should be at [time]: [PixelShift.None] when pixel shift is off, otherwise the
     * next place in [shiftPattern] every `pixelShiftEvery` minutes.
     */
    fun shiftAt(display: DisplayConfig, time: LocalTime): PixelShift {
        if (!display.pixelShift) return PixelShift.None
        val every = display.pixelShiftEvery.coerceIn(MIN_SHIFT_EVERY, MAX_SHIFT_EVERY)
        val minuteOfDay = time.hour * 60 + time.minute
        val step = minuteOfDay / every
        return shiftPattern[step % shiftPattern.size]
    }

    /**
     * Problems with config.json's `display`, with paths relative to it (e.g. `"dimFrom"`). The values
     * still work: bad times mean no dimming, out-of-range numbers are brought into range.
     */
    fun issues(display: DisplayConfig): List<SettingsIssue> {
        val issues = mutableListOf<SettingsIssue>()
        if (display.dimDuring == DimDuring.OwnTimes) {
            if (DarkSchedule.parseTime(display.dimFrom) == null) issues.add(SettingsIssue("dimFrom", TIME_PROBLEM))
            if (DarkSchedule.parseTime(display.dimUntil) == null) issues.add(SettingsIssue("dimUntil", TIME_PROBLEM))
        }
        if (display.dimBrightness !in MIN_BRIGHTNESS..MAX_BRIGHTNESS) {
            issues.add(SettingsIssue("dimBrightness", "Must be from $MIN_BRIGHTNESS to $MAX_BRIGHTNESS (percent)"))
        }
        if (display.pixelShiftEvery !in MIN_SHIFT_EVERY..MAX_SHIFT_EVERY) {
            issues.add(SettingsIssue("pixelShiftEvery", "Must be from $MIN_SHIFT_EVERY to $MAX_SHIFT_EVERY (minutes)"))
        }
        return issues
    }

    /** The dimming timetable, or null when dimming is off or its times can't be read. */
    private fun scheduleOf(config: AppConfig): DarkSchedule? {
        val (fromText, untilText) = when (config.display.dimDuring) {
            DimDuring.Never -> return null
            // Shares dark mode's times (Settings → Appearance → Dark mode schedule).
            DimDuring.DarkHours -> Pair(config.theme.darkFrom, config.theme.darkUntil)
            DimDuring.OwnTimes -> Pair(config.display.dimFrom, config.display.dimUntil)
        }
        val from = DarkSchedule.parseTime(fromText) ?: return null
        val until = DarkSchedule.parseTime(untilText) ?: return null
        return DarkSchedule(from, until)
    }

    private const val TIME_PROBLEM = "Must be a 24-hour time like 22:00"
}
