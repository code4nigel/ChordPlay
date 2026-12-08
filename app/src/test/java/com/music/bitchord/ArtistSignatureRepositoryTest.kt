package com.music.bitchord

import com.music.bitchord.data.canvas.ArtistSignatureRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistSignatureRepositoryTest {

    @Test
    fun `parse prefers known license and svg over earlier unverified png`() {
        val body = """
            {
              "signatures": [
                {
                  "asset": { "url": "https://cdn.example.com/first.png", "format": "png", "width": 800, "height": 400 },
                  "license": { "status": "requires_review" },
                  "verification": "verified"
                },
                {
                  "asset": { "url": "https://cdn.example.com/second.svg", "format": "svg", "width": 300, "height": 100 },
                  "license": { "status": "known" },
                  "verification": "artist_verified"
                }
              ]
            }
        """.trimIndent()

        val parsed = ArtistSignatureRepository.parse(body)
        assertNotNull(parsed)
        assertEquals("https://cdn.example.com/second.svg", parsed?.imageUrl)
        assertEquals("svg", parsed?.format)
        assertEquals(3.0f, parsed?.aspect ?: 0f, 0.001f)
    }

    @Test
    fun `parse breaks equal rank ties using pixel area and panoramic bonus`() {
        val body = """
            {
              "signatures": [
                {
                  "url": "https://cdn.example.com/square.png",
                  "license": { "status": "known" },
                  "verification": "verified",
                  "width": 500,
                  "height": 500
                },
                {
                  "url": "https://cdn.example.com/small-wide.png",
                  "license": { "status": "known" },
                  "verification": "verified",
                  "width": 400,
                  "height": 200
                },
                {
                  "url": "https://cdn.example.com/large-wide.png",
                  "license": { "status": "known" },
                  "verification": "verified",
                  "width": 1200,
                  "height": 400
                }
              ]
            }
        """.trimIndent()

        val parsed = ArtistSignatureRepository.parse(body)
        assertEquals("https://cdn.example.com/large-wide.png", parsed?.imageUrl)
        assertEquals("png", parsed?.format)
        assertEquals(3.0f, parsed?.aspect ?: 0f, 0.001f)
    }

    @Test
    fun `parse returns null on ambiguous matches payload without signatures`() {
        val body = """
            {
              "query": "Taylor",
              "matches": ["Taylor Swift", "Taylor Hawkins"]
            }
        """.trimIndent()

        assertNull(ArtistSignatureRepository.parse(body))
    }

    @Test
    fun `parse extracts legacy url shapes and ignores invalid or non-http payloads`() {
        val bareAsset = """{"signatures":[{"asset":"https://cdn.example.com/a.svg?v=2"}]}"""
        val bareParsed = ArtistSignatureRepository.parse(bareAsset)
        assertEquals("https://cdn.example.com/a.svg?v=2", bareParsed?.imageUrl)
        assertEquals("svg", bareParsed?.format)
        assertEquals(2.5f, bareParsed?.aspect ?: 0f, 0.001f)

        val originalUrl = """{"signatures":[{"original_url":"https://cdn.example.com/b.png"}]}"""
        assertEquals("https://cdn.example.com/b.png", ArtistSignatureRepository.parse(originalUrl)?.imageUrl)

        val camelUrl = """{"signatures":[{"originalUrl":"https://cdn.example.com/c.webp"}]}"""
        assertEquals("https://cdn.example.com/c.webp", ArtistSignatureRepository.parse(camelUrl)?.imageUrl)

        val nonHttp = """{"signatures":[{"url":"ftp://cdn.example.com/sig.svg"}]}"""
        assertNull(ArtistSignatureRepository.parse(nonHttp))

        assertNull(ArtistSignatureRepository.parse("not json at all"))
        assertNull(ArtistSignatureRepository.parse("{}"))
    }

    @Test
    fun `base url normalization and validation rules`() {
        assertEquals("https://sig.example.com", ArtistSignatureRepository.normalizeBaseUrl("  https://sig.example.com///  "))
        assertTrue(ArtistSignatureRepository.isValidBaseUrl("https://sig.example.com"))
        assertTrue(ArtistSignatureRepository.isValidBaseUrl("http://192.168.1.10:8080"))
        assertFalse(ArtistSignatureRepository.isValidBaseUrl(""))
        assertFalse(ArtistSignatureRepository.isValidBaseUrl("sig.example.com"))
        assertNull(ArtistSignatureRepository.effectiveBaseUrl(enabled = false, baseUrl = "https://sig.example.com"))
        assertEquals(
            "https://sig.example.com",
            ArtistSignatureRepository.effectiveBaseUrl(enabled = true, baseUrl = "https://sig.example.com/"),
        )
    }
}
