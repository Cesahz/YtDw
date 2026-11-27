package com.mediavault.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AtomicEngineUpdaterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `replaces binary atomically when sha256 and smoke test pass`() {
        val target = File(tempFolder.root, "yt-dlp").apply { writeText("old-binary") }
        val newBytes = "new-yt-dlp-2026-11-27".toByteArray()
        val tempForHash = File(tempFolder.root, "hash_ref").apply { writeBytes(newBytes) }
        val expectedHash = AtomicEngineUpdater.computeSha256(tempForHash)
        tempForHash.delete()

        val downloader = object : BinaryDownloader {
            override fun downloadToFile(url: String, destFile: File): Boolean {
                destFile.writeBytes(newBytes)
                return true
            }

            override fun downloadText(url: String): String =
                "$expectedHash  yt-dlp\n"
        }

        val updater = AtomicEngineUpdater(
            downloader = downloader,
            smokeTester = { "2026.11.27" }
        )

        val result = updater.update(target)
        assertEquals(UpdateResult.Updated("2026.11.27"), result)
        assertEquals("new-yt-dlp-2026-11-27", target.readText())
    }

    @Test
    fun `rejects corrupted sha256 and preserves previous binary`() {
        val target = File(tempFolder.root, "yt-dlp").apply { writeText("old-working-binary") }
        val downloader = object : BinaryDownloader {
            override fun downloadToFile(url: String, destFile: File): Boolean {
                destFile.writeText("tampered-bytes")
                return true
            }

            override fun downloadText(url: String): String =
                "0".repeat(64) + "  yt-dlp\n"
        }

        val updater = AtomicEngineUpdater(downloader = downloader, smokeTester = { "2026.11.27" })
        val result = updater.update(target)

        assertTrue(result is UpdateResult.Failed)
        assertEquals("old-working-binary", target.readText())
    }

    @Test
    fun `rejects binary failing smoke test and preserves previous binary`() {
        val target = File(tempFolder.root, "yt-dlp").apply { writeText("old-working-binary") }
        val newBytes = "broken-exec".toByteArray()
        val hashFile = File(tempFolder.root, "h").apply { writeBytes(newBytes) }
        val hash = AtomicEngineUpdater.computeSha256(hashFile)
        hashFile.delete()

        val downloader = object : BinaryDownloader {
            override fun downloadToFile(url: String, destFile: File): Boolean {
                destFile.writeBytes(newBytes)
                return true
            }

            override fun downloadText(url: String): String = "$hash  yt-dlp\n"
        }

        val updater = AtomicEngineUpdater(downloader = downloader, smokeTester = { null })
        val result = updater.update(target)

        assertTrue(result is UpdateResult.Failed)
        assertEquals("old-working-binary", target.readText())
    }
}
