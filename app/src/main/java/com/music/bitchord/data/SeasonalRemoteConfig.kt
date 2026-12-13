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
package com.music.bitchord.data

import com.music.bitchord.data.settings.AppSettings
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request

/**
 * Checks a remote configuration JSON on GitHub to dynamically enable or disable
 * the seasonal theme (Winter UI and launcher icon) without needing an APK update.
 */
object SeasonalRemoteConfig {

    private const val CONFIG_URL =
        "https://raw.githubusercontent.com/code4nigel/ChordPlay/main/app/version/seasonal.json"

    const val DEFAULT_END_DATE = "2026-12-26"

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Returns whether the seasonal theme should be available for [today].
     * Stops automatically on and after [endDate] (ISO-8601 yyyy-MM-dd), e.g. `2026-12-26`.
     */
    fun isSeasonAvailable(
        active: Boolean,
        endDate: String?,
        today: LocalDate = LocalDate.now(),
    ): Boolean {
        if (!active) return false
        if (endDate.isNullOrBlank()) return true
        val parsedEndDate = runCatching { LocalDate.parse(endDate.trim()) }.getOrNull() ?: return true
        return today.isBefore(parsedEndDate)
    }

    suspend fun check() = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url(CONFIG_URL).build()
            val body = Http.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body.string()
            } ?: return@runCatching
            val root = json.parseToJsonElement(body) as? JsonObject ?: return@runCatching

            val isActive = root["active"]?.jsonPrimitive?.booleanOrNull ?: false
            val season = root["season"]?.jsonPrimitive?.contentOrNull ?: "winter"
            val endDate = root["end_date"]?.jsonPrimitive?.contentOrNull

            // Persist to local disk so next cold launch starts with correct state in 0ms
            AppSettings.setSeasonalRemoteConfig(
                active = isActive,
                season = season,
                endDate = endDate,
            )
        }
    }
}
