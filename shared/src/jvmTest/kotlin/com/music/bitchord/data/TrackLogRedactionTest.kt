package com.music.bitchord.data

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TrackLogRedactionTest {

    @Test
    fun signedMediaUrlParametersAreRedacted() {
        val text = redactSensitive("https://rr1.googlevideo.com/a?itag=251&sig=SECRET&pot=TOKEN&expire=1")
        assertFalse(text.contains("SECRET"))
        assertFalse(text.contains("TOKEN"))
        assertTrue(text.contains("sig=<redacted>"))
        assertTrue(text.contains("pot=<redacted>"))
    }

    @Test
    fun authorizationAndProofHeadersAndUrlCredentialsAreRedacted() {
        assertEquals(
            "Authorization: Bearer <redacted>",
            redactSensitive("Authorization: Bearer abc.def"),
        )
        assertEquals(
            "X-BitChord-Token: <redacted>",
            redactSensitive("X-BitChord-Token: durable-token"),
        )
        assertEquals(
            "Cookie: <redacted>",
            redactSensitive("Cookie: SAPISID=abc; SID=def"),
        )
        assertEquals(
            "https://user:<redacted>@dav.example.com/music",
            redactSensitive("https://user:supersecret@dav.example.com/music"),
        )
    }

    @Test
    fun discordTokenAndQuerySessionTokenAreRedacted() {
        val discordLike = "M" + "a".repeat(24) + "." + "b".repeat(6) + "." + "c".repeat(27)
        assertFalse(redactSensitive("token $discordLike").contains(discordLike))
        assertFalse(
            redactSensitive("POST /join?sessionToken=xyz123&mode=1").contains("xyz123"),
        )
    }

    @Test
    fun ordinaryDiagnosticsAreUntouched() {
        assertEquals("resolve: 3 candidates", redactSensitive("resolve: 3 candidates"))
        assertEquals("a?monkey=1&mode=2", redactSensitive("a?monkey=1&mode=2"))
    }

    @Test
    fun tracesAndRecordedSessionsAreRedacted() {
        val error = IllegalStateException("HTTP 403 for https://rr1.googlevideo.com/a?sig=TRACESECRET")
        val line = TrackLog.withTrace("stream failed", error)
        assertTrue(line.contains("IllegalStateException"))
        assertTrue(line.contains("sig=<redacted>"))
        assertFalse(line.contains("TRACESECRET"))

        val sessionFile = Files.createTempFile("tracklog-redact-", ".log").toFile()
        try {
            TrackLog.startSession(sessionFile)
            TrackLog.toSession(
                level = 'E',
                tag = "Test",
                message = "Authorization: Bearer TOPSECRET",
                error = error,
            )
            TrackLog.stopSession()
            val contents = sessionFile.readText()
            assertFalse(contents.contains("TOPSECRET"))
            assertFalse(contents.contains("TRACESECRET"))
            assertTrue(contents.contains("<redacted>"))
        } finally {
            TrackLog.stopSession()
            sessionFile.delete()
        }
    }
}
