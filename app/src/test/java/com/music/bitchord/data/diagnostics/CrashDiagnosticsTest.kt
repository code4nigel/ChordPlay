package com.music.bitchord.data.diagnostics

import com.music.bitchord.data.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CrashDiagnosticsTest {

    @Before
    fun setUp() {
        CrashDiagnostics.clearBreadcrumbsForTest()
    }

    @Test
    fun `crashDiagnosticsEnabled defaults to false`() {
        assertFalse(AppSettings.crashDiagnosticsEnabled.value)
    }

    @Test
    fun `shouldInitialize gates on opt-in and non-blank DSN`() {
        val validDsn = "https://abc123@o12345.ingest.sentry.io/67890"
        assertFalse(CrashDiagnostics.shouldInitialize(enabled = false, dsn = validDsn))
        assertFalse(CrashDiagnostics.shouldInitialize(enabled = true, dsn = ""))
        assertFalse(CrashDiagnostics.shouldInitialize(enabled = true, dsn = "   "))
        assertFalse(CrashDiagnostics.shouldInitialize(enabled = false, dsn = ""))
        assertTrue(CrashDiagnostics.shouldInitialize(enabled = true, dsn = validDsn))
    }

    @Test
    fun `redactForDiagnostics strips tokens auth headers cookies and emails`() {
        val raw = buildString {
            append("GET https://cdn.example.com/stream?access_token=secret123&sig=abc987 ")
            append("Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.payload.sig ")
            append("Cookie: SID=xyz; SAPISID=foo\n")
            append("Contact user.name+tag@example.com for help")
        }

        val redacted = CrashDiagnostics.redactForDiagnostics(raw)

        assertFalse(redacted.contains("secret123"))
        assertFalse(redacted.contains("abc987"))
        assertFalse(redacted.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(redacted.contains("SAPISID=foo"))
        assertFalse(redacted.contains("user.name+tag@example.com"))
        assertTrue(redacted.contains("<redacted>"))
        assertTrue(redacted.contains("<redacted-email>"))
    }

    @Test
    fun `recordBreadcrumb redacts sensitive text and caps buffer at MAX_BREADCRUMBS`() {
        repeat(CrashDiagnostics.MAX_BREADCRUMBS + 15) { index ->
            CrashDiagnostics.recordBreadcrumb(
                category = "track.Test",
                level = 'I',
                message = "event-$index token=ok&api_key=leak$index email=user$index@example.com",
            )
        }

        val buffered = CrashDiagnostics.recentBreadcrumbs()
        assertEquals(CrashDiagnostics.MAX_BREADCRUMBS, buffered.size)
        assertTrue(buffered.first().message.startsWith("event-15 "))
        assertTrue(buffered.last().message.startsWith("event-${CrashDiagnostics.MAX_BREADCRUMBS + 14} "))
        buffered.forEach { entry ->
            assertFalse(entry.message.contains("leak"))
            assertFalse(entry.message.contains("@example.com"))
            assertTrue(entry.message.contains("<redacted>"))
            assertTrue(entry.message.contains("<redacted-email>"))
        }
    }

    @Test
    fun `formatShortReportId trims hyphens uppercases and limits to 8 chars`() {
        assertEquals("A1B2C3D4", CrashDiagnostics.formatShortReportId("a1b2-c3d4-e5f6-7890"))
        assertEquals("ABCDEF", CrashDiagnostics.formatShortReportId("  ab-cd-ef  "))
        assertEquals("UNKNOWN", CrashDiagnostics.formatShortReportId("   "))
    }
}
