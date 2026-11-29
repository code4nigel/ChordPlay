package com.music.bitchord.ui.replay

import com.music.bitchord.data.settings.ReplayDurationFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class ReplayDurationFormatTest {

    @Test
    fun headlineDurationSwitchesBetweenMinutesAndDaysHoursMinutes() {
        val ms8391Min = 8_391L * 60_000L
        assertEquals(
            ListeningDurationOutput.HeadlineMinutes("8,391"),
            resolveHeadlineDuration(ms8391Min, ReplayDurationFormat.MINUTES),
        )
        assertEquals(
            ListeningDurationOutput.DaysHoursMinutesGrouped("5", 19, 51),
            resolveHeadlineDuration(ms8391Min, ReplayDurationFormat.HOURS_AND_MINUTES),
        )

        val ms125Min = 125L * 60_000L
        assertEquals(
            ListeningDurationOutput.HoursMinutesGrouped("2", 5),
            resolveHeadlineDuration(ms125Min, ReplayDurationFormat.HOURS_AND_MINUTES),
        )

        val ms1005Days = ((1_005L * 24L + 5L) * 60L + 9L) * 60_000L
        assertEquals(
            ListeningDurationOutput.DaysHoursMinutesGrouped("1,005", 5, 9),
            resolveHeadlineDuration(ms1005Days, ReplayDurationFormat.HOURS_AND_MINUTES),
        )

        val ms45Min = 45L * 60_000L
        assertEquals(
            ListeningDurationOutput.MinutesShort(45),
            resolveHeadlineDuration(ms45Min, ReplayDurationFormat.HOURS_AND_MINUTES),
        )
    }

    @Test
    fun secondaryListeningDurationConvertsHoursBeyond24hIntoDays() {
        val ms1540Min = 1_540L * 60_000L
        assertEquals(
            ListeningDurationOutput.MinutesGroupedShort("1,540"),
            resolveListeningDuration(ms1540Min, ReplayDurationFormat.MINUTES),
        )
        assertEquals(
            ListeningDurationOutput.DaysHoursMinutesGrouped("1", 1, 40),
            resolveListeningDuration(ms1540Min, ReplayDurationFormat.HOURS_AND_MINUTES),
        )

        val ms725Min = (12L * 60L + 5L) * 60_000L
        assertEquals(
            ListeningDurationOutput.HoursMinutesGrouped("12", 5),
            resolveListeningDuration(ms725Min, ReplayDurationFormat.HOURS_AND_MINUTES),
        )
    }
}
