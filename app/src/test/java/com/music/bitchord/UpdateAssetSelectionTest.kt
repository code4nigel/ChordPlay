package com.music.bitchord

import com.music.bitchord.data.AppUpdateChecker
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateAssetSelectionTest {

    private val release = Json.parseToJsonElement(
        """
        {"assets":[
          {"name":"ChordPlay-v2.2.12-vc134-devDebug-arm64-v8a.apk","browser_download_url":"https://github.com/code4nigel/ChordPlay/releases/download/v2.2.12/dev.apk","state":"uploaded","digest":"sha256:${"0".repeat(64)}","size":50},
          {"name":"ChordPlay-v2.2.12-vc134-prodRelease-universal.apk","browser_download_url":"https://github.com/code4nigel/ChordPlay/releases/download/v2.2.12/universal.apk","state":"uploaded","digest":"sha256:${"a".repeat(64)}","size":100},
          {"name":"ChordPlay-v2.2.12-vc134-prodRelease-arm64-v8a.apk","browser_download_url":"https://github.com/code4nigel/ChordPlay/releases/download/v2.2.12/arm64.apk","state":"uploaded","digest":"sha256:${"b".repeat(64)}","size":70},
          {"name":"ChordPlay-v2.2.12-vc134-prodRelease-armeabi-v7a.apk","browser_download_url":"https://github.com/code4nigel/ChordPlay/releases/download/v2.2.12/arm.apk","state":"uploaded","digest":"sha256:${"c".repeat(64)}","size":60},
          {"name":"ChordPlay-latest-prodRelease.apk","browser_download_url":"https://github.com/code4nigel/ChordPlay/releases/download/v2.2.12/latest.apk","state":"uploaded","digest":"sha256:${"d".repeat(64)}","size":95}
        ]}
        """.trimIndent(),
    ).jsonObject

    @Test
    fun `the device ABI split wins over universal and dev APKs`() {
        val asset = AppUpdateChecker.selectUpdateApk(release, listOf("arm64-v8a", "armeabi-v7a"))
        assertEquals("ChordPlay-v2.2.12-vc134-prodRelease-arm64-v8a.apk", asset?.name)
        assertEquals("https://github.com/code4nigel/ChordPlay/releases/download/v2.2.12/arm64.apk", asset?.url)
        assertEquals("b".repeat(64), asset?.sha256)
        assertEquals(70L, asset?.size)
    }

    @Test
    fun `the universal APK is chosen when no ABI split matches`() {
        val asset = AppUpdateChecker.selectUpdateApk(release, listOf("x86_64"))
        assertEquals("ChordPlay-v2.2.12-vc134-prodRelease-universal.apk", asset?.name)
    }

    @Test
    fun `untrusted hosts and non-HTTPS download URLs are rejected`() {
        assertTrue(AppUpdateChecker.isAllowedAssetUrl("https://github.com/code4nigel/ChordPlay/releases/download/v2.2.12/app.apk"))
        assertTrue(AppUpdateChecker.isAllowedAssetUrl("https://objects.githubusercontent.com/github-production-release-asset/123"))
        assertFalse(AppUpdateChecker.isAllowedAssetUrl("http://github.com/code4nigel/ChordPlay/releases/download/v2.2.12/app.apk"))
        assertFalse(AppUpdateChecker.isAllowedAssetUrl("https://evil.example/ChordPlay.apk"))

        val spoofed = Json.parseToJsonElement(
            """
            {"assets":[
              {"name":"ChordPlay-v2.2.12-prodRelease-arm64-v8a.apk","browser_download_url":"https://evil.example/fake.apk","state":"uploaded"}
            ]}
            """.trimIndent(),
        ).jsonObject
        assertNull(AppUpdateChecker.selectUpdateApk(spoofed, listOf("arm64-v8a")))
    }

    @Test
    fun `package and signing certificate checks enforce exact match`() {
        assertTrue(AppUpdateChecker.isExpectedPackage("com.chordplay.music", "com.chordplay.music"))
        assertFalse(AppUpdateChecker.isExpectedPackage("com.dev.chordplay", "com.chordplay.music"))
        assertFalse(AppUpdateChecker.isExpectedPackage(null, "com.chordplay.music"))

        assertTrue(AppUpdateChecker.doSigningCertsMatch(setOf("abc123"), setOf("abc123", "def456")))
        assertFalse(AppUpdateChecker.doSigningCertsMatch(setOf("oldkey"), setOf("newkey")))
        assertFalse(AppUpdateChecker.doSigningCertsMatch(setOf("oldkey"), emptySet()))
    }
}
