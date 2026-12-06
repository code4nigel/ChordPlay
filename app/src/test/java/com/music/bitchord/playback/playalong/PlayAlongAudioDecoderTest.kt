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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PlayAlongAudioDecoderTest {

    private class FakeStreamingPcmReader(
        override val sampleRate: Int = 44_100,
        override val containerDurationSeconds: Double? = null,
        private var remainingFrames: Int = 0,
        private val onChunkRead: ((chunkIndex: Int) -> Unit)? = null,
    ) : StreamingPcmReader {

        var reads = 0
        var closed = false

        override fun readMonoChunk(outBuffer: FloatArray, abort: () -> Boolean): Int {
            if (closed || remainingFrames <= 0) return 0
            if (abort()) throw PlayAlongCancelledException()
            onChunkRead?.invoke(reads)
            reads++
            val toWrite = minOf(outBuffer.size, remainingFrames)
            for (i in 0 until toWrite) {
                outBuffer[i] = 0.25f
            }
            remainingFrames -= toWrite
            return toWrite
        }

        override fun close() {
            closed = true
        }
    }

    private class RecordingSink : PcmChunkSink {
        val chunkSizes = ArrayList<Int>()
        val totalSamples: Long get() = chunkSizes.sumOf { it.toLong() }

        override fun feedChunk(samples: FloatArray, count: Int) {
            chunkSizes.add(count)
        }
    }

    @Test
    fun `streams 4-second windows downsampled to 11025 Hz and closes reader`() {
        val durationSec = 12
        val reader = FakeStreamingPcmReader(
            sampleRate = 44_100,
            containerDurationSeconds = durationSec.toDouble(),
            remainingFrames = 44_100 * durationSec,
        )
        val sink = RecordingSink()

        val outcome = PlayAlongAudioDecoder.decodeToSink(
            openReader = { reader },
            sink = sink,
        )

        assertTrue(reader.closed)
        assertTrue(outcome is PlayAlongDecodeOutcome.Completed)
        val completed = outcome as PlayAlongDecodeOutcome.Completed
        assertEquals(3, completed.chunksFed)
        assertEquals(3, sink.chunkSizes.size)
        // 12 seconds * 11,025 Hz = 132,300 samples (+/- small rounding tolerance per chunk)
        assertTrue(abs(completed.samplesFed - 132_300L) <= 10L)
        sink.chunkSizes.forEach { chunkSize ->
            assertTrue("Expected ~44,100 samples per 4s chunk, got $chunkSize", abs(chunkSize - 44_100) <= 5)
        }
    }

    @Test
    fun `rejects container exceeding 15-minute duration limit before reading chunks`() {
        val reader = FakeStreamingPcmReader(
            sampleRate = 44_100,
            containerDurationSeconds = 901.0,
            remainingFrames = 44_100 * 10,
        )
        val sink = RecordingSink()

        val outcome = PlayAlongAudioDecoder.decodeToSink(
            openReader = { reader },
            sink = sink,
        )

        assertTrue(reader.closed)
        assertEquals(0, reader.reads)
        assertEquals(0L, sink.totalSamples)
        assertTrue(outcome is PlayAlongDecodeOutcome.DurationExceeded)
    }

    @Test
    fun `aborts mid-stream when decoded samples exceed 15-minute cap without container duration`() {
        val reader = FakeStreamingPcmReader(
            sampleRate = 11_025,
            containerDurationSeconds = null,
            remainingFrames = 11_025 * 910, // > 900s
        )
        val sink = RecordingSink()

        val outcome = PlayAlongAudioDecoder.decodeToSink(
            openReader = { reader },
            sink = sink,
        )

        assertTrue(reader.closed)
        assertTrue(outcome is PlayAlongDecodeOutcome.DurationExceeded)
        assertTrue(sink.totalSamples <= 11_025L * 905L)
    }

    @Test
    fun `cancels cooperatively between chunks and releases reader`() {
        var cancelRequested = false
        val reader = FakeStreamingPcmReader(
            sampleRate = 44_100,
            containerDurationSeconds = 20.0,
            remainingFrames = 44_100 * 20,
            onChunkRead = { idx ->
                if (idx >= 1) cancelRequested = true
            },
        )
        val sink = RecordingSink()

        val outcome = PlayAlongAudioDecoder.decodeToSink(
            openReader = { reader },
            sink = sink,
            isCancelled = { cancelRequested },
        )

        assertTrue(reader.closed)
        assertEquals(PlayAlongDecodeOutcome.Cancelled, outcome)
        assertTrue(reader.reads <= 2)
        assertTrue(sink.chunkSizes.size <= 1)
    }

    @Test
    fun `trips hard 30-second watchdog timeout and cleans up reader`() {
        var fakeNowMs = 1_000L
        val reader = FakeStreamingPcmReader(
            sampleRate = 44_100,
            containerDurationSeconds = 24.0,
            remainingFrames = 44_100 * 24,
            onChunkRead = {
                // First chunk consumes 16s, second chunk crosses the 30s watchdog deadline.
                fakeNowMs += 16_000L
            },
        )
        val sink = RecordingSink()

        val outcome = PlayAlongAudioDecoder.decodeToSink(
            openReader = { reader },
            sink = sink,
            watchdogTimeoutMs = 30_000L,
            clockMs = { fakeNowMs },
        )

        assertTrue(reader.closed)
        assertEquals(PlayAlongDecodeOutcome.TimedOut, outcome)
        assertEquals(1, sink.chunkSizes.size)
    }

    @Test
    fun `maps unsupported format exception cleanly and closes resources`() {
        var readerOpened = false
        val sink = RecordingSink()

        val outcome = PlayAlongAudioDecoder.decodeToSink(
            openReader = {
                readerOpened = true
                throw PlayAlongUnsupportedFormatException("audio/x-unknown", "No decoder available")
            },
            sink = sink,
        )

        assertTrue(readerOpened)
        assertTrue(outcome is PlayAlongDecodeOutcome.UnsupportedFormat)
        assertEquals("audio/x-unknown", (outcome as PlayAlongDecodeOutcome.UnsupportedFormat).mimeType)
        assertFalse(sink.chunkSizes.isNotEmpty())
    }
}
