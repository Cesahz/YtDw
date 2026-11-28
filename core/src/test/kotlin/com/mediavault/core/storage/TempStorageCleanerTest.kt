package com.mediavault.core.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TempStorageCleanerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `cleans expired temp files while preserving nomedia and fresh files`() {
        val root = tempFolder.newFolder("tmp_test")
        val nomedia = File(root, ".nomedia").apply { createNewFile() }
        val oldFile = File(root, "partial.f251.part").apply {
            writeBytes(ByteArray(2048))
            setLastModified(1_000L)
        }
        val freshFile = File(root, "active.part").apply {
            writeBytes(ByteArray(1024))
            setLastModified(100_000L)
        }

        val summary = TempStorageCleaner.cleanDirectory(
            dir = root,
            nowMillis = 105_000L,
            maxAgeMillis = 50_000L
        )

        assertEquals(1, summary.deletedFiles)
        assertEquals(2048L, summary.freedBytes)
        assertTrue(nomedia.exists())
        assertFalse(oldFile.exists())
        assertTrue(freshFile.exists())
    }

    @Test
    fun `purges all files immediately when maxAgeMillis is zero`() {
        val root = tempFolder.newFolder("cache_test")
        val apk = File(root, "YtDw-v0.1.0-arm64-v8a.apk").apply { writeBytes(ByteArray(4096)) }

        assertEquals(4096L, TempStorageCleaner.calculateSizeBytes(root))
        val summary = TempStorageCleaner.cleanDirectory(root, maxAgeMillis = 0L)
        assertEquals(1, summary.deletedFiles)
        assertEquals(4096L, summary.freedBytes)
        assertFalse(apk.exists())
    }
}
