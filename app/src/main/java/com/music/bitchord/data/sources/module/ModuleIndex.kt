/*
 * Adapted from Convx (https://github.com/cosmictaserdev-creator/Convx, GPL-3.0).
 * Copyright (C) 2026 Kushagra Singh and BitChord contributors <https://github.com/kushagrasinghx/BitChord>
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord.data.sources.module

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.security.MessageDigest
import java.util.Locale

/**
 * Parses a raw module-index JSON body into a flat list of [SpineModule]s.
 *
 * Index servers organise modules under arbitrary "category:<key>" top-level
 * keys (e.g. "category:music", "category:debrid_modules",
 * "category:ricky_modules"). A fixed-field data class would silently drop
 * every module under an unrecognised key; scanning for any key that starts
 * with "category:" picks them all up — the same approach Convx takes.
 */
object ModuleIndex {

    private val excludedCategories = setOf("category:artworks", "category:testing")
    private val listSerializer = ListSerializer(SpineModule.serializer())
    private val sha256HexRegex = Regex("^[0-9a-f]{64}$")

    fun parseModules(json: Json, body: String): List<SpineModule> {
        val obj = json.decodeFromString(JsonObject.serializer(), body)
        return obj.entries
            .filter { it.key.startsWith("category:") && it.key !in excludedCategories }
            .flatMap { (_, value) ->
                runCatching { json.decodeFromJsonElement(listSerializer, value) }
                    .getOrElse { emptyList() }
            }
            .distinctBy { it.id }
    }

    /**
     * Normalizes an optional declared `sha256` checksum string (stripping any
     * `sha256:` prefix and lowercasing) and returns null if it is not a valid
     * 64-character hex digest.
     */
    internal fun normalizeSha256(raw: String?): String? {
        val cleaned = raw
            ?.trim()
            ?.removePrefix("sha256:")
            ?.removePrefix("SHA256:")
            ?.lowercase(Locale.ROOT)
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        return cleaned.takeIf { sha256HexRegex.matches(it) }
    }

    internal fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val hexChars = CharArray(digest.size * 2)
        val digits = "0123456789abcdef"
        for (i in digest.indices) {
            val v = digest[i].toInt() and 0xFF
            hexChars[i * 2] = digits[v ushr 4]
            hexChars[i * 2 + 1] = digits[v and 0x0F]
        }
        return String(hexChars)
    }

    internal fun sha256Hex(text: String): String = sha256Hex(text.toByteArray(Charsets.UTF_8))

    internal fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
}
