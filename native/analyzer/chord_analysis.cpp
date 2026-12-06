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

#include <algorithm>
#include <array>
#include <cmath>
#include <complex>
#include <numeric>
#include <vector>

namespace bitchord::smart {
namespace {

constexpr double kPi = 3.14159265358979323846;
constexpr int kNumChromaBins = 12;
constexpr int kSubBinsPerSemitone = 3;
constexpr int kNumSubChromaBins = kNumChromaBins * kSubBinsPerSemitone;  // 36
constexpr int kNumRoots = 12;
constexpr int kNumChordQualities = 5;
constexpr int kNumChordStates = kNumRoots * kNumChordQualities;  // 60
constexpr int kNoChordState = kNumChordStates;                    // 60 (state 61st)
constexpr int kTotalHmmStates = kNumChordStates + 1;              // 61

constexpr double kBassLowHz = 60.0;
constexpr double kBassHighHz = 250.0;
constexpr double kHarmLowHz = 250.0;
constexpr double kHarmHighHz = 2000.0;
constexpr double kTuningLowHz = 130.0;
constexpr double kTuningHighHz = 1800.0;
constexpr double kFluxHighHz = 4000.0;

constexpr double kMinSegmentSeconds = 0.60;
constexpr double kSilenceRmsFloor = 0.008;
constexpr double kSilencePeakRatio = 0.05;
constexpr double kTriadPriorBonus = 0.08;
constexpr double kKeyCompatBonus = 0.035;
constexpr double kEmissionScale = 8.0;
constexpr double kSelfTransitionBonus = 1.25;  // Added as transition penalty (-kSelfTransitionBonus on switches)

double Clamp(double value, double minimum, double maximum) {
  return std::max(minimum, std::min(maximum, value));
}

struct CompactFrame {
  double time_sec = 0.0;
  double rms = 0.0;
  double onset_flux = 0.0;
  std::array<float, kNumSubChromaBins> bass_36{};
  std::array<float, kNumSubChromaBins> harm_36{};
};

struct BeatWindow {
  double start_sec = 0.0;
  double end_sec = 0.0;
  double rms = 0.0;
  double harm_energy = 0.0;
  double bass_energy = 0.0;
  std::array<double, kNumChromaBins> bass_12{};
  std::array<double, kNumChromaBins> harm_12{};
};

void NormalizeL2(std::array<double, kNumChromaBins>& vec) {
  double sum_sq = 0.0;
  for (double v : vec) {
    sum_sq += v * v;
  }
  if (sum_sq <= 1e-18) {
    vec.fill(0.0);
    return;
  }
  const double inv = 1.0 / std::sqrt(sum_sq);
  for (double& v : vec) {
    v *= inv;
  }
}

double DotProduct(
    const std::array<double, kNumChromaBins>& a,
    const std::array<double, kNumChromaBins>& b) {
  double acc = 0.0;
  for (int i = 0; i < kNumChromaBins; ++i) {
    acc += a[i] * b[i];
  }
  return acc;
}

double ComputeBandMedian(const std::vector<double>& mag, size_t lo_bin, size_t hi_bin) {
  if (hi_bin <= lo_bin || hi_bin > mag.size()) return 0.0;
  std::vector<double> scratch;
  scratch.reserve(hi_bin - lo_bin);
  for (size_t k = lo_bin; k < hi_bin; ++k) {
    scratch.push_back(mag[k]);
  }
  if (scratch.empty()) return 0.0;
  const size_t mid = scratch.size() / 2;
  std::nth_element(scratch.begin(), scratch.begin() + mid, scratch.end());
  return scratch[mid];
}

void SplatSubBin(std::array<float, kNumSubChromaBins>& target, double sub_pos, double weight) {
  double wrapped = std::fmod(sub_pos, static_cast<double>(kNumSubChromaBins));
  if (wrapped < 0.0) wrapped += static_cast<double>(kNumSubChromaBins);
  const int lo = static_cast<int>(std::floor(wrapped)) % kNumSubChromaBins;
  const int hi = (lo + 1) % kNumSubChromaBins;
  const double frac = wrapped - std::floor(wrapped);
  target[lo] += static_cast<float>(weight * (1.0 - frac));
  target[hi] += static_cast<float>(weight * frac);
}

void Fold36To12(
    const std::array<float, kNumSubChromaBins>& src_36,
    double tuning_subbin_shift,
    std::array<double, kNumChromaBins>& out_12) {
  // Each semitone pc sits at nominal sub-bin center (pc * 3) + tuning_subbin_shift.
  // A raised-cosine kernel of half-width 1.5 sub-bins (~±50 cents) cleanly collects
  // tuned energy into the closest semitone without cross-semitone blur.
  out_12.fill(0.0);
  constexpr double kHalfWidth = 1.5;
  for (int pc = 0; pc < kNumChromaBins; ++pc) {
    const double center = static_cast<double>(pc * kSubBinsPerSemitone) + tuning_subbin_shift;
    double acc = 0.0;
    for (int offset = -2; offset <= 2; ++offset) {
      const int idx = ((static_cast<int>(std::round(center)) + offset) % kNumSubChromaBins + kNumSubChromaBins) % kNumSubChromaBins;
      // Signed circular distance in [-18, +18].
      double dist = static_cast<double>(idx) - center;
      while (dist > 18.0) dist -= 36.0;
      while (dist < -18.0) dist += 36.0;
      const double abs_dist = std::abs(dist);
      if (abs_dist < kHalfWidth) {
        const double weight = 0.5 * (1.0 + std::cos(kPi * abs_dist / kHalfWidth));
        acc += static_cast<double>(src_36[idx]) * weight;
      }
    }
    out_12[pc] = acc;
  }
}

std::vector<std::array<double, kNumChromaBins>> MedianFilterFrames(
    const std::vector<std::array<double, kNumChromaBins>>& input,
    int window_radius) {
  if (input.size() <= 2 || window_radius <= 0) return input;
  std::vector<std::array<double, kNumChromaBins>> output(input.size());
  std::vector<double> scratch;
  scratch.reserve(static_cast<size_t>(window_radius * 2 + 1));

  for (size_t i = 0; i < input.size(); ++i) {
    const size_t lo = (i > static_cast<size_t>(window_radius)) ? (i - static_cast<size_t>(window_radius)) : 0;
    const size_t hi = std::min(input.size() - 1, i + static_cast<size_t>(window_radius));
    for (int pc = 0; pc < kNumChromaBins; ++pc) {
      scratch.clear();
      for (size_t j = lo; j <= hi; ++j) {
        scratch.push_back(input[j][pc]);
      }
      const size_t mid = scratch.size() / 2;
      std::nth_element(scratch.begin(), scratch.begin() + mid, scratch.end());
      output[i][pc] = scratch[mid];
    }
  }
  return output;
}

struct KeyEstimate {
  int root = 0;
  bool is_minor = false;
  double confidence = 0.0;
  std::string label;
};

KeyEstimate EstimateGlobalKey(const std::array<double, kNumChromaBins>& chroma) {
  static constexpr std::array<double, 12> kMajorProfile = {
      6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88};
  static constexpr std::array<double, 12> kMinorProfile = {
      6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17};
  static constexpr std::array<const char*, 12> kKeyNames = {
      "C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B"};

  double chroma_mean = 0.0;
  for (double v : chroma) chroma_mean += v;
  chroma_mean /= 12.0;

  double chroma_var = 0.0;
  for (double v : chroma) {
    const double d = v - chroma_mean;
    chroma_var += d * d;
  }
  if (chroma_var <= 1e-18) {
    return {};
  }

  auto pearson = [&](const std::array<double, 12>& profile, int root) {
    double prof_mean = 0.0;
    for (double v : profile) prof_mean += v;
    prof_mean /= 12.0;
    double num = 0.0;
    double prof_var = 0.0;
    for (int pc = 0; pc < 12; ++pc) {
      const double x = chroma[pc] - chroma_mean;
      const double y = profile[(pc + 12 - root) % 12] - prof_mean;
      num += x * y;
      prof_var += y * y;
    }
    const double denom = std::sqrt(chroma_var * prof_var);
    return denom > 1e-18 ? (num / denom) : 0.0;
  };

  double best_score = -1e9;
  double second_score = -1e9;
  int best_root = 0;
  bool best_minor = false;

  for (int root = 0; root < 12; ++root) {
    const double maj = pearson(kMajorProfile, root);
    if (maj > best_score) {
      second_score = best_score;
      best_score = maj;
      best_root = root;
      best_minor = false;
    } else if (maj > second_score) {
      second_score = maj;
    }

    const double min = pearson(kMinorProfile, root);
    if (min > best_score) {
      second_score = best_score;
      best_score = min;
      best_root = root;
      best_minor = true;
    } else if (min > second_score) {
      second_score = min;
    }
  }

  KeyEstimate out;
  out.root = best_root;
  out.is_minor = best_minor;
  out.confidence = Clamp((best_score - second_score) * 2.5, 0.0, 1.0);
  out.label = std::string(kKeyNames[best_root]) + (best_minor ? " minor" : " major");
  return out;
}

bool IsChordDiatonicToKey(int chord_root, int chord_quality, const KeyEstimate& key) {
  const int rel = (chord_root + 12 - key.root) % 12;
  const ChordQualityCode q = static_cast<ChordQualityCode>(chord_quality);
  if (!key.is_minor) {
    // Major key scale degrees: I (maj/maj7), ii (min/m7), iii (min/m7), IV (maj/maj7),
    // V (maj/7), vi (min/m7).
    switch (rel) {
      case 0:
      case 5:
        return q == ChordQualityCode::kMajor || q == ChordQualityCode::kMajor7;
      case 7:
        return q == ChordQualityCode::kMajor || q == ChordQualityCode::kDominant7;
      case 2:
      case 4:
      case 9:
        return q == ChordQualityCode::kMinor || q == ChordQualityCode::kMinor7;
      default:
        return false;
    }
  } else {
    // Natural/harmonic minor degrees: i (min/m7), III (maj/maj7), iv (min/m7),
    // v/V (min/maj/7), VI (maj/maj7), VII (maj/7).
    switch (rel) {
      case 0:
      case 5:
        return q == ChordQualityCode::kMinor || q == ChordQualityCode::kMinor7;
      case 3:
      case 8:
        return q == ChordQualityCode::kMajor || q == ChordQualityCode::kMajor7;
      case 7:
        return q == ChordQualityCode::kMinor || q == ChordQualityCode::kMajor ||
               q == ChordQualityCode::kDominant7;
      case 10:
        return q == ChordQualityCode::kMajor || q == ChordQualityCode::kDominant7;
      default:
        return false;
    }
  }
}

struct ChordTemplate {
  std::array<double, kNumChromaBins> harm{};
  std::array<double, kNumChromaBins> bass{};
  bool is_triad = false;
};

std::array<ChordTemplate, kNumChordStates> BuildChordTemplates() {
  std::array<ChordTemplate, kNumChordStates> templates{};
  for (int root = 0; root < kNumRoots; ++root) {
    for (int q_idx = 0; q_idx < kNumChordQualities; ++q_idx) {
      ChordTemplate& tpl = templates[root * kNumChordQualities + q_idx];
      const ChordQualityCode q = static_cast<ChordQualityCode>(q_idx);
      tpl.is_triad = (q == ChordQualityCode::kMajor || q == ChordQualityCode::kMinor);

      tpl.harm[root] = 1.0;
      if (q == ChordQualityCode::kMinor || q == ChordQualityCode::kMinor7) {
        tpl.harm[(root + 3) % 12] = tpl.is_triad ? 0.95 : 0.90;
      } else {
        tpl.harm[(root + 4) % 12] = tpl.is_triad ? 0.95 : 0.90;
      }
      tpl.harm[(root + 7) % 12] = tpl.is_triad ? 0.85 : 0.80;

      if (q == ChordQualityCode::kDominant7 || q == ChordQualityCode::kMinor7) {
        tpl.harm[(root + 10) % 12] = 0.78;
      } else if (q == ChordQualityCode::kMajor7) {
        tpl.harm[(root + 11) % 12] = 0.78;
      }
      NormalizeL2(tpl.harm);

      tpl.bass[root] = 1.0;
      tpl.bass[(root + 7) % 12] = 0.35;
      NormalizeL2(tpl.bass);
    }
  }
  return templates;
}

std::vector<double> BuildBeatBoundaries(
    const std::vector<CompactFrame>& frames,
    const std::vector<double>& supplied_beats,
    double duration_sec,
    double frame_period_sec,
    double& out_bpm) {
  out_bpm = 0.0;
  std::vector<double> grid;

  if (duration_sec <= 0.0) {
    return grid;
  }

  // Prefer validated caller-supplied beat timestamps when available.
  std::vector<double> clean_supplied;
  clean_supplied.reserve(supplied_beats.size());
  for (double b : supplied_beats) {
    if (std::isfinite(b) && b >= 0.0 && b <= duration_sec) {
      if (clean_supplied.empty() || b > clean_supplied.back() + 0.15) {
        clean_supplied.push_back(b);
      }
    }
  }

  if (clean_supplied.size() >= 2) {
    std::vector<double> intervals;
    intervals.reserve(clean_supplied.size() - 1);
    for (size_t i = 1; i < clean_supplied.size(); ++i) {
      const double diff = clean_supplied[i] - clean_supplied[i - 1];
      if (diff >= 0.25 && diff <= 2.0) {
        intervals.push_back(diff);
      }
    }
    if (!intervals.empty()) {
      std::sort(intervals.begin(), intervals.end());
      const double median_interval = intervals[intervals.size() / 2];
      out_bpm = Clamp(60.0 / median_interval, 40.0, 220.0);
    }

    if (clean_supplied.front() > 0.25) {
      grid.push_back(0.0);
    } else {
      clean_supplied.front() = 0.0;
    }
    grid.insert(grid.end(), clean_supplied.begin(), clean_supplied.end());
    if (duration_sec - grid.back() > 0.20) {
      grid.push_back(duration_sec);
    } else {
      grid.back() = duration_sec;
    }
    return grid;
  }

  // Native onset autocorrelation fallback (60..180 BPM).
  if (frames.size() >= 16 && frame_period_sec > 0.0) {
    const double fps = 1.0 / frame_period_sec;
    const size_t radius = std::max<size_t>(2, static_cast<size_t>(fps * 0.35));
    std::vector<double> norm_flux(frames.size(), 0.0);
    std::vector<double> prefix(frames.size() + 1, 0.0);
    for (size_t i = 0; i < frames.size(); ++i) {
      prefix[i + 1] = prefix[i] + frames[i].onset_flux;
    }
    double max_flux = 0.0;
    for (size_t i = 0; i < frames.size(); ++i) {
      const size_t l = (i > radius) ? (i - radius) : 0;
      const size_t r = std::min(frames.size(), i + radius + 1);
      const double mean = (prefix[r] - prefix[l]) / std::max<size_t>(1, r - l);
      const double v = std::max(0.0, frames[i].onset_flux - mean);
      norm_flux[i] = v;
      max_flux = std::max(max_flux, v);
    }

    if (max_flux > 1e-6) {
      const size_t search_frames = std::min(frames.size(), static_cast<size_t>(fps * 120.0));
      const size_t min_lag = std::max<size_t>(2, static_cast<size_t>(std::floor(60.0 / 180.0 * fps)));
      const size_t max_lag = std::min(search_frames / 2, static_cast<size_t>(std::ceil(60.0 / 60.0 * fps)));

      if (max_lag > min_lag + 2) {
        std::vector<double> corr(max_lag + 1, 0.0);
        double energy = 0.0;
        for (size_t i = 0; i < search_frames; ++i) {
          energy += norm_flux[i] * norm_flux[i];
        }

        if (energy > 1e-9) {
          double best_corr = 0.0;
          size_t best_lag = min_lag;
          for (size_t lag = min_lag; lag <= max_lag; ++lag) {
            double dot = 0.0;
            for (size_t i = lag; i < search_frames; ++i) {
              dot += norm_flux[i] * norm_flux[i - lag];
            }
            // Gently prefer the standard 85-150 BPM band over sub-harmonics.
            const double cand_bpm = 60.0 / (static_cast<double>(lag) * frame_period_sec);
            const double prior = (cand_bpm >= 80.0 && cand_bpm <= 155.0) ? 1.08 : 1.0;
            corr[lag] = (dot / energy) * prior;
            if (corr[lag] > best_corr) {
              best_corr = corr[lag];
              best_lag = lag;
            }
          }

          if (best_corr >= 0.24) {
            double refined_lag = static_cast<double>(best_lag);
            if (best_lag > min_lag && best_lag < max_lag) {
              const double y0 = corr[best_lag - 1];
              const double y1 = corr[best_lag];
              const double y2 = corr[best_lag + 1];
              const double denom = y0 - 2.0 * y1 + y2;
              if (std::abs(denom) > 1e-12) {
                refined_lag += Clamp(0.5 * (y0 - y2) / denom, -0.5, 0.5);
              }
            }
            const double beat_sec = refined_lag * frame_period_sec;
            out_bpm = Clamp(60.0 / beat_sec, 60.0, 180.0);

            // Pick best phase offset maximizing onset flux on the beat grid.
            const size_t phase_steps = std::max<size_t>(1, best_lag);
            double best_phase_score = -1.0;
            double best_phase_sec = 0.0;
            for (size_t p = 0; p < phase_steps; ++p) {
              const double p_sec = static_cast<double>(p) * frame_period_sec;
              double score = 0.0;
              for (double t = p_sec; t < std::min(duration_sec, 60.0); t += beat_sec) {
                const size_t f_idx = std::min(frames.size() - 1, static_cast<size_t>(std::round(t / frame_period_sec)));
                score += norm_flux[f_idx];
              }
              if (score > best_phase_score) {
                best_phase_score = score;
                best_phase_sec = p_sec;
              }
            }

            grid.push_back(0.0);
            double cursor = (best_phase_sec > 0.20) ? best_phase_sec : beat_sec;
            while (cursor < duration_sec - 0.15) {
              grid.push_back(cursor);
              cursor += beat_sec;
            }
            grid.push_back(duration_sec);
            return grid;
          }
        }
      }
    }
  }

  // Adaptive fallback: uniform 0.5-second windows when rhythmic beat periodicity is absent
  // (such as ambient pads, rubato acoustic passages, or clean beatless progressions).
  constexpr double kFallbackStepSec = 0.50;
  grid.push_back(0.0);
  double t = kFallbackStepSec;
  while (t < duration_sec - 0.15) {
    grid.push_back(t);
    t += kFallbackStepSec;
  }
  grid.push_back(duration_sec);
  return grid;
}

}  // namespace

struct StreamingChordAnalyzer::Impl {
  double sample_rate = kChordSampleRate;
  size_t max_samples = 0;
  size_t total_samples = 0;
  size_t processed_hops = 0;

  double tuning_cos = 0.0;
  double tuning_sin = 0.0;

  std::vector<float> pcm_buffer;
  std::vector<double> hann_window;
  std::vector<size_t> bit_reverse;
  std::vector<std::complex<double>> fft_twiddles;
  std::vector<std::complex<double>> fft_buf;
  std::vector<double> mag_buf;
  std::vector<double> prev_log_mag;
  std::vector<CompactFrame> frames;
  bool has_prev_frame = false;

  explicit Impl(double rate)
      : sample_rate(rate > 1000.0 ? rate : kChordSampleRate),
        max_samples(static_cast<size_t>(kMaxChordTrackSeconds * sample_rate)),
        hann_window(kChordFftSize, 0.0),
        bit_reverse(kChordFftSize, 0),
        fft_twiddles(kChordFftSize / 2),
        fft_buf(kChordFftSize),
        mag_buf(kChordFftSize / 2 + 1, 0.0),
        prev_log_mag(kChordFftSize / 2 + 1, 0.0) {
    pcm_buffer.reserve(kChordFftSize * 2);

    for (size_t n = 0; n < kChordFftSize; ++n) {
      hann_window[n] = 0.5 * (1.0 - std::cos(2.0 * kPi * static_cast<double>(n) / static_cast<double>(kChordFftSize - 1)));
    }

    size_t log_n = 0;
    while ((size_t{1} << log_n) < kChordFftSize) ++log_n;
    for (size_t i = 0; i < kChordFftSize; ++i) {
      size_t rev = 0;
      for (size_t b = 0; b < log_n; ++b) {
        if ((i >> b) & 1U) rev |= (size_t{1} << (log_n - 1 - b));
      }
      bit_reverse[i] = rev;
    }

    for (size_t k = 0; k < kChordFftSize / 2; ++k) {
      const double angle = -2.0 * kPi * static_cast<double>(k) / static_cast<double>(kChordFftSize);
      fft_twiddles[k] = std::complex<double>(std::cos(angle), std::sin(angle));
    }
  }

  void RunFftInPlace() {
    for (size_t i = 0; i < kChordFftSize; ++i) {
      const size_t j = bit_reverse[i];
      if (i < j) std::swap(fft_buf[i], fft_buf[j]);
    }
    for (size_t half = 1; half < kChordFftSize; half <<= 1) {
      const size_t step = kChordFftSize / (half * 2);
      for (size_t start = 0; start < kChordFftSize; start += half * 2) {
        for (size_t k = 0; k < half; ++k) {
          const auto even = fft_buf[start + k];
          const auto odd = fft_buf[start + k + half] * fft_twiddles[k * step];
          fft_buf[start + k] = even + odd;
          fft_buf[start + k + half] = even - odd;
        }
      }
    }
  }

  void ProcessOneWindow(const float* window_samples) {
    double sum_sq = 0.0;
    for (size_t n = 0; n < kChordFftSize; ++n) {
      const double s = static_cast<double>(window_samples[n]);
      sum_sq += s * s;
      fft_buf[n] = std::complex<double>(s * hann_window[n], 0.0);
    }

    CompactFrame frame;
    frame.time_sec = (static_cast<double>(processed_hops * kChordHopSize) + static_cast<double>(kChordFftSize) * 0.5) / sample_rate;
    frame.rms = std::sqrt(sum_sq / static_cast<double>(kChordFftSize));

    RunFftInPlace();

    const size_t nyquist_bin = kChordFftSize / 2;
    const double scale = 1.0 / (static_cast<double>(kChordFftSize) * 0.25);
    const double bin_hz = sample_rate / static_cast<double>(kChordFftSize);
    const size_t flux_max_bin = std::min(nyquist_bin, static_cast<size_t>(std::floor(kFluxHighHz / bin_hz)));

    double flux = 0.0;
    for (size_t k = 0; k <= nyquist_bin; ++k) {
      const double m = std::hypot(fft_buf[k].real(), fft_buf[k].imag()) * scale;
      mag_buf[k] = m;
      if (k >= 1 && k <= flux_max_bin) {
        const double lm = std::log1p(10.0 * m);
        if (has_prev_frame) {
          const double diff = lm - prev_log_mag[k];
          if (diff > 0.0) flux += diff;
        }
        prev_log_mag[k] = lm;
      }
    }
    has_prev_frame = true;
    frame.onset_flux = flux;

    if (frame.rms > 1e-6) {
      const size_t bass_lo = std::max<size_t>(2, static_cast<size_t>(std::floor(kBassLowHz / bin_hz)));
      const size_t bass_hi = std::min(nyquist_bin, static_cast<size_t>(std::ceil(kBassHighHz / bin_hz)));
      const size_t harm_lo = std::max<size_t>(2, static_cast<size_t>(std::floor(kHarmLowHz / bin_hz)));
      const size_t harm_hi = std::min(nyquist_bin, static_cast<size_t>(std::ceil(kHarmHighHz / bin_hz)));

      const double bass_floor = 2.0 * ComputeBandMedian(mag_buf, bass_lo, bass_hi);
      const double harm_floor = 2.2 * ComputeBandMedian(mag_buf, harm_lo, harm_hi);

      auto extract_band = [&](size_t lo, size_t hi, double floor_val, double min_hz, double max_hz, std::array<float, kNumSubChromaBins>& out_36, bool update_tuning) {
        if (hi <= lo + 2) return;
        for (size_t k = lo; k < hi; ++k) {
          if (k == 0 || k >= nyquist_bin) continue;
          const double m0 = mag_buf[k];
          if (m0 <= floor_val || m0 <= 1e-5) continue;
          if (m0 < mag_buf[k - 1] || m0 < mag_buf[k + 1]) continue;
          if (m0 == mag_buf[k - 1] && m0 == mag_buf[k + 1]) continue;

          // Parabolic log-magnitude interpolation recovers continuous bin position.
          const double lm1 = std::log(std::max(mag_buf[k - 1], 1e-12));
          const double l0 = std::log(std::max(m0, 1e-12));
          const double lp1 = std::log(std::max(mag_buf[k + 1], 1e-12));
          const double denom = lm1 - 2.0 * l0 + lp1;
          double delta = 0.0;
          if (std::abs(denom) > 1e-12) {
            delta = Clamp(0.5 * (lm1 - lp1) / denom, -0.5, 0.5);
          }

          const double f_hat = (static_cast<double>(k) + delta) * bin_hz;
          if (f_hat < min_hz || f_hat > max_hz) continue;

          const double c_prev = std::max(0.0, mag_buf[k - 1] - floor_val);
          const double c_mid = std::max(0.0, m0 - floor_val);
          const double c_next = std::max(0.0, mag_buf[k + 1] - floor_val);
          const double lobe_amp = std::sqrt(c_prev * c_prev + c_mid * c_mid + c_next * c_next);
          if (lobe_amp <= 0.0) continue;

          const double weight = std::pow(lobe_amp, 0.8);
          const double midi = 69.0 + 12.0 * std::log2(f_hat / 440.0);
          SplatSubBin(out_36, midi * static_cast<double>(kSubBinsPerSemitone), weight);

          if (update_tuning && f_hat >= kTuningLowHz && f_hat <= kTuningHighHz) {
            const double dev = midi - std::round(midi);
            const double theta = dev * 2.0 * kPi;
            tuning_cos += weight * std::cos(theta);
            tuning_sin += weight * std::sin(theta);
          }
        }
      };

      extract_band(bass_lo, bass_hi, bass_floor, kBassLowHz, kBassHighHz, frame.bass_36, false);
      extract_band(harm_lo, harm_hi, harm_floor, kHarmLowHz, kHarmHighHz, frame.harm_36, true);
    }

    frames.push_back(frame);
  }
};

StreamingChordAnalyzer::StreamingChordAnalyzer(double sample_rate)
    : impl_(std::make_unique<Impl>(sample_rate)) {}

StreamingChordAnalyzer::~StreamingChordAnalyzer() = default;

void StreamingChordAnalyzer::FeedChunk(const float* samples, size_t count) {
  if (!impl_ || samples == nullptr || count == 0) return;
  if (impl_->total_samples >= impl_->max_samples) return;

  const size_t remaining = impl_->max_samples - impl_->total_samples;
  const size_t accepted = std::min(count, remaining);
  const size_t prev_size = impl_->pcm_buffer.size();
  impl_->pcm_buffer.resize(prev_size + accepted);
  for (size_t i = 0; i < accepted; ++i) {
    const float s = samples[i];
    impl_->pcm_buffer[prev_size + i] = std::isfinite(s) ? s : 0.0f;
  }
  impl_->total_samples += accepted;

  size_t offset = 0;
  while (impl_->pcm_buffer.size() - offset >= kChordFftSize) {
    impl_->ProcessOneWindow(impl_->pcm_buffer.data() + offset);
    offset += kChordHopSize;
    impl_->processed_hops++;
  }

  if (offset > 0) {
    const size_t leftover = impl_->pcm_buffer.size() - offset;
    if (leftover > 0) {
      std::copy(impl_->pcm_buffer.begin() + offset, impl_->pcm_buffer.end(), impl_->pcm_buffer.begin());
    }
    impl_->pcm_buffer.resize(leftover);
  }
}

ChordAnalysisResult StreamingChordAnalyzer::Finalize(const std::vector<double>& supplied_beats) {
  ChordAnalysisResult result;
  if (!impl_ || impl_->total_samples == 0) {
    return result;
  }

  // Extract a final tail frame if meaningful unconsumed samples remain (e.g., short clips).
  if ((impl_->frames.empty() && impl_->pcm_buffer.size() >= 512) ||
      impl_->pcm_buffer.size() >= kChordFftSize / 2) {
    impl_->pcm_buffer.resize(kChordFftSize, 0.0f);
    impl_->ProcessOneWindow(impl_->pcm_buffer.data());
    impl_->processed_hops++;
  }
  impl_->pcm_buffer.clear();
  impl_->pcm_buffer.shrink_to_fit();

  const double duration_sec = static_cast<double>(impl_->total_samples) / impl_->sample_rate;
  result.duration = duration_sec;
  if (impl_->frames.empty()) {
    return result;
  }

  // Estimate global tuning drift around A=440 Hz in [-50, +50] cents.
  const double tuning_mag = std::hypot(impl_->tuning_cos, impl_->tuning_sin);
  if (tuning_mag > 1e-6) {
    result.tuning_cents = Clamp(
        100.0 * std::atan2(impl_->tuning_sin, impl_->tuning_cos) / (2.0 * kPi),
        -50.0,
        50.0);
  }
  const double tuning_shift_subbins = (result.tuning_cents / 100.0) * static_cast<double>(kSubBinsPerSemitone);

  // Fold tuning-corrected 36-bin sub-semitone profiles into 12 pitch classes and smooth transients.
  std::vector<std::array<double, kNumChromaBins>> bass_frames(impl_->frames.size());
  std::vector<std::array<double, kNumChromaBins>> harm_frames(impl_->frames.size());
  for (size_t i = 0; i < impl_->frames.size(); ++i) {
    Fold36To12(impl_->frames[i].bass_36, tuning_shift_subbins, bass_frames[i]);
    Fold36To12(impl_->frames[i].harm_36, tuning_shift_subbins, harm_frames[i]);
  }
  bass_frames = MedianFilterFrames(bass_frames, 1);  // 3-frame median
  harm_frames = MedianFilterFrames(harm_frames, 2);  // 5-frame median

  const double frame_period_sec = static_cast<double>(kChordHopSize) / impl_->sample_rate;
  const std::vector<double> boundaries = BuildBeatBoundaries(
      impl_->frames, supplied_beats, duration_sec, frame_period_sec, result.bpm);
  if (boundaries.size() < 2) {
    return result;
  }

  // Pool STFT frames into beat-synchronous windows.
  std::vector<BeatWindow> beats;
  beats.reserve(boundaries.size() - 1);
  double track_peak_rms = 0.0;
  std::array<double, kNumChromaBins> track_chroma{};

  for (size_t b = 0; b + 1 < boundaries.size(); ++b) {
    BeatWindow w;
    w.start_sec = boundaries[b];
    w.end_sec = boundaries[b + 1];
    if (w.end_sec <= w.start_sec) continue;

    int count = 0;
    double rms_sum = 0.0;
    for (size_t f = 0; f < impl_->frames.size(); ++f) {
      const double t = impl_->frames[f].time_sec;
      if (t >= w.start_sec && t < w.end_sec) {
        for (int pc = 0; pc < kNumChromaBins; ++pc) {
          w.bass_12[pc] += bass_frames[f][pc];
          w.harm_12[pc] += harm_frames[f][pc];
        }
        rms_sum += impl_->frames[f].rms;
        count++;
      }
    }

    // Short opening/closing boundary beats may not contain a frame center; bind nearest frame.
    if (count == 0) {
      const double mid_t = 0.5 * (w.start_sec + w.end_sec);
      size_t best_f = 0;
      double best_dist = 1e18;
      for (size_t f = 0; f < impl_->frames.size(); ++f) {
        const double d = std::abs(impl_->frames[f].time_sec - mid_t);
        if (d < best_dist) {
          best_dist = d;
          best_f = f;
        }
      }
      w.bass_12 = bass_frames[best_f];
      w.harm_12 = harm_frames[best_f];
      rms_sum = impl_->frames[best_f].rms;
      count = 1;
    }

    w.rms = rms_sum / static_cast<double>(count);
    track_peak_rms = std::max(track_peak_rms, w.rms);

    double b_sum = 0.0;
    double h_sum = 0.0;
    for (int pc = 0; pc < kNumChromaBins; ++pc) {
      b_sum += w.bass_12[pc];
      h_sum += w.harm_12[pc];
    }
    w.bass_energy = b_sum / static_cast<double>(count);
    w.harm_energy = h_sum / static_cast<double>(count);

    NormalizeL2(w.bass_12);
    NormalizeL2(w.harm_12);

    if (w.rms >= kSilenceRmsFloor) {
      for (int pc = 0; pc < kNumChromaBins; ++pc) {
        track_chroma[pc] += w.harm_12[pc] + 0.20 * w.bass_12[pc];
      }
    }
    beats.push_back(w);
  }

  if (beats.empty()) {
    return result;
  }

  // Silence-only tracks should emit no chord segments and zero BPM.
  if (track_peak_rms < kSilenceRmsFloor) {
    result.bpm = 0.0;
    return result;
  }

  const KeyEstimate key = EstimateGlobalKey(track_chroma);
  result.key_label = key.label;

  const auto templates = BuildChordTemplates();
  const size_t T = beats.size();

  // Compute raw cosine scores per beat & chord state, plus Viterbi DP.
  std::vector<std::array<double, kNumChordStates>> raw_scores(T);
  std::vector<std::array<double, kTotalHmmStates>> dp(T);
  std::vector<std::array<int, kTotalHmmStates>> backptr(T);

  for (size_t t = 0; t < T; ++t) {
    const BeatWindow& w = beats[t];
    const bool is_silent = (w.rms < kSilenceRmsFloor) || (w.rms < kSilencePeakRatio * track_peak_rms);

    double best_raw = 0.0;
    std::array<double, kTotalHmmStates> emission{};

    if (is_silent) {
      raw_scores[t].fill(0.0);
      emission.fill(-2.0);
      emission[kNoChordState] = 0.85 * kEmissionScale;
    } else {
      const bool has_bass = (w.bass_energy > 0.08 * std::max(w.harm_energy, 1e-6));
      const double harm_w = has_bass ? 0.78 : 1.0;
      const double bass_w = has_bass ? 0.22 : 0.0;

      for (int s = 0; s < kNumChordStates; ++s) {
        const ChordTemplate& tpl = templates[s];
        const double raw = harm_w * DotProduct(w.harm_12, tpl.harm) +
                           bass_w * DotProduct(w.bass_12, tpl.bass);
        raw_scores[t][s] = raw;
        best_raw = std::max(best_raw, raw);

        double biased = raw;
        if (tpl.is_triad) {
          biased += kTriadPriorBonus;
        }
        if (key.confidence > 0.12) {
          const int root = s / kNumChordQualities;
          const int q = s % kNumChordQualities;
          if (IsChordDiatonicToKey(root, q, key)) {
            biased += kKeyCompatBonus;
          }
        }
        emission[s] = biased * kEmissionScale;
      }

      // If chroma matches no chord meaningfully (e.g., pure unpitched noise), fall back to N.
      emission[kNoChordState] = (best_raw < 0.48) ? (0.58 * kEmissionScale) : (0.42 * kEmissionScale);
    }

    if (t == 0) {
      for (int s = 0; s < kTotalHmmStates; ++s) {
        dp[0][s] = emission[s];
        backptr[0][s] = -1;
      }
    } else {
      // Find global best previous state in O(S) to evaluate Viterbi transition in O(1) per state.
      int prev_best_state = 0;
      double prev_best_val = dp[t - 1][0];
      for (int ps = 1; ps < kTotalHmmStates; ++ps) {
        if (dp[t - 1][ps] > prev_best_val) {
          prev_best_val = dp[t - 1][ps];
          prev_best_state = ps;
        }
      }

      for (int s = 0; s < kTotalHmmStates; ++s) {
        const double stay_score = dp[t - 1][s];
        const double switch_score = prev_best_val - kSelfTransitionBonus;
        if (stay_score >= switch_score) {
          dp[t][s] = stay_score + emission[s];
          backptr[t][s] = s;
        } else {
          dp[t][s] = switch_score + emission[s];
          backptr[t][s] = prev_best_state;
        }
      }
    }
  }

  // Backtrack optimal chord state path.
  std::vector<int> path(T, kNoChordState);
  int final_state = 0;
  double final_score = dp[T - 1][0];
  for (int s = 1; s < kTotalHmmStates; ++s) {
    if (dp[T - 1][s] > final_score) {
      final_score = dp[T - 1][s];
      final_state = s;
    }
  }
  path[T - 1] = final_state;
  for (size_t t = T - 1; t > 0; --t) {
    path[t - 1] = backptr[t][path[t]];
  }

  // Group contiguous beat states into raw segments with normalized confidence.
  struct RawSegment {
    int state = kNoChordState;
    double start_sec = 0.0;
    double end_sec = 0.0;
    double confidence = 0.0;
  };
  std::vector<RawSegment> merged;
  size_t run_start = 0;
  while (run_start < T) {
    const int state = path[run_start];
    size_t run_end = run_start + 1;
    while (run_end < T && path[run_end] == state) {
      run_end++;
    }
    double conf_acc = 0.0;
    if (state == kNoChordState) {
      conf_acc = 1.0;
    } else {
      for (size_t i = run_start; i < run_end; ++i) {
        conf_acc += Clamp((raw_scores[i][state] - 0.35) / 0.60, 0.0, 1.0);
      }
      conf_acc /= static_cast<double>(run_end - run_start);
    }
    merged.push_back(RawSegment{
        state,
        beats[run_start].start_sec,
        beats[run_end - 1].end_sec,
        conf_acc,
    });
    run_start = run_end;
  }

  // Merge sub-600 ms segments cleanly into their stronger/longer neighbor to prevent jitter.
  auto collapse_identical = [&]() {
    if (merged.size() <= 1) return;
    std::vector<RawSegment> out;
    out.reserve(merged.size());
    for (const auto& seg : merged) {
      if (!out.empty() && out.back().state == seg.state) {
        const double d1 = out.back().end_sec - out.back().start_sec;
        const double d2 = seg.end_sec - seg.start_sec;
        out.back().confidence = (out.back().confidence * d1 + seg.confidence * d2) / std::max(1e-6, d1 + d2);
        out.back().end_sec = seg.end_sec;
      } else {
        out.push_back(seg);
      }
    }
    merged.swap(out);
  };

  while (merged.size() > 1) {
    collapse_identical();
    if (merged.size() <= 1) break;

    int shortest_idx = -1;
    double shortest_len = kMinSegmentSeconds;
    for (size_t i = 0; i < merged.size(); ++i) {
      const double len = merged[i].end_sec - merged[i].start_sec;
      if (len < shortest_len) {
        shortest_len = len;
        shortest_idx = static_cast<int>(i);
      }
    }
    if (shortest_idx < 0) break;

    const size_t idx = static_cast<size_t>(shortest_idx);
    bool absorb_left = false;
    if (idx == 0) {
      absorb_left = false;
    } else if (idx + 1 >= merged.size()) {
      absorb_left = true;
    } else {
      const auto& left = merged[idx - 1];
      const auto& right = merged[idx + 1];
      const double left_weight = (left.end_sec - left.start_sec) * (0.5 + left.confidence);
      const double right_weight = (right.end_sec - right.start_sec) * (0.5 + right.confidence);
      absorb_left = left_weight >= right_weight;
    }

    if (absorb_left) {
      merged[idx - 1].end_sec = merged[idx].end_sec;
    } else {
      merged[idx + 1].start_sec = merged[idx].start_sec;
    }
    merged.erase(merged.begin() + static_cast<ptrdiff_t>(idx));
  }
  collapse_identical();

  // If the entire track resolved purely to no-chord silence, return empty segments.
  bool any_pitched = false;
  for (const auto& seg : merged) {
    if (seg.state != kNoChordState) {
      any_pitched = true;
      break;
    }
  }
  if (!any_pitched) {
    result.bpm = 0.0;
    return result;
  }

  result.segments.reserve(merged.size());
  for (const auto& seg : merged) {
    if (seg.end_sec <= seg.start_sec) continue;
    ChordSegmentResult out;
    if (seg.state == kNoChordState) {
      out.root = -1;
      out.quality = 0;
    } else {
      out.root = seg.state / kNumChordQualities;
      out.quality = seg.state % kNumChordQualities;
    }
    out.start_sec = Clamp(seg.start_sec, 0.0, duration_sec);
    out.end_sec = Clamp(seg.end_sec, out.start_sec, duration_sec);
    out.confidence = Clamp(seg.confidence, 0.0, 1.0);
    if (out.end_sec > out.start_sec) {
      result.segments.push_back(out);
    }
  }

  return result;
}

}  // namespace bitchord::smart
