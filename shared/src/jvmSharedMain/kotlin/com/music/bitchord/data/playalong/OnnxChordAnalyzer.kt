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
package com.music.bitchord.data.playalong

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.music.bitchord.playback.smart.AnalysisLog
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Optional Stage B neural chord analyzer powered by ONNX Runtime (`BTC-ISMIR19`, int8 quantized).
 *
 * Computes a bounded-RAM 6-octave octave-decimated Constant-Q Transform (`22,050 Hz`, `hop = 2048`,
 * `144` bins at `24` bins/octave, `108` frames per ~10.03 s chunk), runs quantized ONNX inference
 * with CPU arena & memory pattern optimization disabled (avoiding retained native heap spikes),
 * and produces a beat-aligned & Viterbi-smoothed [ChordTimeline] matching Stage A's exact schema.
 */
class OnnxChordAnalyzer(
    private val modelPath: () -> String?,
    private val inferenceThreads: () -> Int = { 2 },
) : AutoCloseable {

    @Volatile
    private var session: OrtSession? = null

    @Volatile
    private var sessionThreads: Int = 0

    @Volatile
    private var loadedModelPath: String? = null

    private val lock = Any()

    private fun getOrCreateSession(): OrtSession? {
        val path = modelPath()?.takeIf { it.isNotBlank() } ?: return null
        val threads = inferenceThreads().coerceIn(1, 4)
        session?.takeIf { sessionThreads == threads && loadedModelPath == path }?.let { return it }

        synchronized(lock) {
            session?.takeIf { sessionThreads == threads && loadedModelPath == path }?.let { return it }
            runCatching { session?.close() }
            session = null
            loadedModelPath = null

            val file = File(path)
            if (!file.exists() || !file.isFile || file.length() <= 0L) return null

            return try {
                val options = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(threads)
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                    setCPUArenaAllocator(false)
                    setMemoryPatternOptimization(false)
                }
                OrtEnvironment.getEnvironment().createSession(file.absolutePath, options).also {
                    session = it
                    sessionThreads = threads
                    loadedModelPath = path
                }
            } catch (t: Throwable) {
                AnalysisLog.warn("Stage B ONNX session initialization failed", t)
                null
            }
        }
    }

    /** Opens a streaming Stage B analysis session or returns null if the model cannot load. */
    fun openSession(): AnalysisSession? {
        val active = getOrCreateSession() ?: return null
        return AnalysisSession(active)
    }

    override fun close() {
        synchronized(lock) {
            runCatching { session?.close() }
            session = null
            loadedModelPath = null
        }
    }

    inner class AnalysisSession internal constructor(
        private val ortSession: OrtSession,
    ) : AutoCloseable {

        private val chunkSamples = FloatArray(CHUNK_SAMPLES)
        private var chunkFilled = 0
        private var totalSamplesFed = 0L
        private val frameProbabilities = ArrayList<FloatArray>(1600)
        private var aborted = false

        fun feedChunk(samples: FloatArray, count: Int = samples.size) {
            if (aborted || samples.isEmpty() || count <= 0) return
            val limit = min(samples.size, count)
            var offset = 0
            while (offset < limit && !aborted) {
                val copyCount = min(limit - offset, CHUNK_SAMPLES - chunkFilled)
                System.arraycopy(samples, offset, chunkSamples, chunkFilled, copyCount)
                chunkFilled += copyCount
                totalSamplesFed += copyCount
                offset += copyCount
                if (chunkFilled == CHUNK_SAMPLES) {
                    processWindow(validFrames = FRAMES_PER_CHUNK)
                    chunkFilled = 0
                }
            }
        }

        fun finalize(
            trackId: String,
            suppliedBeatsSec: DoubleArray? = null,
        ): ChordTimeline? {
            if (aborted || trackId.isBlank() || totalSamplesFed <= 0L) return null
            if (chunkFilled > 0) {
                chunkSamples.fill(0f, chunkFilled, CHUNK_SAMPLES)
                val validFrames = ((chunkFilled + HOP_LENGTH - 1) / HOP_LENGTH).coerceIn(1, FRAMES_PER_CHUNK)
                processWindow(validFrames = validFrames)
                chunkFilled = 0
            }
            if (frameProbabilities.isEmpty()) return null
            return decodeTimeline(
                trackId = trackId,
                frameProbs = frameProbabilities,
                suppliedBeatsSec = suppliedBeatsSec,
            )
        }

        private fun processWindow(validFrames: Int) {
            try {
                val features = extractCqtWindow(chunkSamples)
                val env = OrtEnvironment.getEnvironment()
                val inputShape = longArrayOf(1L, FRAMES_PER_CHUNK.toLong(), N_BINS.toLong())
                val rawOut: Any? = OnnxTensor.createTensor(env, FloatBuffer.wrap(features), inputShape).use { tensor ->
                    ortSession.run(mapOf(INPUT_NAME to tensor)).use { results ->
                        results[0].value
                    }
                }
                val batchLogits = rawOut as? Array<*> ?: return
                val seqLogits = batchLogits.firstOrNull() as? Array<*> ?: return
                for (f in 0 until min(validFrames, seqLogits.size)) {
                    val frameLogits = seqLogits[f] as? FloatArray ?: continue
                    if (frameLogits.size == NUM_CLASSES) {
                        frameProbabilities.add(softmax(frameLogits))
                    }
                }
            } catch (t: Throwable) {
                AnalysisLog.warn("Stage B ONNX inference window failed; triggering Stage A fallback", t)
                aborted = true
            }
        }

        override fun close() {
            frameProbabilities.clear()
            chunkFilled = 0
        }
    }

    companion object {
        const val SAMPLE_RATE = 22_050.0
        const val HOP_LENGTH = 2048
        const val FRAMES_PER_CHUNK = 108
        const val CHUNK_SAMPLES = FRAMES_PER_CHUNK * HOP_LENGTH // 221,184 (~10.03 s)
        const val N_BINS = 144
        const val BINS_PER_OCTAVE = 24
        const val NUM_OCTAVES = 6
        const val NUM_CLASSES = 170
        const val FMIN_HZ = 32.70319566257483 // MIDI 24 (C1)
        const val INPUT_NAME = "cqt"

        private const val STAY_PROB_BONUS = 2.6
        private const val MIN_SEGMENT_MS = 350L
        private const val FRAME_DURATION_SEC = HOP_LENGTH / SAMPLE_RATE

        private val topOctaveKernels: List<CqtKernel> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
            buildTopOctaveKernels()
        }

        private data class CqtKernel(
            val length: Int,
            val cosKernel: FloatArray,
            val sinKernel: FloatArray,
        )

        private fun buildTopOctaveKernels(): List<CqtKernel> {
            val q = 1.0 / (2.0.pow(1.0 / BINS_PER_OCTAVE) - 1.0)
            val topFmin = FMIN_HZ * 2.0.pow((NUM_OCTAVES - 1).toDouble())
            val list = ArrayList<CqtKernel>(BINS_PER_OCTAVE)
            for (b in 0 until BINS_PER_OCTAVE) {
                val fk = topFmin * 2.0.pow(b.toDouble() / BINS_PER_OCTAVE)
                val length = (q * SAMPLE_RATE / fk * 2.2).roundToInt().coerceAtLeast(64)
                val win = DoubleArray(length)
                var winSum = 0.0
                for (n in 0 until length) {
                    val w = if (length > 1) 0.5 * (1.0 - cos(2.0 * PI * n / (length - 1))) else 1.0
                    win[n] = w
                    winSum += w
                }
                val norm = if (winSum > 0.0) sqrt(length.toDouble()) / winSum else 1.0
                val kc = FloatArray(length)
                val ks = FloatArray(length)
                for (n in 0 until length) {
                    val phase = 2.0 * PI * fk * n / SAMPLE_RATE
                    val amp = win[n] * norm
                    kc[n] = (amp * cos(phase)).toFloat()
                    ks[n] = (amp * sin(phase)).toFloat()
                }
                list.add(CqtKernel(length, kc, ks))
            }
            return list
        }

        /**
         * Extracts Z-normalized log-CQT features matching `[FRAMES_PER_CHUNK, N_BINS]`
         * row-major for ONNX `[1, 108, 144]` input using octave-by-octave 2x decimation.
         */
        internal fun extractCqtWindow(pcmChunk: FloatArray): FloatArray {
            val cqt = FloatArray(FRAMES_PER_CHUNK * N_BINS)
            val kernels = topOctaveKernels
            var cur = if (pcmChunk.size == CHUNK_SAMPLES) pcmChunk else pcmChunk.copyOf(CHUNK_SAMPLES)
            var sum = 0.0
            var sumSq = 0.0

            for (octIdx in (NUM_OCTAVES - 1) downTo 0) {
                val shift = (NUM_OCTAVES - 1) - octIdx
                val stride = HOP_LENGTH shr shift
                val gain = sqrt((1 shl shift).toDouble()).toFloat()
                val baseBin = octIdx * BINS_PER_OCTAVE

                for (f in 0 until FRAMES_PER_CHUNK) {
                    val center = f * stride
                    val rowOffset = f * N_BINS + baseBin
                    for (b in 0 until BINS_PER_OCTAVE) {
                        val kernel = kernels[b]
                        val len = kernel.length
                        val start = center - (len / 2)
                        var re = 0f
                        var im = 0f
                        val vs = max(0, start)
                        val ve = min(cur.size, start + len)
                        val kc = kernel.cosKernel
                        val ks = kernel.sinKernel
                        var k = vs - start
                        for (idx in vs until ve) {
                            val sample = cur[idx]
                            re += sample * kc[k]
                            im += sample * ks[k]
                            k++
                        }
                        val mag = hypot(re.toDouble(), im.toDouble()).toFloat() * gain
                        val logVal = ln(mag + 1e-6f)
                        cqt[rowOffset + b] = logVal
                        sum += logVal
                        sumSq += (logVal * logVal).toDouble()
                    }
                }
                if (octIdx > 0) {
                    cur = decimateByTwo(cur)
                }
            }

            val total = (FRAMES_PER_CHUNK * N_BINS).toDouble()
            val mean = (sum / total).toFloat()
            val variance = max(0.0, (sumSq / total) - (mean.toDouble() * mean.toDouble()))
            val stdInv = 1f / (sqrt(variance).toFloat() + 1e-6f)
            for (i in cqt.indices) {
                cqt[i] = (cqt[i] - mean) * stdInv
            }
            return cqt
        }

        private fun decimateByTwo(input: FloatArray): FloatArray {
            if (input.size <= 2) return FloatArray(1) { input.firstOrNull() ?: 0f }
            val outLen = (input.size + 1) / 2
            val out = FloatArray(outLen)
            val last = input.lastIndex
            var i = 0
            var o = 0
            while (i < input.size && o < outLen) {
                val x0 = input[(i - 2).coerceIn(0, last)]
                val x1 = input[(i - 1).coerceIn(0, last)]
                val x2 = input[i]
                val x3 = input[(i + 1).coerceIn(0, last)]
                val x4 = input[(i + 2).coerceIn(0, last)]
                out[o++] = 0.0625f * x0 + 0.25f * x1 + 0.375f * x2 + 0.25f * x3 + 0.0625f * x4
                i += 2
            }
            return out
        }

        private fun softmax(logits: FloatArray): FloatArray {
            var maxVal = Float.NEGATIVE_INFINITY
            for (v in logits) if (v > maxVal) maxVal = v
            val probs = FloatArray(logits.size)
            var sum = 0.0
            for (i in logits.indices) {
                val e = exp((logits[i] - maxVal).toDouble())
                probs[i] = e.toFloat()
                sum += e
            }
            val inv = if (sum > 0.0) (1.0 / sum).toFloat() else 1f / logits.size
            for (i in probs.indices) probs[i] *= inv
            return probs
        }

        internal fun mapClassToChordSymbol(classIndex: Int): ChordSymbol? {
            if (classIndex !in 0..167) return null // 168 = X, 169 = N
            val rootSemitone = classIndex / 14
            val qualityIdx = classIndex % 14
            val quality = when (qualityIdx) {
                0 -> ChordQuality.MINOR
                1 -> ChordQuality.MAJOR
                2, 10, 11 -> ChordQuality.DIMINISHED
                3, 5 -> ChordQuality.MAJOR
                4 -> ChordQuality.MINOR
                6, 7 -> ChordQuality.MINOR_SEVENTH
                8 -> ChordQuality.MAJOR_SEVENTH
                9 -> ChordQuality.SEVENTH
                12 -> ChordQuality.SUS2
                13 -> ChordQuality.SUS4
                else -> return null
            }
            return ChordSymbol(
                root = PitchClass.fromSemitone(rootSemitone),
                quality = quality,
            )
        }

        internal fun decodeTimeline(
            trackId: String,
            frameProbs: List<FloatArray>,
            suppliedBeatsSec: DoubleArray?,
        ): ChordTimeline? {
            if (frameProbs.isEmpty()) return null
            val numFrames = frameProbs.size
            val totalDurationMs = (numFrames * FRAME_DURATION_SEC * 1000.0).roundToLong().coerceAtLeast(1L)

            val rawSpans = if (suppliedBeatsSec != null && suppliedBeatsSec.size >= 2) {
                poolOverBeats(frameProbs, suppliedBeatsSec, totalDurationMs)
            } else {
                viterbiFrames(frameProbs, totalDurationMs)
            }

            if (rawSpans.isEmpty()) return null

            // Merge contiguous identical chords and absorb tiny < 350ms transient glitches
            val merged = ArrayList<ChordSegment>(rawSpans.size)
            for (span in rawSpans) {
                if (span.chord == null) continue
                val prev = merged.lastOrNull()
                if (prev != null && prev.chord == span.chord) {
                    val conf = listOfNotNull(prev.confidence, span.confidence).average().toFloat()
                    merged[merged.lastIndex] = prev.copy(endMs = span.endMs, confidence = conf)
                } else if (prev != null && span.endMs - span.startMs < MIN_SEGMENT_MS) {
                    merged[merged.lastIndex] = prev.copy(endMs = span.endMs)
                } else {
                    merged.add(
                        ChordSegment(
                            id = "${trackId}_${merged.size}",
                            chord = span.chord,
                            startMs = span.startMs,
                            endMs = span.endMs,
                            confidence = span.confidence,
                        ),
                    )
                }
            }
            if (merged.isEmpty()) return null

            val normalized = merged.mapIndexed { idx, seg -> seg.copy(id = "${trackId}_$idx") }
            val bpm = estimateBpm(suppliedBeatsSec)
            val keyLabel = estimateKeyLabel(normalized)

            return ChordTimeline(
                trackId = trackId,
                keyLabel = keyLabel,
                bpm = bpm,
                segments = normalized,
                isPreview = false,
            )
        }

        private data class DecodedSpan(
            val chord: ChordSymbol?,
            val startMs: Long,
            val endMs: Long,
            val confidence: Float,
        )

        private fun poolOverBeats(
            frameProbs: List<FloatArray>,
            beatsSec: DoubleArray,
            totalDurationMs: Long,
        ): List<DecodedSpan> {
            val out = ArrayList<DecodedSpan>(beatsSec.size)
            val sumProbs = DoubleArray(NUM_CLASSES)
            for (i in 0 until beatsSec.size - 1) {
                val startSec = beatsSec[i].coerceAtLeast(0.0)
                val endSec = beatsSec[i + 1]
                if (endSec <= startSec) continue
                val startFrame = (startSec / FRAME_DURATION_SEC).toInt().coerceIn(0, frameProbs.lastIndex)
                val endFrame = (endSec / FRAME_DURATION_SEC).toInt().coerceIn(startFrame + 1, frameProbs.size)
                sumProbs.fill(0.0)
                var count = 0
                for (f in startFrame until endFrame) {
                    val p = frameProbs[f]
                    for (c in 0 until NUM_CLASSES) sumProbs[c] += p[c]
                    count++
                }
                if (count <= 0) continue
                var bestIdx = 169
                var bestVal = -1.0
                for (c in 0 until NUM_CLASSES) {
                    val avg = sumProbs[c] / count
                    if (avg > bestVal) {
                        bestVal = avg
                        bestIdx = c
                    }
                }
                val startMs = (startSec * 1000.0).roundToLong().coerceIn(0L, totalDurationMs - 1L)
                val endMs = (endSec * 1000.0).roundToLong().coerceIn(startMs + 1L, totalDurationMs)
                out.add(
                    DecodedSpan(
                        chord = mapClassToChordSymbol(bestIdx),
                        startMs = startMs,
                        endMs = endMs,
                        confidence = bestVal.toFloat().coerceIn(0f, 1f),
                    ),
                )
            }
            return out
        }

        private fun viterbiFrames(
            frameProbs: List<FloatArray>,
            totalDurationMs: Long,
        ): List<DecodedSpan> {
            val n = frameProbs.size
            val dp = DoubleArray(NUM_CLASSES)
            val nextDp = DoubleArray(NUM_CLASSES)
            val backPointers = Array(n) { IntArray(NUM_CLASSES) }

            val first = frameProbs[0]
            for (c in 0 until NUM_CLASSES) {
                dp[c] = ln(first[c].toDouble().coerceAtLeast(1e-7))
            }

            for (t in 1 until n) {
                val p = frameProbs[t]
                var bestPrev = 0
                var bestPrevVal = Double.NEGATIVE_INFINITY
                for (c in 0 until NUM_CLASSES) {
                    if (dp[c] > bestPrevVal) {
                        bestPrevVal = dp[c]
                        bestPrev = c
                    }
                }
                val bp = backPointers[t]
                for (c in 0 until NUM_CLASSES) {
                    val stay = dp[c] + STAY_PROB_BONUS
                    val transition = if (stay >= bestPrevVal) {
                        bp[c] = c
                        stay
                    } else {
                        bp[c] = bestPrev
                        bestPrevVal
                    }
                    nextDp[c] = transition + ln(p[c].toDouble().coerceAtLeast(1e-7))
                }
                System.arraycopy(nextDp, 0, dp, 0, NUM_CLASSES)
            }

            val path = IntArray(n)
            var lastClass = 169
            var bestScore = Double.NEGATIVE_INFINITY
            for (c in 0 until NUM_CLASSES) {
                if (dp[c] > bestScore) {
                    bestScore = dp[c]
                    lastClass = c
                }
            }
            path[n - 1] = lastClass
            for (t in n - 1 downTo 1) {
                path[t - 1] = backPointers[t][path[t]]
            }

            val spans = ArrayList<DecodedSpan>()
            var runStart = 0
            while (runStart < n) {
                val cls = path[runStart]
                var runEnd = runStart + 1
                var confSum = frameProbs[runStart][cls].toDouble()
                while (runEnd < n && path[runEnd] == cls) {
                    confSum += frameProbs[runEnd][cls]
                    runEnd++
                }
                val startMs = (runStart * FRAME_DURATION_SEC * 1000.0).roundToLong().coerceIn(0L, totalDurationMs - 1L)
                val endMs = (runEnd * FRAME_DURATION_SEC * 1000.0).roundToLong().coerceIn(startMs + 1L, totalDurationMs)
                spans.add(
                    DecodedSpan(
                        chord = mapClassToChordSymbol(cls),
                        startMs = startMs,
                        endMs = endMs,
                        confidence = (confSum / (runEnd - runStart)).toFloat().coerceIn(0f, 1f),
                    ),
                )
                runStart = runEnd
            }
            return spans
        }

        private fun estimateBpm(beatsSec: DoubleArray?): Int? {
            if (beatsSec == null || beatsSec.size < 4) return null
            val intervals = ArrayList<Double>(beatsSec.size - 1)
            for (i in 0 until beatsSec.size - 1) {
                val diff = beatsSec[i + 1] - beatsSec[i]
                if (diff in 0.25..2.0) intervals.add(diff)
            }
            if (intervals.isEmpty()) return null
            intervals.sort()
            val median = intervals[intervals.size / 2]
            return if (median > 0.0) (60.0 / median).roundToInt().coerceIn(40, 220) else null
        }

        private fun estimateKeyLabel(segments: List<ChordSegment>): String? {
            val weights = HashMap<ChordSymbol, Long>()
            for (seg in segments) {
                weights[seg.chord] = (weights[seg.chord] ?: 0L) + seg.durationMs
            }
            return weights.maxByOrNull { it.value }?.key?.displayName()
        }
    }
}
