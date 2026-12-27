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
package com.music.bitchord.ui.screens.settings.sections

import android.media.AudioFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.music.bitchord.ui.components.IosSwitch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.NerdStats
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.CrossfadeCurve
import com.music.bitchord.data.settings.OutputPcmMode
import com.music.bitchord.data.sources.DeviceCodecs
import com.music.bitchord.playback.AudioOutputStatus
import com.music.bitchord.playback.smart.AutomixModelManager
import com.music.bitchord.ui.screens.*
import kotlin.math.roundToInt

/**
 * Audio quality, playback DSP, and output settings sub-page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioSection(
    signedIn: Boolean = false,
    onSources: () -> Unit,
    onEqualizer: () -> Unit,
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    initialSearchQuery: String = "",
    modifier: Modifier = Modifier,
) {
    val youtubePremiumAudio by AppSettings.youtubePremiumAudio.collectAsStateWithLifecycle()
    val wifiQuality by AppSettings.audioQualityWifi.collectAsStateWithLifecycle()
    val cellularQuality by AppSettings.audioQualityCellular.collectAsStateWithLifecycle()
    val metered by AppSettings.meteredConnection.collectAsStateWithLifecycle()
    val crossfade by AppSettings.crossfadeSeconds.collectAsStateWithLifecycle()
    val crossfadeCurve by AppSettings.crossfadeCurve.collectAsStateWithLifecycle()
    val smartFade by AppSettings.smartFadeEnabled.collectAsStateWithLifecycle()
    val automixModelState by AutomixModelManager.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { AutomixModelManager.refreshState(context) }
    val automixPerformance by AppSettings.automixPerformanceMode.collectAsStateWithLifecycle()
    val skipSilence by AppSettings.skipSilence.collectAsStateWithLifecycle()
    val smoothPause by AppSettings.smoothPause.collectAsStateWithLifecycle()
    val dolbyAtmos by AppSettings.dolbyAtmos.collectAsStateWithLifecycle()
    val dolbyAtmosSupported = DeviceCodecs.playsDolbyAtmos
    val spatialAudio by AppSettings.spatialAudio.collectAsStateWithLifecycle()
    val outputPcmMode by AppSettings.outputPcmMode.collectAsStateWithLifecycle()
    val preferUsbDac by AppSettings.preferUsbDac.collectAsStateWithLifecycle()
    val loudnessNormalization by AppSettings.loudnessNormalization.collectAsStateWithLifecycle()
    val loudnessOffOnSpeaker by AppSettings.loudnessOffOnSpeaker.collectAsStateWithLifecycle()
    val extraLowVolume by AppSettings.extraLowVolume.collectAsStateWithLifecycle()
    val preferMusicOnly by AppSettings.preferMusicOnly.collectAsStateWithLifecycle()
    val betterYtAlgo by AppSettings.betterYtAlgoEnabled.collectAsStateWithLifecycle()
    val outputStatus by AudioOutputStatus.current.collectAsStateWithLifecycle()
    val playingFormat by NerdStats.current.collectAsStateWithLifecycle()
    val playingDolbyAtmos = playingFormat?.isDolbyAtmos == true

    var pickingQuality by remember { mutableStateOf<QualityTarget?>(null) }
    var pickingAutomixPerformance by remember { mutableStateOf(false) }
    var searchQuery by remember(initialSearchQuery) { mutableStateOf(initialSearchQuery) }

    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(contentPadding),
    ) {
        SettingsSubPageHeader(
            title = stringResource(R.string.audio_quality),
            onBack = onBack,
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            scrollState = scrollState,
        )

        val showSources = matchesSearch(
            searchQuery,
            stringResource(R.string.source),
            stringResource(R.string.sources_subtitle),
            "source", "where audio comes from", "youtube", "jiosaavn", "local", "webdav", "smb",
        )
        val showDirectSource = matchesSearch(
            searchQuery,
            stringResource(R.string.direct_source_stream),
            stringResource(R.string.direct_source_stream_subtitle),
            "direct", "source", "stream", "addon", "prefetch", "read-ahead", "lossless",
        )
        val showWifi = matchesSearch(
            searchQuery,
            stringResource(R.string.on_wifi),
            stringResource(R.string.wifi),
            "wi-fi", "wifi", "quality", "streaming", "lossless", "high", "medium", "low",
        )
        val showCellular = matchesSearch(
            searchQuery,
            stringResource(R.string.on_mobile_data),
            stringResource(R.string.mobile_data),
            "cellular", "mobile data", "data", "quality", "streaming", "lossless", "high", "medium", "low",
        )
        val showPremiumAudio = signedIn && matchesSearch(
            searchQuery,
            stringResource(R.string.youtube_premium_audio),
            stringResource(R.string.youtube_premium_audio_subtitle),
            "premium", "opus", "256", "774", "youtube", "quality", "streaming",
        )
        val showDolby = matchesSearch(
            searchQuery,
            stringResource(R.string.dolby_atmos),
            stringResource(R.string.dolby_atmos_subtitle),
            "surround", "atmos", "spatial", "immersive",
        )
        val showPreferMusicOnly = matchesSearch(
            searchQuery,
            stringResource(R.string.prefer_music_only),
            stringResource(R.string.prefer_music_only_subtitle),
            "video", "music video", "catalogue",
        )
        val showBetterYtAlgo = matchesSearch(
            searchQuery,
            stringResource(R.string.better_yt_algo),
            stringResource(R.string.better_yt_algo_subtitle),
            "algorithm", "youtube", "ytm", "up next", "radio", "autoplay", "home",
        )
        val showHideAiMusic = matchesSearch(
            searchQuery,
            stringResource(R.string.hide_ai_music),
            stringResource(R.string.hide_ai_music_subtitle),
            "ai", "ai music", "artificial", "slop", "filter",
        )
        val showCrossfade = matchesSearch(
            searchQuery,
            stringResource(R.string.crossfade),
            stringResource(R.string.crossfade_subtitle),
            "fade", "transition", "overlap", "curve", "smooth", "subtle", "hold", "gentle", "ease",
        )
        val showAutomix = matchesSearch(
            searchQuery,
            stringResource(R.string.automix),
            stringResource(R.string.automix_enabled_subtitle),
            stringResource(R.string.automix_disabled_subtitle),
            "smart fade", "automix", "seamless",
        )
        val showAutomixPerf = matchesSearch(
            searchQuery,
            stringResource(R.string.automix_performance),
            stringResource(R.string.automix_performance_subtitle),
            automixPerformance.localizedLabel(),
            "automix performance", "mode", "efficient", "balanced",
        )
        val showSkipSilence = matchesSearch(
            searchQuery,
            stringResource(R.string.skip_silence),
            stringResource(R.string.skip_silence_subtitle),
            "silence", "gapless", "skip",
        )
        val showSmoothPause = matchesSearch(
            searchQuery,
            stringResource(R.string.smooth_pause),
            stringResource(R.string.smooth_pause_subtitle),
            "smooth pause", "smooth play", "pause", "play", "fade", "soft", "resume",
        )
        val showSpatialAudio = matchesSearch(
            searchQuery,
            stringResource(R.string.spatial_audio),
            stringResource(R.string.spatial_audio_subtitle),
            "spatial", "surround", "3d",
        )
        val showEqualizer = matchesSearch(
            searchQuery,
            stringResource(R.string.equalizer),
            stringResource(R.string.equalizer_subtitle),
            "eq", "bass", "treble", "sound", "system equalizer",
        )
        val showOutputPrecision = matchesSearch(
            searchQuery,
            stringResource(R.string.output_precision),
            stringResource(R.string.prefer_usb_dac),
            "output", "precision", "usb", "dac", "bit perfect", "pcm", "float",
        )
        val showLoudness = matchesSearch(
            searchQuery,
            stringResource(R.string.loudness_normalization),
            stringResource(R.string.loudness_normalization_subtitle),
            "loudness", "normalization", "volume",
        )
        val showExtraLowVolume = matchesSearch(
            searchQuery,
            stringResource(R.string.extra_low_volume),
            stringResource(R.string.extra_low_volume_subtitle),
            "extra low volume", "low volume", "more low", "85%", "-16.5", "quiet", "trim", "volume",
        )

        val anyAudioMatch = showSources || showDirectSource || showWifi || showCellular || showPremiumAudio || showDolby ||
            showPreferMusicOnly || showBetterYtAlgo || showHideAiMusic || showCrossfade || showAutomix || showAutomixPerf ||
            showSkipSilence || showSmoothPause || showSpatialAudio || showEqualizer ||
            showOutputPrecision || showLoudness || showExtraLowVolume

        if (searchQuery.isNotBlank() && !anyAudioMatch) {
            SettingsSearchEmpty(query = searchQuery)
        } else {
            // Single Unified Audio Settings Block (duplicate small header removed)
            SettingsGroup(header = null, topSpacing = 14.dp) {
                if (showSources) {
                    val sourceTitle = stringResource(R.string.source)
                    SettingsRow(
                        icon = Icons.Rounded.Extension,
                        title = sourceTitle,
                        subtitle = stringResource(R.string.sources_subtitle),
                        onClick = onSources,
                    )
                }

                if (showDirectSource) {
                    if (showSources) RowDivider()
                    val directSourceStream by AppSettings.directSourceStream.collectAsStateWithLifecycle()
                    val party by com.music.bitchord.data.listentogether.ListenTogether.state.collectAsStateWithLifecycle()
                    SettingsRow(
                        icon = Icons.Rounded.Bolt,
                        title = stringResource(R.string.direct_source_stream),
                        subtitle = stringResource(
                            if (party.inParty) R.string.direct_source_stream_in_party else R.string.direct_source_stream_subtitle,
                        ),
                        trailing = {
                            IosSwitch(
                                checked = directSourceStream && !party.inParty,
                                onCheckedChange = AppSettings::setDirectSourceStream,
                                enabled = !party.inParty,
                            )
                        },
                        onClick = if (party.inParty) null else ({ AppSettings.setDirectSourceStream(!directSourceStream) }),
                    )
                }

                if (showWifi) {
                    if (showSources || showDirectSource) RowDivider()

                    val onWifiTitle = stringResource(R.string.on_wifi)
                    SettingsRow(
                        icon = Icons.Rounded.Wifi,
                        title = onWifiTitle,
                        badge = stringResource(R.string.in_use).takeIf { metered == false },
                        value = wifiQuality.localizedQualityLabel(),
                        onClick = { pickingQuality = QualityTarget.WIFI },
                    )
                }

                if (showCellular) {
                    if (showSources || showWifi) RowDivider()

                    val onMobileDataTitle = stringResource(R.string.on_mobile_data)
                    SettingsRow(
                        icon = Icons.Rounded.SignalCellularAlt,
                        title = onMobileDataTitle,
                        badge = stringResource(R.string.in_use).takeIf { metered == true },
                        value = cellularQuality.localizedQualityLabel(),
                        onClick = { pickingQuality = QualityTarget.CELLULAR },
                    )
                }

                if (showPremiumAudio) {
                    if (showSources || showWifi || showCellular) RowDivider()

                    SettingsRow(
                        icon = Icons.Rounded.AutoAwesome,
                        title = stringResource(R.string.youtube_premium_audio),
                        subtitle = stringResource(R.string.youtube_premium_audio_subtitle),
                        trailing = {
                            IosSwitch(
                                checked = youtubePremiumAudio,
                                onCheckedChange = AppSettings::setYoutubePremiumAudio,
                            )
                        },
                        onClick = { AppSettings.setYoutubePremiumAudio(!youtubePremiumAudio) },
                    )
                }

                if (showDolby) {
                    if (showSources || showWifi || showCellular || showPremiumAudio) RowDivider()

                    val dolbyAtmosTitle = stringResource(R.string.dolby_atmos)
                    SettingsRow(
                        iconPainter = painterResource(R.drawable.ic_dolby_atmos),
                        title = dolbyAtmosTitle,
                        subtitle = stringResource(
                            if (dolbyAtmosSupported) R.string.dolby_atmos_subtitle
                            else R.string.dolby_atmos_unavailable,
                        ),
                        enabled = dolbyAtmosSupported,
                        trailing = {
                            IosSwitch(
                                checked = dolbyAtmos && dolbyAtmosSupported,
                                onCheckedChange = AppSettings::setDolbyAtmos,
                                enabled = dolbyAtmosSupported,
                            )
                        },
                        onClick = { AppSettings.setDolbyAtmos(!dolbyAtmos) },
                    )
                }

                // Playback Processing & Blending (Seamlessly integrated in the same block)
                if (showPreferMusicOnly || showBetterYtAlgo || showHideAiMusic || showCrossfade || showAutomix || showAutomixPerf || showSkipSilence || showSmoothPause || showSpatialAudio || showEqualizer) {
                    if (showSources || showWifi || showCellular || showPremiumAudio || showDolby) {
                        SettingsSectionDivider(title = stringResource(R.string.playback))
                    }

                    if (showPreferMusicOnly) {
                        val preferMusicOnlyTitle = stringResource(R.string.prefer_music_only)
                        SettingsRow(
                            icon = Icons.Rounded.SmartDisplay,
                            title = preferMusicOnlyTitle,
                            subtitle = stringResource(R.string.prefer_music_only_subtitle),
                            trailing = {
                                IosSwitch(
                                    checked = preferMusicOnly,
                                    onCheckedChange = AppSettings::setPreferMusicOnly,
                                )
                            },
                            onClick = { AppSettings.setPreferMusicOnly(!preferMusicOnly) },
                        )
                    }

                    if (showBetterYtAlgo) {
                        if (showPreferMusicOnly) RowDivider()
                        SettingsRow(
                            icon = Icons.Rounded.AutoAwesome,
                            title = stringResource(R.string.better_yt_algo),
                            subtitle = stringResource(R.string.better_yt_algo_subtitle),
                            trailing = {
                                IosSwitch(
                                    checked = betterYtAlgo,
                                    onCheckedChange = AppSettings::setBetterYtAlgoEnabled,
                                )
                            },
                            onClick = { AppSettings.setBetterYtAlgoEnabled(!betterYtAlgo) },
                        )
                    }

                    if (showHideAiMusic) {
                        if (showPreferMusicOnly || showBetterYtAlgo) RowDivider()
                        HideAiMusicRow(title = stringResource(R.string.hide_ai_music))
                    }

                    if (showCrossfade) {
                        if (showPreferMusicOnly || showBetterYtAlgo || showHideAiMusic) RowDivider()

                        val crossfadeTitle = stringResource(R.string.crossfade)
                        SliderRow(
                            icon = Icons.Rounded.Waves,
                            title = crossfadeTitle,
                            subtitle = stringResource(R.string.crossfade_subtitle),
                            value = if (crossfade == 0) stringResource(R.string.off) else "${crossfade}s",
                            sliderValue = crossfade.toFloat(),
                            onSliderValue = { AppSettings.setCrossfadeSeconds(it.roundToInt()) },
                            valueRange = 0f..12f,
                            steps = 11,
                        )
                        AnimatedVisibility(visible = crossfade > 0) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = ROW_INSET, end = 16.dp, bottom = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CrossfadeCurve.entries.forEach { curve ->
                                    CrossfadeCurveCard(
                                        curve = curve,
                                        selected = curve == crossfadeCurve,
                                        onClick = { AppSettings.setCrossfadeCurve(curve) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }

                    if (showAutomix) {
                        if (showPreferMusicOnly || showHideAiMusic || showCrossfade) RowDivider()

                        val automixTitle = stringResource(R.string.automix)
                        val automixSubtitle = when {
                            smartFade && automixModelState is AutomixModelManager.ModelState.Downloading -> {
                                val pct = ((automixModelState as AutomixModelManager.ModelState.Downloading).progress * 100).toInt()
                                "Downloading Automix models ($pct%)…"
                            }
                            smartFade && automixModelState is AutomixModelManager.ModelState.Error -> {
                                "Automix enabled (tap to retry model download)"
                            }
                            smartFade -> stringResource(R.string.automix_enabled_subtitle)
                            else -> stringResource(R.string.automix_disabled_subtitle)
                        }
                        val toggleAutomix: (Boolean) -> Unit = { enabled ->
                            AppSettings.setSmartFadeEnabled(enabled)
                            if (enabled) {
                                AutomixModelManager.ensureModelsDownloaded(context)
                            }
                        }
                        SettingsRow(
                            icon = Icons.Rounded.AutoAwesome,
                            title = automixTitle,
                            subtitle = automixSubtitle,
                            trailing = {
                                IosSwitch(
                                    checked = smartFade,
                                    onCheckedChange = toggleAutomix,
                                )
                            },
                            onClick = {
                                if (smartFade && automixModelState is AutomixModelManager.ModelState.Error) {
                                    AutomixModelManager.ensureModelsDownloaded(context)
                                } else {
                                    toggleAutomix(!smartFade)
                                }
                            },
                        )
                    }

                    if (showAutomixPerf) {
                        if (showPreferMusicOnly || showHideAiMusic || showCrossfade || showAutomix) RowDivider()

                        val automixPerformanceTitle = stringResource(R.string.automix_performance)
                        SettingsRow(
                            icon = Icons.Rounded.Tune,
                            title = automixPerformanceTitle,
                            subtitle = stringResource(R.string.automix_performance_subtitle),
                            value = automixPerformance.localizedLabel(),
                            onClick = { pickingAutomixPerformance = true },
                        )
                    }

                    if (showSkipSilence) {
                        if (showPreferMusicOnly || showHideAiMusic || showCrossfade || showAutomix || showAutomixPerf) RowDivider()

                        val skipSilenceTitle = stringResource(R.string.skip_silence)
                        SettingsRow(
                            icon = Icons.AutoMirrored.Rounded.VolumeOff,
                            title = skipSilenceTitle,
                            subtitle = if (outputStatus.actualEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                stringResource(R.string.skip_silence_float_subtitle)
                            } else {
                                stringResource(R.string.skip_silence_subtitle)
                            },
                            trailing = {
                                IosSwitch(
                                    checked = skipSilence,
                                    onCheckedChange = AppSettings::setSkipSilence,
                                )
                            },
                            onClick = { AppSettings.setSkipSilence(!skipSilence) },
                        )
                    }

                    if (showSmoothPause) {
                        if (showPreferMusicOnly || showHideAiMusic || showCrossfade || showAutomix || showAutomixPerf || showSkipSilence) RowDivider()

                        SettingsRow(
                            icon = Icons.Rounded.Pause,
                            title = stringResource(R.string.smooth_pause),
                            subtitle = stringResource(R.string.smooth_pause_subtitle),
                            trailing = {
                                IosSwitch(
                                    checked = smoothPause,
                                    onCheckedChange = AppSettings::setSmoothPause,
                                )
                            },
                            onClick = { AppSettings.setSmoothPause(!smoothPause) },
                        )
                    }

                    if (showSpatialAudio) {
                        if (showPreferMusicOnly || showHideAiMusic || showCrossfade || showAutomix || showAutomixPerf || showSkipSilence || showSmoothPause) RowDivider()

                        val spatialAudioTitle = stringResource(R.string.spatial_audio)
                        SettingsRow(
                            icon = Icons.Rounded.SurroundSound,
                            title = spatialAudioTitle,
                            subtitle = if (playingDolbyAtmos) {
                                stringResource(R.string.spatial_audio_atmos_subtitle)
                            } else {
                                stringResource(R.string.spatial_audio_subtitle)
                            },
                            trailing = {
                                IosSwitch(
                                    checked = spatialAudio,
                                    onCheckedChange = AppSettings::setSpatialAudio,
                                )
                            },
                            onClick = { AppSettings.setSpatialAudio(!spatialAudio) },
                        )
                    }

                    if (showEqualizer) {
                        if (showPreferMusicOnly || showHideAiMusic || showCrossfade || showAutomix || showAutomixPerf || showSkipSilence || showSmoothPause || showSpatialAudio) RowDivider()

                        val equalizerTitle = stringResource(R.string.equalizer)
                        SettingsRow(
                            icon = Icons.Rounded.Tune,
                            title = equalizerTitle,
                            subtitle = stringResource(R.string.equalizer_subtitle),
                            onClick = onEqualizer,
                        )
                    }
                }

                // Hardware Output & Normalization (Seamlessly integrated in the same block)
                if (showOutputPrecision || showLoudness || showExtraLowVolume) {
                    if (showSources || showWifi || showCellular || showDolby || showPreferMusicOnly || showHideAiMusic || showCrossfade || showAutomix || showAutomixPerf || showSkipSilence || showSmoothPause || showSpatialAudio || showEqualizer) {
                        SettingsSectionDivider(title = stringResource(R.string.output_precision))
                    }

                    if (showOutputPrecision) {
                        val outputPrecisionTitle = stringResource(R.string.output_precision)
                        SettingsRow(
                            icon = Icons.Rounded.GraphicEq,
                            title = outputPrecisionTitle,
                            subtitle = buildString {
                                append(outputStatus.sink)
                                append(" · ")
                                append(outputStatus.deviceName)
                                (outputStatus.actualSampleRateHz ?: outputStatus.sampleRatesHz.firstOrNull())
                                    ?.let { append(" · ${it / 1000.0} kHz") }
                                append(" · ")
                                append(AudioOutputStatus.encodingLabel(outputStatus))
                            },
                        )
                        SegmentedControl(
                            options = OutputPcmMode.entries.map(OutputPcmMode::label),
                            selectedIndex = OutputPcmMode.entries.indexOf(outputPcmMode),
                            onSelect = { AppSettings.setOutputPcmMode(OutputPcmMode.entries[it]) },
                            modifier = Modifier.padding(start = TEXT_INSET, end = ROW_INSET, bottom = 14.dp),
                        )

                        val preferUsbDacTitle = stringResource(R.string.prefer_usb_dac)
                        SettingsSubRow(
                            title = preferUsbDacTitle,
                            checked = preferUsbDac,
                            onCheckedChange = AppSettings::setPreferUsbDac,
                            badge = stringResource(R.string.connected).takeIf { outputStatus.isUsb },
                        )
                    }

                    if (showLoudness) {
                        if (showOutputPrecision) RowDivider()

                        val loudnessTitle = stringResource(R.string.loudness_normalization)
                        SettingsRow(
                            icon = Icons.Rounded.VolumeUp,
                            title = loudnessTitle,
                            subtitle = stringResource(R.string.loudness_normalization_subtitle),
                            trailing = {
                                IosSwitch(
                                    checked = loudnessNormalization,
                                    onCheckedChange = AppSettings::setLoudnessNormalization,
                                )
                            },
                            onClick = { AppSettings.setLoudnessNormalization(!loudnessNormalization) },
                        )

                        val loudnessSpeakerTitle = stringResource(R.string.loudness_off_on_speaker)
                        SettingsSubRow(
                            title = loudnessSpeakerTitle,
                            checked = loudnessOffOnSpeaker,
                            onCheckedChange = AppSettings::setLoudnessOffOnSpeaker,
                        )
                    }

                    if (showExtraLowVolume) {
                        if (showOutputPrecision || showLoudness) RowDivider()

                        SettingsRow(
                            icon = Icons.AutoMirrored.Rounded.VolumeDown,
                            title = stringResource(R.string.extra_low_volume),
                            subtitle = stringResource(R.string.extra_low_volume_subtitle),
                            trailing = {
                                IosSwitch(
                                    checked = extraLowVolume,
                                    onCheckedChange = AppSettings::setExtraLowVolume,
                                )
                            },
                            onClick = { AppSettings.setExtraLowVolume(!extraLowVolume) },
                        )
                    }
                }
            }
        }
    }

    pickingQuality?.let { target ->
        ModalBottomSheet(
            onDismissRequest = { pickingQuality = null },
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            QualitySheet(
                target = target,
                selected = when (target) {
                    QualityTarget.WIFI -> wifiQuality
                    QualityTarget.CELLULAR -> cellularQuality
                },
                onSelect = { quality ->
                    when (target) {
                        QualityTarget.WIFI -> AppSettings.setAudioQualityWifi(quality)
                        QualityTarget.CELLULAR -> AppSettings.setAudioQualityCellular(quality)
                    }
                    pickingQuality = null
                },
            )
        }
    }

    if (pickingAutomixPerformance) {
        ModalBottomSheet(
            onDismissRequest = { pickingAutomixPerformance = false },
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            AutomixPerformanceSheet(
                selected = automixPerformance,
                onSelect = { mode ->
                    AppSettings.setAutomixPerformanceMode(mode)
                    pickingAutomixPerformance = false
                },
            )
        }
    }
}

@Composable
private fun CrossfadeCurveCard(
    curve: CrossfadeCurve,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    val primary = MaterialTheme.colorScheme.primary
    val outgoingColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val bgColor = if (selected) {
        primary.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
    }
    val borderColor = if (selected) {
        primary.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)
    }

    Column(
        modifier = modifier
            .clip(shape)
            .background(bgColor)
            .border(width = if (selected) 1.25.dp else 0.75.dp, color = borderColor, shape = shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val outPath = remember { Path() }
        val inPath = remember { Path() }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .padding(horizontal = 4.dp),
        ) {
            val w = size.width
            val h = size.height
            val padY = 4.dp.toPx()
            val usableH = (h - padY * 2f).coerceAtLeast(1f)
            val steps = 24
            outPath.reset()
            inPath.reset()
            for (i in 0..steps) {
                val p = i / steps.toFloat()
                val x = w * p
                val yOut = padY + (1f - curve.outgoingGain(p).coerceIn(0f, 1f)) * usableH
                val yIn = padY + (1f - curve.incomingGain(p).coerceIn(0f, 1f)) * usableH
                if (i == 0) {
                    outPath.moveTo(x, yOut)
                    inPath.moveTo(x, yIn)
                } else {
                    outPath.lineTo(x, yOut)
                    inPath.lineTo(x, yIn)
                }
            }
            drawPath(
                path = outPath,
                color = outgoingColor,
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawPath(
                path = inPath,
                color = if (selected) primary else primary.copy(alpha = 0.78f),
                style = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        Text(
            text = curve.title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
