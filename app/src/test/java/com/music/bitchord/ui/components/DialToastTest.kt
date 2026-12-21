package com.music.bitchord.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DialToastTest {

    @Test
    fun newToastReplacesCurrentWithNewId() {
        val first = DialToastMessage(id = 1L, text = "Added to queue", glyph = ToastGlyph.DONE)
        val next = replaceToast(
            current = first,
            id = 2L,
            text = "Removed from playlist",
            kind = ToastKind.CONFIRMATION,
            actionLabel = null,
            onAction = null,
            error = false,
            atTop = true,
            glyph = ToastGlyph.REMOVED,
        )
        assertEquals("Removed from playlist", next.text)
        assertEquals(ToastGlyph.REMOVED, next.glyph)
        assertTrue(next.atTop)
        assertNotEquals(first.id, next.id)
    }

    @Test
    fun actionToastPromotesKindAndStaysLongest() {
        val undo = replaceToast(
            current = null,
            id = 3L,
            text = "Removed from playlist",
            kind = ToastKind.CONFIRMATION,
            actionLabel = "Undo",
            onAction = {},
            error = false,
        )
        assertEquals(ToastKind.ACTION, undo.kind)
        assertEquals(TOAST_CONFIRMATION_MS, toastMillis(ToastKind.CONFIRMATION))
        assertEquals(TOAST_STATUS_MS, toastMillis(ToastKind.STATUS))
        assertEquals(TOAST_ACTION_MS, toastMillis(ToastKind.ACTION))
        assertTrue(toastMillis(ToastKind.ACTION) > toastMillis(ToastKind.STATUS))
        assertTrue(toastMillis(ToastKind.STATUS) > toastMillis(ToastKind.CONFIRMATION))
    }

    @Test
    fun accessibilityTimeoutWinsOnlyWhenLonger() {
        assertEquals(10_000L, toastMillis(ToastKind.CONFIRMATION) { 10_000L })
        assertEquals(TOAST_CONFIRMATION_MS, toastMillis(ToastKind.CONFIRMATION) { 1_000L })
    }

    @Test
    fun toastTimeLeftPausesWhileHeldAndClampsAtZero() {
        var left = 2_500L
        left = toastTimeLeft(left, 100L, held = false)
        assertEquals(2_400L, left)
        repeat(20) { left = toastTimeLeft(left, 100L, held = true) }
        assertEquals(2_400L, left)
        left = toastTimeLeft(left, 100L, held = false)
        assertEquals(2_300L, left)
        assertEquals(0L, toastTimeLeft(50L, 100L, held = false))
    }

    @Test
    fun semanticGlyphColorsMatchLightAndDarkContainers() {
        assertEquals(Color(0xFF34C759), toastGlyphColor(ToastGlyph.DONE, lightContainer = true))
        assertEquals(Color(0xFF30D158), toastGlyphColor(ToastGlyph.DONE, lightContainer = false))
        for (red in listOf(ToastGlyph.REMOVED, ToastGlyph.STOPPED, ToastGlyph.ERROR, ToastGlyph.BLOCKED)) {
            assertEquals(Color(0xFFFF3B30), toastGlyphColor(red, lightContainer = true))
            assertEquals(Color(0xFFFF453A), toastGlyphColor(red, lightContainer = false))
        }
        for (orange in listOf(ToastGlyph.WARNING, ToastGlyph.WIFI_OFF)) {
            assertEquals(Color(0xFFFF9500), toastGlyphColor(orange, lightContainer = true))
            assertEquals(Color(0xFFFF9F0A), toastGlyphColor(orange, lightContainer = false))
        }
        assertEquals(Color.Unspecified, toastGlyphColor(ToastGlyph.DOWNLOAD, lightContainer = false))
        assertEquals(Color.Unspecified, toastGlyphColor(ToastGlyph.INFO, lightContainer = true))
    }

    @Test
    fun errorGlyphSetsErrorFlag() {
        val toast = replaceToast(
            current = null,
            id = 4L,
            text = "Failed",
            kind = ToastKind.CONFIRMATION,
            actionLabel = null,
            onAction = null,
            error = false,
            glyph = ToastGlyph.ERROR,
        )
        assertTrue(toast.error)
        assertEquals(ToastGlyph.ERROR, toast.glyph)
    }

    @Test
    fun toastPlacementIsPreservedPerMessage() {
        val top = replaceToast(null, 5L, "Saved", ToastKind.CONFIRMATION, null, null, false, atTop = true)
        val bottom = replaceToast(top, 6L, "Queued", ToastKind.CONFIRMATION, null, null, false, atTop = false)
        assertTrue(top.atTop)
        assertFalse(bottom.atTop)
    }

    @Test
    fun shortToastTextUsesFallbackForBlankOrLongMessages() {
        val fallback = "Could not load tracks"
        assertEquals("Short error", shortToastText("Short error", fallback))
        assertEquals(fallback, shortToastText("", fallback))
        assertEquals(fallback, shortToastText("   ", fallback))
        assertEquals(fallback, shortToastText(null, fallback))
        assertEquals(fallback, shortToastText("Unable to resolve host music.youtube.com: no address", fallback))
    }

    @Test
    fun solidGlassToastFillKeepsAccessibleTextContrast() {
        for (dark in listOf(true, false)) {
            val colors = glassToastColors(dark, Color(0xFFFA243C))
            for (page in listOf(Color.White, Color.Black, Color(0xFF808080))) {
                val ground = glassToastFill(dark, blurred = false).compositeOver(page)
                assertTrue("dark=$dark page=$page", toastInkContrast(colors.ink, ground) >= MIN_TOAST_INK_CONTRAST)
            }
        }
    }
}
