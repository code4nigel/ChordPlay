/*
 * Copyright (C) 2026 Shivanshu (code4nigel) <https://github.com/code4nigel/ChordPlay>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord.playback.playalong

import android.media.MediaDataSource
import com.music.bitchord.data.model.EpisodeInfo
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.playalong.UnsupportedSourceReason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

class PlayAlongSourceResolverTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun testSong(
        videoId: String = "track_1",
        durationText: String? = "3:30",
        localPath: String? = null,
        localUri: String? = null,
        isLive: Boolean = false,
        episode: EpisodeInfo? = null,
        isAudiobook: Boolean = false,
    ) = Song(
        videoId = videoId,
        title = "Test Song",
        artist = "Test Artist",
        thumbnailUrl = null,
        durationText = durationText,
        localPath = localPath,
        localUri = localUri,
        isLive = isLive,
        episode = episode,
        isAudiobook = isAudiobook,
    )

    private fun memorySource(
        origin: PlayAlongSourceOrigin,
        label: String = origin.name,
    ): PlayAlongAudioSource = PlayAlongAudioSource(
        origin = origin,
        label = label,
        mediaDataSourceFactory = {
            object : MediaDataSource() {
                private val data = ByteArray(16)
                override fun getSize(): Long = data.size.toLong()
                override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
                    if (position < 0 || position >= data.size) return -1
                    val count = minOf(size, (data.size - position).toInt())
                    data.copyInto(buffer, offset, position.toInt(), position.toInt() + count)
                    return count
                }
                override fun close() = Unit
            }
        },
    )

    private class FakeLocalGateway(
        var downloadedUri: String? = null,
        var mimeByUri: Map<String, String?> = emptyMap(),
        var openFileResult: ((File) -> PlayAlongAudioSource?) = { null },
        var openUriResult: ((String) -> PlayAlongAudioSource?) = { null },
    ) : LocalSourceGateway {
        var calls = 0
        override fun downloadedUriFor(videoId: String): String? = downloadedUri
        override fun probeMimeType(uriString: String): String? = mimeByUri[uriString]
        override fun openLocalUri(uriString: String): PlayAlongAudioSource? {
            calls++
            return openUriResult(uriString)
        }
        override fun openFile(file: File): PlayAlongAudioSource? {
            calls++
            return openFileResult(file)
        }
    }

    private class FakeCacheGateway(
        var result: PlayAlongAudioSource? = null,
    ) : AudioCacheGateway {
        var calls = 0
        override fun openCompleteCached(videoId: String): PlayAlongAudioSource? {
            calls++
            return result
        }
    }

    private fun buildResolver(
        localGateway: LocalSourceGateway = FakeLocalGateway(),
        cacheGateway: AudioCacheGateway = FakeCacheGateway(),
        streamUrlGateway: StreamUrlGateway = StreamUrlGateway { null },
        tempDir: File = tempFolder.newFolder(),
        maxFetchBytes: Long = PlayAlongSourceResolver.MAX_FETCH_BYTES,
    ): PlayAlongSourceResolver = PlayAlongSourceResolver(
        localGateway = localGateway,
        cacheGateway = cacheGateway,
        streamUrlGateway = streamUrlGateway,
        httpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build(),
        tempDirProvider = { tempDir },
        maxFetchBytes = maxFetchBytes,
    )

    @Test
    fun `rejects live radio streams before cache or network`() = runTest {
        val cache = FakeCacheGateway(memorySource(PlayAlongSourceOrigin.AUDIO_CACHE))
        var streamCalled = false
        val resolver = buildResolver(
            cacheGateway = cache,
            streamUrlGateway = {
                streamCalled = true
                "https://example.com/audio.opus"
            },
        )

        val outcome = resolver.resolve(testSong(isLive = true), durationMs = 180_000L)
        assertTrue(outcome is PlayAlongSourceOutcome.UnsupportedSource)
        assertEquals(UnsupportedSourceReason.LIVE_RADIO, (outcome as PlayAlongSourceOutcome.UnsupportedSource).reason)
        assertEquals(0, cache.calls)
        assertFalse(streamCalled)
    }

    @Test
    fun `rejects spoken word episodes and audiobooks`() = runTest {
        val resolver = buildResolver()

        val podcastOutcome = resolver.resolve(
            testSong(episode = EpisodeInfo(description = "Ep 1")),
            durationMs = 300_000L,
        )
        assertEquals(
            PlayAlongSourceOutcome.UnsupportedSource(UnsupportedSourceReason.SPOKEN_WORD),
            podcastOutcome,
        )

        val bookOutcome = resolver.resolve(
            testSong(isAudiobook = true),
            durationMs = 300_000L,
        )
        assertEquals(
            PlayAlongSourceOutcome.UnsupportedSource(UnsupportedSourceReason.SPOKEN_WORD),
            bookOutcome,
        )
    }

    @Test
    fun `rejects tracks exceeding 15-minute duration limit`() = runTest {
        val cache = FakeCacheGateway(memorySource(PlayAlongSourceOrigin.AUDIO_CACHE))
        val resolver = buildResolver(cacheGateway = cache)

        val byDurationMs = resolver.resolve(testSong(), durationMs = 15L * 60_000L + 1L)
        assertTrue(byDurationMs is PlayAlongSourceOutcome.Failed)
        assertEquals(
            PlayAlongFailureReason.DURATION_EXCEEDED,
            (byDurationMs as PlayAlongSourceOutcome.Failed).reason,
        )
        assertEquals(0, cache.calls)

        val byDurationText = resolver.resolve(testSong(durationText = "15:01"), durationMs = 0L)
        assertTrue(byDurationText is PlayAlongSourceOutcome.Failed)
        assertEquals(
            PlayAlongFailureReason.DURATION_EXCEEDED,
            (byDurationText as PlayAlongSourceOutcome.Failed).reason,
        )

        val byHourText = resolver.resolve(testSong(durationText = "1:02:00"), durationMs = 0L)
        assertTrue(byHourText is PlayAlongSourceOutcome.Failed)
        assertEquals(
            PlayAlongFailureReason.DURATION_EXCEEDED,
            (byHourText as PlayAlongSourceOutcome.Failed).reason,
        )
    }

    @Test
    fun `resolves sources in strict priority order local then cache then http`() = runTest {
        val localFile = tempFolder.newFile("song.mp3").apply { writeBytes(ByteArray(32)) }
        val localSrc = memorySource(PlayAlongSourceOrigin.LOCAL_URI, "local")
        val cacheSrc = memorySource(PlayAlongSourceOrigin.AUDIO_CACHE, "cache")
        val localGateway = FakeLocalGateway(openFileResult = { localSrc })
        val cacheGateway = FakeCacheGateway(cacheSrc)
        var httpResolved = false

        // 1. Local beats cache & HTTP
        val resolverAll = buildResolver(
            localGateway = localGateway,
            cacheGateway = cacheGateway,
            streamUrlGateway = {
                httpResolved = true
                null
            },
        )
        val first = resolverAll.resolve(testSong(localPath = localFile.absolutePath), durationMs = 180_000L)
        assertTrue(first is PlayAlongSourceOutcome.Resolved)
        assertEquals(PlayAlongSourceOrigin.LOCAL_URI, (first as PlayAlongSourceOutcome.Resolved).source.origin)
        assertEquals(0, cacheGateway.calls)
        assertFalse(httpResolved)

        // 2. Cache beats HTTP when not local
        val second = buildResolver(
            localGateway = FakeLocalGateway(),
            cacheGateway = cacheGateway,
            streamUrlGateway = {
                httpResolved = true
                null
            },
        ).resolve(testSong(), durationMs = 180_000L)
        assertTrue(second is PlayAlongSourceOutcome.Resolved)
        assertEquals(PlayAlongSourceOrigin.AUDIO_CACHE, (second as PlayAlongSourceOutcome.Resolved).source.origin)
        assertFalse(httpResolved)

        // 3. HTTP fallback when neither local nor cache has it
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setHeader("Content-Type", "audio/mp4")
                    .setBody("fakedata-mp4-audio"),
            )
            server.start()
            val url = server.url("/stream.m4a").toString()
            val third = buildResolver(
                localGateway = FakeLocalGateway(),
                cacheGateway = FakeCacheGateway(null),
                streamUrlGateway = { url },
            ).resolve(testSong(), durationMs = 180_000L)
            assertTrue(third is PlayAlongSourceOutcome.Resolved)
            val resolvedSource = (third as PlayAlongSourceOutcome.Resolved).source
            assertEquals(PlayAlongSourceOrigin.HTTP_TEMP_FILE, resolvedSource.origin)
            val tmp = resolvedSource.tempFile
            assertNotNull(tmp)
            assertTrue(tmp!!.exists())
            resolvedSource.close()
            assertFalse(tmp.exists())
        }
    }

    @Test
    fun `rejects unsupported formats on local and network responses`() = runTest {
        val txtFile = tempFolder.newFile("notes.txt").apply { writeText("hello") }
        val resolver = buildResolver()

        val localBad = resolver.resolve(testSong(localPath = txtFile.absolutePath), durationMs = 60_000L)
        assertTrue(localBad is PlayAlongSourceOutcome.UnsupportedFormat)

        val badContentUri = "content://media/external/file/99"
        val mimeResolver = buildResolver(
            localGateway = FakeLocalGateway(mimeByUri = mapOf(badContentUri to "image/png")),
        )
        val mimeBad = mimeResolver.resolve(testSong(localUri = badContentUri), durationMs = 60_000L)
        assertTrue(mimeBad is PlayAlongSourceOutcome.UnsupportedFormat)

        val tempDir = tempFolder.newFolder("http_mime_bad")
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setHeader("Content-Type", "text/html; charset=utf-8")
                    .setBody("<html>not audio</html>"),
            )
            server.start()
            val netBad = buildResolver(
                tempDir = tempDir,
                streamUrlGateway = { server.url("/page").toString() },
            ).resolve(testSong(), durationMs = 60_000L)
            assertTrue(netBad is PlayAlongSourceOutcome.UnsupportedFormat)
            assertEquals(0, tempDir.listFiles()?.size ?: 0)
        }
    }

    @Test
    fun `enforces 25 MB fetch cap by header and streaming byte count with cleanup`() = runTest {
        val tempDir = tempFolder.newFolder("http_cap_tmp")

        // Header-declared Content-Length exceeding cap
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setHeader("Content-Type", "audio/mpeg")
                    .setHeader("Content-Length", "2048")
                    .setBody(Buffer().write(ByteArray(2048))),
            )
            server.start()
            val outcome = buildResolver(
                tempDir = tempDir,
                maxFetchBytes = 1024L,
                streamUrlGateway = { server.url("/big-header.mp3").toString() },
            ).resolve(testSong(), durationMs = 120_000L)

            assertTrue(outcome is PlayAlongSourceOutcome.Failed)
            assertEquals(
                PlayAlongFailureReason.STREAM_TOO_LARGE,
                (outcome as PlayAlongSourceOutcome.Failed).reason,
            )
            assertEquals(0, tempDir.listFiles()?.size ?: 0)
        }

        // Streaming chunked body exceeding cap mid-transfer (unknown Content-Length)
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setHeader("Content-Type", "audio/ogg")
                    .setChunkedBody(Buffer().write(ByteArray(4096)), 512),
            )
            server.start()
            val outcome = buildResolver(
                tempDir = tempDir,
                maxFetchBytes = 1024L,
                streamUrlGateway = { server.url("/big-stream.ogg").toString() },
            ).resolve(testSong(), durationMs = 120_000L)

            assertTrue(outcome is PlayAlongSourceOutcome.Failed)
            assertEquals(
                PlayAlongFailureReason.STREAM_TOO_LARGE,
                (outcome as PlayAlongSourceOutcome.Failed).reason,
            )
            assertEquals(0, tempDir.listFiles()?.size ?: 0)
        }
    }

    @Test
    fun `cleans up partial temp file when cancelled during http download`() = runTest {
        val tempDir = tempFolder.newFolder("http_cancel_tmp")
        var cancelled = false

        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setHeader("Content-Type", "audio/mpeg")
                    .setChunkedBody(Buffer().write(ByteArray(64 * 1024)), 512),
            )
            server.start()
            val resolver = buildResolver(
                tempDir = tempDir,
                streamUrlGateway = { server.url("/slow.mp3").toString() },
            )
            try {
                resolver.resolve(testSong(), durationMs = 120_000L) {
                    // Trigger cancellation once body reading starts after stream resolves.
                    val wasCancelled = cancelled
                    cancelled = true
                    wasCancelled
                }
                fail("Expected CancellationException")
            } catch (_: CancellationException) {
                // Expected
            }
            assertEquals(0, tempDir.listFiles()?.size ?: 0)
        }
    }
}
