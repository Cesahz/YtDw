package com.mediavault.core.v030

import com.mediavault.core.engine.CommandBuilder
import com.mediavault.core.model.ClipRange
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.model.MediaMode
import com.mediavault.core.storage.VaultPathPolicy
import com.mediavault.core.update.DeltaApkPatcher
import com.mediavault.core.update.DeltaPatchResult
import com.mediavault.core.update.GitHubReleaseParser
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.random.Random

class V030CoreFeaturesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun clipRangeParsesAndFormatsTimestampsAndSections() {
        assertEquals(0L, ClipRange.parseTimestamp("00:00"))
        assertEquals(75L, ClipRange.parseTimestamp("01:15"))
        assertEquals(3665L, ClipRange.parseTimestamp("1:01:05"))
        assertNull(ClipRange.parseTimestamp("01:75"))

        val clip = ClipRange(startSeconds = 65L, endSeconds = 190L, exactCut = true, customTitle = "Solo guitarra")
        assertEquals(125L, clip.durationSeconds)
        assertEquals("*00:01:05-00:03:10", clip.formatDownloadSection())
        assertEquals("01:05", ClipRange.formatShortTimestamp(65L))
    }

    @Test
    fun vaultPathPolicyDefaultsToYtDwAndExposesClipsAndCovers() {
        assertEquals("YtDw", VaultPathPolicy.DEFAULT_ROOT_FOLDER_NAME)
        assertEquals("media", VaultPathPolicy.LEGACY_ROOT_FOLDER_NAME)
        val policy = VaultPathPolicy("/storage/emulated/0/Download/YtDw")
        assertEquals("/storage/emulated/0/Download/YtDw/clips/audio", policy.clipsRoot(MediaMode.AUDIO))
        assertEquals("/storage/emulated/0/Download/YtDw/clips/video", policy.clipsRoot(MediaMode.VIDEO))
        assertEquals("/storage/emulated/0/Download/YtDw/.meta/covers", policy.coversDir())
        assertEquals(
            "/storage/emulated/0/Download/YtDw/clips/video/Momento Epico.%(ext)s",
            policy.buildClipOutputTemplate(MediaMode.VIDEO, "Momento: Epico?")
        )
    }

    @Test
    fun commandBuilderEmitsDownloadSectionsAndBypassesArchiveForClips() {
        val policy = VaultPathPolicy("/Download/YtDw")
        val clip = ClipRange(startSeconds = 10L, endSeconds = 45L, exactCut = true, customTitle = "Intro")
        val args = CommandBuilder.build(
            url = "https://youtu.be/dQw4w9WgXcQ",
            config = DownloadConfig(mode = MediaMode.VIDEO, clipRange = clip),
            paths = policy
        )

        val sectionIdx = args.indexOf("--download-sections")
        assertTrue(sectionIdx >= 0)
        assertEquals("*00:00:10-00:00:45", args[sectionIdx + 1])
        assertTrue(args.contains("--force-keyframes-at-cuts"))
        assertFalse(args.contains("--download-archive"))
        assertTrue(args.contains("--force-overwrites"))
    }

    @Test
    fun deltaApkPatcherReconstructsTargetBitForBitAndRejectsTamperedBase() {
        val dir = tempFolder.newFolder("delta_test")
        val baseFile = File(dir, "base.apk")
        val targetFile = File(dir, "target.apk")
        val patchFile = File(dir, "update.ydelta")
        val outFile = File(dir, "reconstructed.apk")

        val sharedPayload = Random(42).nextBytes(120_000)
        val oldTail = Random(1).nextBytes(8_000)
        val newTail = Random(2).nextBytes(9_500)

        baseFile.writeBytes(sharedPayload + oldTail)
        targetFile.writeBytes(sharedPayload + newTail)

        DeltaApkPatcher.createPatch(baseFile, targetFile, patchFile, blockSize = 4096)
        // El parche delta debe ser mucho menor que el APK destino completo
        assertTrue("Patch (${patchFile.length()}) should be much smaller than target (${targetFile.length()})",
            patchFile.length() < targetFile.length() / 3)

        val result = DeltaApkPatcher.applyPatch(baseFile, patchFile, outFile)
        assertTrue(result is DeltaPatchResult.Success)
        assertArrayEquals(targetFile.readBytes(), outFile.readBytes())

        // Base alterada debe ser rechazada limpiamente
        val wrongBase = File(dir, "wrong.apk").apply { writeBytes(Random(99).nextBytes(50_000)) }
        val badResult = DeltaApkPatcher.applyPatch(wrongBase, patchFile, File(dir, "bad.apk"))
        assertTrue(badResult is DeltaPatchResult.Failed)
    }

    @Test
    fun githubReleaseParserExtractsDeltaPatchAssets() {
        val json = """
            {
              "tag_name": "v0.3.0",
              "name": "YtDw v0.3.0",
              "body": "Notas",
              "html_url": "https://github.com/Cesahz/YtDw/releases/tag/v0.3.0",
              "prerelease": false,
              "assets": [
                {
                  "name": "YtDw-v0.3.0-arm64-v8a.apk",
                  "browser_download_url": "https://github.com/Cesahz/YtDw/releases/download/v0.3.0/YtDw-v0.3.0-arm64-v8a.apk",
                  "size": 70000000
                },
                {
                  "name": "YtDw-delta-from-v0.2.3-to-v0.3.0.ydelta",
                  "browser_download_url": "https://github.com/Cesahz/YtDw/releases/download/v0.3.0/YtDw-delta-from-v0.2.3-to-v0.3.0.ydelta",
                  "size": 4500000
                },
                {
                  "name": "SHA256SUMS.txt",
                  "browser_download_url": "https://github.com/Cesahz/YtDw/releases/download/v0.3.0/SHA256SUMS.txt",
                  "size": 220
                }
              ]
            }
        """.trimIndent()

        val release = GitHubReleaseParser.parseSingleRelease(json)
        assertNotNull(release)
        val delta = release!!.findDeltaForInstalledVersion("0.2.3")
        assertNotNull(delta)
        assertEquals("YtDw-delta-from-v0.2.3-to-v0.3.0.ydelta", delta!!.fileName)
        assertEquals(4_500_000L, delta.sizeBytes)
        assertNull(release.findDeltaForInstalledVersion("0.2.1"))
    }
}
