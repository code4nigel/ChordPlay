package com.music.bitchord.data.podcasts

import java.util.Calendar
import java.util.Locale

/**
 * Formats an episode's release date cleanly ("Nov 14" or "Nov 14 2025").
 */
object EpisodeDate {

    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    private val AGO = Regex(
        """^(\d+)\s*(minutes?|mins?|m|hours?|hrs?|h|days?|d|weeks?|wks?|w)\s+ago$""",
        RegexOption.IGNORE_CASE,
    )

    private val DATED = Regex("""^([A-Za-z]{3})[a-z]*\.? (\d{1,2})(?:,? (\d{4}))?$""")

    fun label(released: String?, now: Calendar = Calendar.getInstance()): String? {
        val text = released?.trim().orEmpty()
        if (text.isEmpty()) return null
        AGO.matchEntire(text)?.let { match ->
            val count = match.groupValues[1].toIntOrNull() ?: return text
            val day = now.clone() as Calendar
            when (match.groupValues[2].lowercase(Locale.ROOT).first()) {
                'm' -> day.add(Calendar.MINUTE, -count)
                'h' -> day.add(Calendar.HOUR_OF_DAY, -count)
                'd' -> day.add(Calendar.DAY_OF_YEAR, -count)
                else -> day.add(Calendar.WEEK_OF_YEAR, -count)
            }
            return format(MONTHS[day.get(Calendar.MONTH)], day.get(Calendar.DAY_OF_MONTH), day.get(Calendar.YEAR), now)
        }
        DATED.matchEntire(text)?.let { match ->
            val month = MONTHS.firstOrNull { it.equals(match.groupValues[1], ignoreCase = true) } ?: return text
            val day = match.groupValues[2].toIntOrNull() ?: return text
            val year = match.groupValues[3].toIntOrNull() ?: now.get(Calendar.YEAR)
            return format(month, day, year, now)
        }
        return text
    }

    private fun format(month: String, day: Int, year: Int, now: Calendar): String =
        if (year == now.get(Calendar.YEAR)) "$month $day" else "$month $day $year"
}
