package com.mediavault.core.v030

import com.mediavault.core.engine.CommandBuilder
import com.mediavault.core.engine.EngineDiagnostics
import com.mediavault.core.engine.EnginePaths
import com.mediavault.core.engine.ProgressEvent
import com.mediavault.core.engine.ProgressParser
import com.mediavault.core.model.ClipRange
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.model.MediaMode
import com.mediavault.core.queue.DownloadExecutor
import com.mediavault.core.queue.DownloadQueueEngine
import com.mediavault.core.queue.DownloadStatus
import com.mediavault.core.storage.VaultPathPolicy
import com.mediavault.core.update.DeltaApkPatcher
import com.mediavault.core.update.DeltaPatchResult
import com.mediavault.core.update.GitHubReleaseParser
import com.mediavault.core.url.UrlExtractor
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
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
import java.util.concurrent.atomic.AtomicReference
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

    @Test
    fun progressParserV2ExtractsBytesAndPreDownloadStages() {
        val exactLine = "[MV_PROG]|v2|downloading| 35.2%| 4.1MiB/s|12|18454937|52428800|NA|1|3|Directo Twitch | Parte 1"
        val exact = ProgressParser.parse(exactLine) as ProgressEvent.Downloading
        assertEquals(35.2f, exact.percent!!, 0.01f)
        assertEquals("4.1MiB/s", exact.speedLabel)
        assertEquals(12L, exact.etaSeconds)
        assertEquals(18_454_937L, exact.downloadedBytes)
        assertEquals(52_428_800L, exact.totalBytes)
        assertFalse(exact.isEstimatedTotal)
        assertEquals("Directo Twitch | Parte 1", exact.title)

        val hlsLine = "[MV_PROG]|v2|downloading| 12.0%| 2.5MiB/s|45|6291456|NA|52428800|NA|NA|VOD Twitch"
        val hls = ProgressParser.parse(hlsLine) as ProgressEvent.Downloading
        assertEquals(6_291_456L, hls.downloadedBytes)
        assertEquals(52_428_800L, hls.totalBytes)
        assertTrue(hls.isEstimatedTotal)

        val stage = ProgressParser.parse("[twitch:vod] 12345: Downloading m3u8 information") as ProgressEvent.Stage
        assertEquals("Obteniendo formatos...", stage.stage)
    }

    @Test
    fun commandBuilderAvoidsSleepAndEjsOnNonYoutubeSingleVideos() {
        val policy = VaultPathPolicy("/storage/emulated/0/Download/YtDw")
        val paths = EnginePaths(ffmpegDir = "/bin", quickJsBin = "/lib/libqjs.so")
        val twitchArgs = CommandBuilder.build(
            url = "https://www.twitch.tv/videos/123456789",
            config = DownloadConfig(mode = MediaMode.VIDEO),
            paths = policy,
            enginePaths = paths
        )
        assertFalse(twitchArgs.contains("--sleep-requests"))
        assertFalse(twitchArgs.contains("--remote-components"))
        assertFalse(twitchArgs.contains("--js-runtimes"))

        val ytPlaylistArgs = CommandBuilder.build(
            url = "https://www.youtube.com/playlist?list=PL123",
            config = DownloadConfig(mode = MediaMode.AUDIO),
            paths = policy,
            enginePaths = paths
        )
        assertTrue(ytPlaylistArgs.contains("--sleep-requests"))
        assertTrue(ytPlaylistArgs.contains("--remote-components"))
        assertTrue(ytPlaylistArgs.contains("--js-runtimes"))
    }

    @Test
    fun cancelledTaskInvokesImmediateKillAndNeverResurrectsOnLateProgress() = runBlocking {
        val killedId = AtomicReference<String?>(null)
        val executor = DownloadExecutor { _, onProgress, _ ->
            onProgress(
                ProgressEvent.Downloading(
                    percent = 10f,
                    speedLabel = "2MiB/s",
                    etaSeconds = 30,
                    playlistIndex = null,
                    playlistTotal = null,
                    title = "Twitch VOD",
                    downloadedBytes = 10_000_000L,
                    totalBytes = 100_000_000L
                )
            )
            // Simular proceso bloqueante que sigue emitiendo progreso tras cancel()
            repeat(5) {
                try {
                    delay(20)
                } catch (_: Throwable) {
                    // Emular callback tardío de proceso nativo antes de morir
                    onProgress(
                        ProgressEvent.Downloading(
                            percent = 15f,
                            speedLabel = "2MiB/s",
                            etaSeconds = 25,
                            playlistIndex = null,
                            playlistTotal = null,
                            title = "Twitch VOD"
                        )
                    )
                    throw IllegalStateException("Process destroyed with exit code 137")
                }
            }
        }

        val engine = DownloadQueueEngine(
            scope = this,
            executor = executor,
            maxConcurrentDownloads = 1,
            onCancelTask = { killedId.set(it) }
        )

        val task = engine.enqueue(listOf("https://www.twitch.tv/videos/999"), DownloadConfig()).first()
        repeat(20) {
            if (engine.tasks.value.first().hasStartedTransfer) return@repeat
            delay(10)
        }

        engine.cancel(task.id)
        delay(60)

        assertEquals(task.executionId, killedId.get())
        assertEquals(DownloadStatus.CANCELLED, engine.tasks.value.first().status)
        assertEquals("Cancelado", engine.tasks.value.first().stageLabel)
    }

    @Test
    fun diagnosticsDetectsYouTubeRateLimitAndBotChecksForAutoFallback() {
        assertTrue(
            EngineDiagnostics.isYouTubeBotOrRateLimitError(
                "WARNING: Unable to download webpage: HTTP Error 429: Too Many Requests\nERROR: Sign in to confirm you're not a bot."
            )
        )
        assertFalse(EngineDiagnostics.isYouTubeBotOrRateLimitError("ERROR: Video unavailable"))
    }

    @Test
    fun urlExtractorDetectsYouTubeTikTokAndTwitchPlatforms() {
        assertEquals("TikTok", UrlExtractor.detectPlatformLabel("https://vm.tiktok.com/ZM8abc123/"))
        assertEquals("Twitch", UrlExtractor.detectPlatformLabel("https://www.twitch.tv/videos/123456789"))
        assertEquals("YouTube", UrlExtractor.detectPlatformLabel("https://youtu.be/fregObNcHC8"))
    }
}
