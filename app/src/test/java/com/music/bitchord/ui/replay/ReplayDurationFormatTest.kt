package com.music.bitchord.ui.replay

import com.music.bitchord.data.settings.ReplayDurationFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class ReplayDurationFormatTest {

    @Test
    fun headlineDurationSwitchesBetweenMinutesAndGroupedHoursMinutes() {
        val ms8391Min = 8_391L * 60_000L
        assertEquals(
            ListeningDurationOutput.HeadlineMinutes("8,391"),
            resolveHeadlineDuration(ms8391Min, ReplayDurationFormat.MINUTES),
        )
        assertEquals(
            ListeningDurationOutput.HoursMinutesGrouped("139", 51),
            resolveHeadlineDuration(ms8391Min, ReplayDurationFormat.HOURS_AND_MINUTES),
        )

        val ms1005Hours = (1_005L * 60L + 9L) * 60_000L
        assertEquals(
            ListeningDurationOutput.HoursMinutesGrouped("1,005", 9),
            resolveHeadlineDuration(ms1005Hours, ReplayDurationFormat.HOURS_AND_MINUTES),
        )

        val ms45Min = 45L * 60_000L
        assertEquals(
            ListeningDurationOutput.MinutesShort(45),
            resolveHeadlineDuration(ms45Min, ReplayDurationFormat.HOURS_AND_MINUTES),
        )
    }

    @Test
    fun secondaryListeningDurationKeepsHoursMinutesBeyond24hWhenEnabled() {
        val ms1540Min = 1_540L * 60_000L
        assertEquals(
            ListeningDurationOutput.MinutesGroupedShort("1,540"),
            resolveListeningDuration(ms1540Min, ReplayDurationFormat.MINUTES),
        )
        assertEquals(
            ListeningDurationOutput.HoursMinutesGrouped("25", 40),
            resolveListeningDuration(ms1540Min, ReplayDurationFormat.HOURS_AND_MINUTES),
        )
    }
}
