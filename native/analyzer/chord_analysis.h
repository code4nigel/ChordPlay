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

#pragma once

#include <cstddef>
#include <memory>
#include <string>
#include <vector>

namespace bitchord::smart {

inline constexpr double kChordSampleRate = 11025.0;
inline constexpr size_t kChordFftSize = 4096;
inline constexpr size_t kChordHopSize = 1024;
inline constexpr double kMaxChordTrackSeconds = 900.0;

/** Chord quality indices shared across native DSP and chord_jni. */
enum class ChordQualityCode : int {
  kMajor = 0,
  kMinor = 1,
  kDominant7 = 2,
  kMinor7 = 3,
  kMajor7 = 4,
};

/**
 * Single contiguous chord segment detected by [StreamingChordAnalyzer].
 * `root == -1` indicates no-chord / silence (`N`).
 */
struct ChordSegmentResult {
  int root = -1;
  int quality = 0;
  double start_sec = 0.0;
  double end_sec = 0.0;
  double confidence = 0.0;
};

/** Final Stage A chord timeline result produced when streaming completes. */
struct ChordAnalysisResult {
  double duration = 0.0;
  double bpm = 0.0;
  std::string key_label;
  double tuning_cents = 0.0;
  std::vector<ChordSegmentResult> segments;
};

/**
 * Stateful streaming DSP chord detector.
 *
 * Expects mono Float32 PCM at [sample_rate] (normally 11,025 Hz) fed incrementally
 * via [FeedChunk] (e.g. 4-second windows). Only compact STFT frame features (~300 B/frame)
 * are retained; raw PCM beyond the overlap window is discarded immediately.
 */
class StreamingChordAnalyzer {
 public:
  explicit StreamingChordAnalyzer(double sample_rate = kChordSampleRate);
  ~StreamingChordAnalyzer();

  StreamingChordAnalyzer(const StreamingChordAnalyzer&) = delete;
  StreamingChordAnalyzer& operator=(const StreamingChordAnalyzer&) = delete;

  void FeedChunk(const float* samples, size_t count);
  ChordAnalysisResult Finalize(const std::vector<double>& supplied_beats = {});

 private:
  struct Impl;
  std::unique_ptr<Impl> impl_;
};

}  // namespace bitchord::smart
