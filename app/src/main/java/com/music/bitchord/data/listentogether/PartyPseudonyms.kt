/*
 * Copyright (C) 2026 BitChord Project
 * Copyright (C) 2026 Shivanshu (code4nigel) <https://github.com/code4nigel/ChordPlay>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord.data.listentogether

import java.net.URI
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Derives the identifiers sent to a Listen Together server from a local secret
 * plus that server's canonical base URL. The same device/account keeps a stable
 * identity on that server for rejoin while preventing two servers from linking
 * a listener across hosts.
 */
internal object PartyPseudonyms {
    private const val VERSION = "bit-chord/party-pseudonym/v1"

    fun derive(secret: String, serverBase: String, subject: String): String {
        val message = field(VERSION) + field(canonicalServer(serverBase)) + field(subject)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(message.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(32)
    }

    private fun field(value: String): String = "${value.length}:$value"

    internal fun canonicalServer(raw: String): String {
        val fallback = raw.trim().trimEnd('/').lowercase(Locale.ROOT)
        return runCatching {
            val uri = URI(raw.trim())
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return@runCatching fallback
            val host = uri.host?.lowercase(Locale.ROOT) ?: return@runCatching fallback
            val port = when {
                (scheme == "https" && uri.port == 443) || (scheme == "http" && uri.port == 80) -> -1
                else -> uri.port
            }
            val path = uri.path.orEmpty().trimEnd('/')
            buildString {
                append(scheme).append("://").append(host)
                if (port >= 0) append(':').append(port)
                append(path)
            }
        }.getOrDefault(fallback)
    }
}
