package uk.dnpk.sekund.runtime.theme

import kotlinx.datetime.LocalTime

/**
 * The Auto mode's timetable: dark from [from] until [until], light the rest of the day.
 *
 * [until] may be earlier than [from], which means the dark period crosses midnight (the usual case:
 * 22:00 → 07:00). If the two are equal there's no dark period at all.
 */
data class DarkSchedule(val from: LocalTime, val until: LocalTime) {

    /** Whether [time] falls in the dark period. [from] counts as dark; [until] counts as light again. */
    fun isDarkAt(time: LocalTime): Boolean {
        if (from == until) return false
        if (from < until) {
            // Same day, e.g. 13:00 → 15:00.
            return time >= from && time < until
        }
        // Across midnight, e.g. 22:00 → 07:00: late evening or early morning.
        return time >= from || time < until
    }

    companion object {
        /**
         * Parses `"HH:MM"` (24-hour, e.g. `"07:00"` or `"22:30"`). Returns null for anything else.
         * A single-digit hour like `"7:00"` is accepted too.
         */
        fun parseTime(text: String): LocalTime? {
            val parts = text.trim().split(":")
            if (parts.size != 2) return null
            val hour = parts[0].toIntOrNull() ?: return null
            val minute = parts[1].toIntOrNull() ?: return null
            if (parts[1].length != 2) return null
            if (hour !in 0..23 || minute !in 0..59) return null
            return LocalTime(hour, minute)
        }
    }
}
