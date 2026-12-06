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

#include <jni.h>

#include <algorithm>
#include <cmath>
#include <cstdio>
#include <cstdint>
#include <string>
#include <vector>

#include "analyzer/chord_analysis.h"

namespace {

void AppendAsciiString(std::string& out, const std::string& value) {
  out += '"';
  for (const char ch : value) {
    if (ch >= 32 && ch < 127 && ch != '"' && ch != '\\') {
      out += ch;
    }
  }
  out += '"';
}

void AppendFiniteDouble(std::string& out, double value) {
  if (!std::isfinite(value)) {
    out += '0';
    return;
  }
  char buf[48];
  std::snprintf(buf, sizeof(buf), "%.4f", value);
  out += buf;
}

}  // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_music_bitchord_data_playalong_NativeChordAnalyzer_nativeCreate(
    JNIEnv* /* env */,
    jclass /* clazz */,
    jdouble sample_rate) {
  auto* analyzer = new bitchord::smart::StreamingChordAnalyzer(sample_rate);
  return static_cast<jlong>(reinterpret_cast<intptr_t>(analyzer));
}

JNIEXPORT void JNICALL
Java_com_music_bitchord_data_playalong_NativeChordAnalyzer_nativeFeedChunk(
    JNIEnv* env,
    jclass /* clazz */,
    jlong handle,
    jfloatArray samples,
    jint count) {
  if (handle == 0 || samples == nullptr || count <= 0) return;
  const jsize array_len = env->GetArrayLength(samples);
  const jsize safe_count = std::min(array_len, count);
  if (safe_count <= 0) return;

  std::vector<float> buf(static_cast<size_t>(safe_count));
  env->GetFloatArrayRegion(samples, 0, safe_count, buf.data());
  if (env->ExceptionCheck()) return;

  auto* analyzer = reinterpret_cast<bitchord::smart::StreamingChordAnalyzer*>(
      static_cast<intptr_t>(handle));
  analyzer->FeedChunk(buf.data(), buf.size());
}

JNIEXPORT jstring JNICALL
Java_com_music_bitchord_data_playalong_NativeChordAnalyzer_nativeFinalize(
    JNIEnv* env,
    jclass /* clazz */,
    jlong handle,
    jdoubleArray supplied_beats) {
  if (handle == 0) return nullptr;
  auto* analyzer = reinterpret_cast<bitchord::smart::StreamingChordAnalyzer*>(
      static_cast<intptr_t>(handle));

  std::vector<double> beats;
  if (supplied_beats != nullptr) {
    const jsize beat_count = env->GetArrayLength(supplied_beats);
    if (beat_count > 0) {
      beats.resize(static_cast<size_t>(beat_count));
      env->GetDoubleArrayRegion(supplied_beats, 0, beat_count, beats.data());
      if (env->ExceptionCheck()) return nullptr;
    }
  }

  const bitchord::smart::ChordAnalysisResult result = analyzer->Finalize(beats);

  std::string json;
  json.reserve(256 + result.segments.size() * 56);
  json += "{\"duration\":";
  AppendFiniteDouble(json, result.duration);
  json += ",\"bpm\":";
  AppendFiniteDouble(json, result.bpm);
  json += ",\"key\":";
  AppendAsciiString(json, result.key_label);
  json += ",\"tuningCents\":";
  AppendFiniteDouble(json, result.tuning_cents);
  json += ",\"segments\":[";
  for (size_t i = 0; i < result.segments.size(); ++i) {
    if (i > 0) json += ',';
    const auto& seg = result.segments[i];
    json += "{\"r\":";
    json += std::to_string(seg.root);
    json += ",\"q\":";
    json += std::to_string(seg.quality);
    json += ",\"s\":";
    AppendFiniteDouble(json, seg.start_sec);
    json += ",\"e\":";
    AppendFiniteDouble(json, seg.end_sec);
    json += ",\"c\":";
    AppendFiniteDouble(json, seg.confidence);
    json += '}';
  }
  json += "]}";

  return env->NewStringUTF(json.c_str());
}

JNIEXPORT void JNICALL
Java_com_music_bitchord_data_playalong_NativeChordAnalyzer_nativeDestroy(
    JNIEnv* /* env */,
    jclass /* clazz */,
    jlong handle) {
  if (handle == 0) return;
  auto* analyzer = reinterpret_cast<bitchord::smart::StreamingChordAnalyzer*>(
      static_cast<intptr_t>(handle));
  delete analyzer;
}

}  // extern "C"
