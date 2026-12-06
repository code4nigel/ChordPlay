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

#include "analyzer/chord_analysis.h"

#include <cassert>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <vector>

namespace {

using bitchord::smart::ChordAnalysisResult;
using bitchord::smart::ChordQualityCode;
using bitchord::smart::StreamingChordAnalyzer;
using bitchord::smart::kChordSampleRate;

constexpr double kTwoPi = 6.28318530717958647692;
constexpr size_t kChunkSamples = 44100;  // 4.0 seconds @ 11,025 Hz

double MidiToHz(double midi, double cents_offset) {
  return 440.0 * std::pow(2.0, (midi + cents_offset / 100.0 - 69.0) / 12.0);
}

std::vector<int> ChordMidiNotes(int root, ChordQualityCode quality) {
  // Bass root in octave 3 (C3..B3, 48..59) or E2/F2/G2/A2 (40..47) + voicing in octave 4.
  const int bass_midi = 48 + root - (root >= 7 ? 12 : 0);
  const int r = 60 + root;
  std::vector<int> notes = {bass_midi, r};
  switch (quality) {
    case ChordQualityCode::kMajor:
      notes.push_back(r + 4);
      notes.push_back(r + 7);
      break;
    case ChordQualityCode::kMinor:
      notes.push_back(r + 3);
      notes.push_back(r + 7);
      break;
    case ChordQualityCode::kDominant7:
      notes.push_back(r + 4);
      notes.push_back(r + 7);
      notes.push_back(r + 10);
      break;
    case ChordQualityCode::kMinor7:
      notes.push_back(r + 3);
      notes.push_back(r + 7);
      notes.push_back(r + 10);
      break;
    case ChordQualityCode::kMajor7:
      notes.push_back(r + 4);
      notes.push_back(r + 7);
      notes.push_back(r + 11);
      break;
  }
  return notes;
}

std::vector<float> SynthesizeChord(
    int root,
    ChordQualityCode quality,
    double seconds,
    double cents_offset = 0.0,
    bool add_noise_and_clicks = false) {
  const size_t total = static_cast<size_t>(std::round(seconds * kChordSampleRate));
  std::vector<float> pcm(total, 0.0f);
  const std::vector<int> notes = ChordMidiNotes(root, quality);

  uint32_t rng = 0x9E3779B9u;
  auto next_noise = [&rng]() -> double {
    rng ^= rng << 13;
    rng ^= rng >> 17;
    rng ^= rng << 5;
    return (static_cast<double>(rng & 0xFFFFu) / 32768.0) - 1.0;
  };

  for (size_t i = 0; i < total; ++i) {
    const double t = static_cast<double>(i) / kChordSampleRate;
    double sample = 0.0;
    for (size_t n_idx = 0; n_idx < notes.size(); ++n_idx) {
      const double f = MidiToHz(static_cast<double>(notes[n_idx]), cents_offset);
      const double note_gain = (n_idx == 0) ? 0.28 : 0.24;
      sample += note_gain * (
          1.00 * std::sin(kTwoPi * f * t) +
          0.42 * std::sin(kTwoPi * 2.0 * f * t) +
          0.22 * std::sin(kTwoPi * 3.0 * f * t) +
          0.10 * std::sin(kTwoPi * 4.0 * f * t));
    }
    sample *= 0.24;

    if (add_noise_and_clicks) {
      sample += 0.045 * next_noise();
      // Inject a short percussive broadband transient every 0.5 s.
      const size_t beat_sample = i % static_cast<size_t>(kChordSampleRate * 0.5);
      if (beat_sample < 110) {
        sample += 0.35 * std::exp(-static_cast<double>(beat_sample) / 28.0) * next_noise();
      }
    }

    pcm[i] = static_cast<float>(sample);
  }
  return pcm;
}

ChordAnalysisResult AnalyzeInChunks(
    const std::vector<float>& pcm,
    const std::vector<double>& supplied_beats = {}) {
  StreamingChordAnalyzer analyzer(kChordSampleRate);
  for (size_t pos = 0; pos < pcm.size(); pos += kChunkSamples) {
    const size_t n = std::min(kChunkSamples, pcm.size() - pos);
    analyzer.FeedChunk(pcm.data() + pos, n);
  }
  return analyzer.Finalize(supplied_beats);
}

int DominantRootInRange(const ChordAnalysisResult& result, double start_sec, double end_sec) {
  double best_overlap = -1.0;
  int best_root = -1;
  for (const auto& seg : result.segments) {
    const double overlap = std::min(end_sec, seg.end_sec) - std::max(start_sec, seg.start_sec);
    if (overlap > best_overlap) {
      best_overlap = overlap;
      best_root = seg.root;
    }
  }
  return best_root;
}

void AssertSingleChord(int root, ChordQualityCode quality, double cents = 0.0, bool noisy = false) {
  const auto pcm = SynthesizeChord(root, quality, 3.0, cents, noisy);
  const auto res = AnalyzeInChunks(pcm);
  assert(!res.segments.empty());
  assert(res.segments.front().root == root);
  assert(res.segments.front().quality == static_cast<int>(quality));
  if (std::abs(cents) > 5.0) {
    assert(std::abs(res.tuning_cents - cents) < 10.0);
  }
}

void TestProgressionAmFCG() {
  struct Bar { int root; ChordQualityCode q; };
  const std::vector<Bar> prog = {
      {9, ChordQualityCode::kMinor},   // Am
      {5, ChordQualityCode::kMajor},   // F
      {0, ChordQualityCode::kMajor},   // C
      {7, ChordQualityCode::kMajor},   // G
  };
  std::vector<float> full_pcm;
  for (const auto& bar : prog) {
    auto seg = SynthesizeChord(bar.root, bar.q, 2.0);
    full_pcm.insert(full_pcm.end(), seg.begin(), seg.end());
  }

  const std::vector<double> beats = {
      0.0, 0.5, 1.0, 1.5, 2.0, 2.5, 3.0, 3.5,
      4.0, 4.5, 5.0, 5.5, 6.0, 6.5, 7.0, 7.5};
  const auto res = AnalyzeInChunks(full_pcm, beats);

  assert(res.segments.size() >= 4);
  for (const auto& seg : res.segments) {
    assert((seg.end_sec - seg.start_sec) >= 0.59);
  }
  assert(DominantRootInRange(res, 0.25, 1.75) == 9);  // Am
  assert(DominantRootInRange(res, 2.25, 3.75) == 5);  // F
  assert(DominantRootInRange(res, 4.25, 5.75) == 0);  // C
  assert(DominantRootInRange(res, 6.25, 7.75) == 7);  // G
  assert(!res.key_label.empty());
  assert(res.bpm > 110.0 && res.bpm < 130.0);
}

void TestSilenceAndEarlyDestroy() {
  std::vector<float> silence(kChunkSamples * 2, 0.0f);
  const auto res = AnalyzeInChunks(silence);
  assert(res.segments.empty());

  // Verify early destruction without Finalize() succeeds cleanly without crashes/leaks.
  {
    StreamingChordAnalyzer early(kChordSampleRate);
    auto chunk = SynthesizeChord(0, ChordQualityCode::kMajor, 1.5);
    early.FeedChunk(chunk.data(), chunk.size());
  }
}

}  // namespace

int main() {
  // Major and minor triads
  AssertSingleChord(0, ChordQualityCode::kMajor);   // C
  AssertSingleChord(9, ChordQualityCode::kMinor);   // Am
  AssertSingleChord(7, ChordQualityCode::kMajor);   // G
  AssertSingleChord(6, ChordQualityCode::kMinor);   // F#m

  // Seventh chords
  AssertSingleChord(7, ChordQualityCode::kDominant7);  // G7
  AssertSingleChord(2, ChordQualityCode::kMinor7);     // Dm7
  AssertSingleChord(0, ChordQualityCode::kMajor7);     // Cmaj7

  // ±25 cent tuning drift invariance
  AssertSingleChord(4, ChordQualityCode::kMajor, +25.0);
  AssertSingleChord(9, ChordQualityCode::kMinor, -25.0);

  // Triad prior stability under broadband noise & percussive transients
  AssertSingleChord(9, ChordQualityCode::kMinor, 0.0, /*noisy=*/true);
  AssertSingleChord(0, ChordQualityCode::kMajor, 0.0, /*noisy=*/true);

  // Multi-bar progression
  TestProgressionAmFCG();

  // Silence + early cancellation/destroy
  TestSilenceAndEarlyDestroy();

  std::printf("All chord_analysis_test assertions passed.\n");
  return 0;
}
