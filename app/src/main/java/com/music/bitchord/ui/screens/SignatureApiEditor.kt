/*
 * Copyright (C) 2024-2026 Kushagra Singh and BitChord contributors <https://github.com/kushagrasinghx/BitChord>
 * Copyright (C) 2026 Shivanshu (code4nigel) <https://github.com/code4nigel/ChordPlay>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.canvas.ArtistSignatureRepository
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.AddonEditorAlert
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

/**
 * The artist-signature API's address editor, mounted at the root overlay host so haze blurs cleanly.
 *
 * Saves only once `GET /v1/health` answers 2xx; removing forgets the stored provider URL.
 */
@Composable
fun SignatureApiEditor(hazeState: HazeState, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val stored by AppSettings.signatureApiUrl.collectAsStateWithLifecycle()

    var input by remember { mutableStateOf(stored) }
    var status by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var busy by remember { mutableStateOf(false) }

    val connected = stringResource(R.string.connected)
    val failed = stringResource(R.string.artist_signatures_test_failed)

    val test: (onGood: () -> Unit) -> Unit = { onGood ->
        val normalized = AppSettings.normalizeSignatureApiUrl(input)
        if (!ArtistSignatureRepository.isValidBaseUrl(normalized)) {
            status = failed to false
        } else {
            busy = true
            status = null
            scope.launch {
                val ok = ArtistSignatureRepository.checkHealth(normalized)
                busy = false
                status = (if (ok) connected else failed) to ok
                if (ok) onGood()
            }
        }
    }

    val remove: () -> Unit = {
        AppSettings.setSignatureApiUrl("")
        ArtistSignatureRepository.clear()
        onDismiss()
    }

    AddonEditorAlert(
        hazeState = hazeState,
        title = stringResource(R.string.artist_signatures_url),
        description = stringResource(R.string.artist_signatures_subtitle),
        urlValue = input,
        onUrlChange = {
            input = it
            status = null
        },
        urlPlaceholder = stringResource(R.string.artist_signatures_url_hint),
        status = status?.first,
        statusIsGood = status?.second == true,
        testing = busy,
        canSubmit = input.isNotBlank(),
        onTest = { test {} },
        onSave = {
            test {
                AppSettings.setSignatureApiUrl(AppSettings.normalizeSignatureApiUrl(input))
                ArtistSignatureRepository.clear()
                onDismiss()
            }
        },
        onRemove = remove.takeIf { stored.isNotBlank() },
        removeLabel = stringResource(R.string.remove),
        onDismiss = onDismiss,
    )
}
