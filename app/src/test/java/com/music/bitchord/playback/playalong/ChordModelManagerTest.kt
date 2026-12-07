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
package com.music.bitchord.playback.playalong

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.security.MessageDigest

class ChordModelManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

    @Test
    fun matchingSha256InstallsAtomicallyAndResolvesReady() {
        val dir = tempFolder.newFolder()
        val payload = ByteArray(1024) { (it % 251).toByte() }
        val expectedHash = sha256(payload)

        val storage = ChordModelStorage(
            directoryOf = { dir },
            fileName = "test_chord_int8.onnx",
            expectedSha256 = expectedHash,
            minValidBytes = 1024L,
            streamDownload = { out, onProgress ->
                out.write(payload, 0, 512)
                onProgress(0.5f)
                out.write(payload, 512, 512)
                onProgress(1f)
            },
        )

        assertEquals(ChordModelState.NotDownloaded, storage.state.value)
        val result = storage.downloadAndVerifySync()
        assertEquals(ChordModelState.Ready(1024L), result)
        assertNotNull(storage.resolvedVerifiedPath())
        assertTrue(storage.targetFile().exists())
        assertFalse(storage.tempFile().exists())
    }

    @Test
    fun checksumMismatchRejectsAndDeletesTmpFile() {
        val dir = tempFolder.newFolder()
        val payload = "corrupt-onnx-bytes".repeat(128).toByteArray()

        val storage = ChordModelStorage(
            directoryOf = { dir },
            fileName = "test_chord_int8.onnx",
            expectedSha256 = "0".repeat(64),
            minValidBytes = 100L,
            streamDownload = { out, _ -> out.write(payload) },
        )

        val result = storage.downloadAndVerifySync()
        assertTrue(result is ChordModelState.Error)
        assertFalse(storage.targetFile().exists())
        assertFalse(storage.tempFile().exists())
        assertNull(storage.resolvedVerifiedPath())
    }

    @Test
    fun zeroByteOrIoFailureCleansUpTmpFile() {
        val dir = tempFolder.newFolder()
        val emptyStorage = ChordModelStorage(
            directoryOf = { dir },
            fileName = "empty.onnx",
            expectedSha256 = sha256(ByteArray(0)),
            minValidBytes = 1L,
            streamDownload = { _, _ -> },
        )
        val emptyResult = emptyStorage.downloadAndVerifySync()
        assertTrue(emptyResult is ChordModelState.Error)
        assertFalse(emptyStorage.tempFile().exists())
        assertFalse(emptyStorage.targetFile().exists())

        val ioStorage = ChordModelStorage(
            directoryOf = { dir },
            fileName = "io_fail.onnx",
            expectedSha256 = "a".repeat(64),
            minValidBytes = 1L,
            streamDownload = { out, _ ->
                out.write(ByteArray(64))
                throw IOException("Network dropped mid-stream")
            },
        )
        val ioResult = ioStorage.downloadAndVerifySync()
        assertTrue(ioResult is ChordModelState.Error)
        assertFalse(ioStorage.tempFile().exists())
        assertFalse(ioStorage.targetFile().exists())
    }

    @Test
    fun deleteClearsInstalledModelAndAllowsCleanRedownload() {
        val dir = tempFolder.newFolder()
        val payload = ByteArray(2048) { (it * 7).toByte() }
        val hash = sha256(payload)
        var attempts = 0

        val storage = ChordModelStorage(
            directoryOf = { dir },
            fileName = "reinstall.onnx",
            expectedSha256 = hash,
            minValidBytes = 2048L,
            streamDownload = { out, _ ->
                attempts++
                out.write(payload)
            },
        )

        assertTrue(storage.downloadAndVerifySync() is ChordModelState.Ready)
        assertEquals(1, attempts)

        val deletedState = storage.deleteModel()
        assertEquals(ChordModelState.NotDownloaded, deletedState)
        assertFalse(storage.targetFile().exists())
        assertNull(storage.resolvedVerifiedPath())

        // Tamper existing file -> refreshState purges invalid file back to NotDownloaded
        storage.targetFile().writeBytes(ByteArray(2048) { 9 })
        assertEquals(ChordModelState.NotDownloaded, storage.refreshState())
        assertFalse(storage.targetFile().exists())

        // Clean re-download succeeds
        assertEquals(ChordModelState.Ready(2048L), storage.downloadAndVerifySync())
        assertEquals(2, attempts)
    }
}
