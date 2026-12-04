package com.music.bitchord

import com.music.bitchord.auth.isDiscordTokenShape
import com.music.bitchord.data.canvas.SpotifyToken
import com.music.bitchord.data.sources.addon.addonRedirectTarget
import com.music.bitchord.data.sources.addon.cleartextAddonRefusal
import com.music.bitchord.data.sources.readBounded
import com.music.bitchord.data.webdav.WebDavConfig
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

class SecurityGuardsTest {

    @Test
    fun `spotify url check blocks non-spotify origins`() {
        assertTrue(SpotifyToken.isSpotifyUrl("https://open.spotify.com/"))
        assertTrue(SpotifyToken.isSpotifyUrl("https://accounts.spotify.com/login"))
        assertFalse(SpotifyToken.isSpotifyUrl("https://open.spotify.com.evil.example/"))
        assertFalse(SpotifyToken.isSpotifyUrl("http://open.spotify.com/"))
        assertFalse(SpotifyToken.isSpotifyUrl("javascript:alert(1)"))
        assertFalse(SpotifyToken.isSpotifyUrl(null))
    }

    @Test
    fun `discord token shape rejects short or non-token alert text`() {
        val validShape = "M" + "a".repeat(24) + "." + "b".repeat(6) + "." + "c".repeat(27)
        assertTrue(isDiscordTokenShape(validShape))
        assertFalse(isDiscordTokenShape("arbitrary alert message"))
        assertFalse(isDiscordTokenShape("a.b.c"))
        assertFalse(isDiscordTokenShape("${"a".repeat(24)}.${"b".repeat(10)}.${"c".repeat(25)} with spaces"))
    }

    @Test
    fun `addon redirect target accepts http and https and rejects custom schemes`() {
        assertEquals(
            "https://cdn.example.com/search",
            addonRedirectTarget("https://addon.example.com/manifest.json", "https://cdn.example.com/search"),
        )
        assertNull(addonRedirectTarget("https://addon.example.com/manifest.json", "file:///etc/passwd"))
        assertNull(addonRedirectTarget("https://addon.example.com/manifest.json", "javascript:alert(1)"))
    }

    @Test
    fun `cleartext refusals trigger when policy disallows plain http`() {
        assertNotNull(cleartextAddonRefusal("http://addon.example.com", cleartextAllowed = false))
        assertNull(cleartextAddonRefusal("https://addon.example.com", cleartextAllowed = false))
        assertNull(cleartextAddonRefusal("http://addon.example.com", cleartextAllowed = true))

        assertNotNull(WebDavConfig.cleartextRefusal("http://dav.example.com", cleartextAllowed = false))
        assertNull(WebDavConfig.cleartextRefusal("https://dav.example.com", cleartextAllowed = false))
    }

    @Test
    fun `readBounded succeeds within limit and throws past limit`() {
        val small = byteArrayOf(1, 2, 3, 4)
        assertArrayEquals(small, readBounded(ByteArrayInputStream(small), 4L))
        assertThrows(IOException::class.java) {
            readBounded(ByteArrayInputStream(ByteArray(10)), 4L)
        }
    }
}
