// SPDX-License-Identifier: LGPL-2.1-or-later
#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <cstdarg>
#include <cstdint>
#include <vector>

#include "lame.h"

namespace {

constexpr const char* kTag = "bitchord_mp3";

void lameNoopReport(const char*, va_list) {}

void lameErrorReport(const char* format, va_list ap) {
    __android_log_vprint(ANDROID_LOG_WARN, kTag, format, ap);
}

int clampBitrate(int kbps) {
    if (kbps <= 0) return 192;
    return std::clamp(kbps, 32, 320);
}

int clampQuality(int quality) {
    return std::clamp(quality, 0, 9);
}

}  // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_music_bitchord_download_Mp3Encoder_nativeCreate(
    JNIEnv*,
    jobject,
    jint sampleRate,
    jint channels,
    jint bitrateKbps,
    jint quality
) {
    if (sampleRate <= 0 || (channels != 1 && channels != 2)) {
        return 0;
    }

    lame_global_flags* gfp = lame_init();
    if (!gfp) {
        return 0;
    }

    lame_set_errorf(gfp, lameErrorReport);
    lame_set_debugf(gfp, lameNoopReport);
    lame_set_msgf(gfp, lameNoopReport);

    lame_set_num_channels(gfp, channels);
    lame_set_mode(gfp, channels == 1 ? MONO : JOINT_STEREO);
    lame_set_in_samplerate(gfp, sampleRate);
    lame_set_out_samplerate(gfp, 0);
    lame_set_VBR(gfp, vbr_off);
    lame_set_brate(gfp, clampBitrate(bitrateKbps));
    lame_set_quality(gfp, clampQuality(quality));
    lame_set_bWriteVbrTag(gfp, 1);
    lame_set_write_id3tag_automatic(gfp, 0);

    if (lame_init_params(gfp) < 0) {
        lame_close(gfp);
        return 0;
    }

    return reinterpret_cast<jlong>(gfp);
}

JNIEXPORT jint JNICALL
Java_com_music_bitchord_download_Mp3Encoder_nativeEncodeShort(
    JNIEnv* env,
    jobject,
    jlong handle,
    jshortArray pcm,
    jint samplesPerChannel,
    jbyteArray outMp3
) {
    if (!handle || !pcm || !outMp3 || samplesPerChannel < 0) {
        return -1;
    }
    if (samplesPerChannel == 0) {
        return 0;
    }

    auto* gfp = reinterpret_cast<lame_global_flags*>(handle);
    const int channels = lame_get_num_channels(gfp);
    if (channels != 1 && channels != 2) {
        return -1;
    }

    const jsize pcmLength = env->GetArrayLength(pcm);
    const int requiredShorts = samplesPerChannel * channels;
    if (pcmLength < requiredShorts) {
        return -1;
    }

    const int outCapacity = env->GetArrayLength(outMp3);
    if (outCapacity <= 0) {
        return -1;
    }

    std::vector<jshort> pcmBuf(static_cast<size_t>(requiredShorts));
    env->GetShortArrayRegion(pcm, 0, requiredShorts, pcmBuf.data());
    if (env->ExceptionCheck()) {
        return -1;
    }

    std::vector<unsigned char> mp3Buf(static_cast<size_t>(outCapacity));
    const int encoded = channels == 1
        ? lame_encode_buffer(
            gfp,
            pcmBuf.data(),
            nullptr,
            samplesPerChannel,
            mp3Buf.data(),
            outCapacity
        )
        : lame_encode_buffer_interleaved(
            gfp,
            pcmBuf.data(),
            samplesPerChannel,
            mp3Buf.data(),
            outCapacity
        );

    if (encoded < 0 || encoded > outCapacity) {
        return encoded < 0 ? encoded : -1;
    }
    if (encoded > 0) {
        env->SetByteArrayRegion(
            outMp3,
            0,
            encoded,
            reinterpret_cast<const jbyte*>(mp3Buf.data())
        );
    }
    return encoded;
}

JNIEXPORT jint JNICALL
Java_com_music_bitchord_download_Mp3Encoder_nativeFlush(
    JNIEnv* env,
    jobject,
    jlong handle,
    jbyteArray outMp3
) {
    if (!handle || !outMp3) {
        return -1;
    }
    auto* gfp = reinterpret_cast<lame_global_flags*>(handle);
    const int outCapacity = env->GetArrayLength(outMp3);
    if (outCapacity < 7200) {
        return -1;
    }

    std::vector<unsigned char> mp3Buf(static_cast<size_t>(outCapacity));
    const int flushed = lame_encode_flush(gfp, mp3Buf.data(), outCapacity);
    if (flushed < 0 || flushed > outCapacity) {
        return flushed < 0 ? flushed : -1;
    }
    if (flushed > 0) {
        env->SetByteArrayRegion(
            outMp3,
            0,
            flushed,
            reinterpret_cast<const jbyte*>(mp3Buf.data())
        );
    }
    return flushed;
}

JNIEXPORT jbyteArray JNICALL
Java_com_music_bitchord_download_Mp3Encoder_nativeGetLameTagFrame(
    JNIEnv* env,
    jobject,
    jlong handle
) {
    if (!handle) {
        return nullptr;
    }
    auto* gfp = reinterpret_cast<lame_global_flags*>(handle);
    std::vector<unsigned char> frameBuf(2880);
    size_t size = lame_get_lametag_frame(gfp, frameBuf.data(), frameBuf.size());
    if (size == 0) {
        return env->NewByteArray(0);
    }
    if (size > frameBuf.size()) {
        frameBuf.resize(size);
        size = lame_get_lametag_frame(gfp, frameBuf.data(), frameBuf.size());
        if (size == 0 || size > frameBuf.size()) {
            return nullptr;
        }
    }
    jbyteArray result = env->NewByteArray(static_cast<jsize>(size));
    if (!result) {
        return nullptr;
    }
    env->SetByteArrayRegion(
        result,
        0,
        static_cast<jsize>(size),
        reinterpret_cast<const jbyte*>(frameBuf.data())
    );
    return result;
}

JNIEXPORT void JNICALL
Java_com_music_bitchord_download_Mp3Encoder_nativeDestroy(
    JNIEnv*,
    jobject,
    jlong handle
) {
    if (!handle) {
        return;
    }
    lame_close(reinterpret_cast<lame_global_flags*>(handle));
}

}  // extern "C"
