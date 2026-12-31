package com.mediavault.core.v100

import com.mediavault.core.engine.CommandBuilder
import com.mediavault.core.engine.EngineDiagnostics
import com.mediavault.core.engine.EngineErrorKind
import com.mediavault.core.engine.ProgressEvent
import com.mediavault.core.engine.ProgressParser
import com.mediavault.core.engine.ProgressStageKind
import com.mediavault.core.model.AudioFormat
import com.mediavault.core.model.ClipRange
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.model.MediaMode
import com.mediavault.core.model.VideoQuality
import com.mediavault.core.queue.DownloadExecutor
import com.mediavault.core.queue.DownloadQueueEngine
import com.mediavault.core.queue.DownloadStatus
import com.mediavault.core.search.InnerTubeSearchParser
import com.mediavault.core.storage.VaultPathPolicy
import com.mediavault.core.stream.InnerTubeStreamParser
import com.mediavault.core.update.AtomicEngineUpdater
import com.mediavault.core.url.TwitchNoticeKind
import com.mediavault.core.url.UrlExtractor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.concurrent.CopyOnWriteArrayList

class V100Rc2HardeningTest {

    @Test
    fun streamParserKeepsVerticalShortsHdAndParsesHlsManifest() {
        val json = """
            {
              "playabilityStatus": {"status": "OK"},
              "videoDetails": {"title": "Vertical Short", "lengthSeconds": "45"},
              "streamingData": {
                "hlsManifestUrl": "https://manifest.googlevideo.com/api/manifest/hls_variant/example.m3u8",
                "adaptiveFormats": [
                  {"itag": 137, "width": 1080, "height": 1920, "bitrate": 2600000, "mimeType": "video/mp4; codecs=\"avc1.640028\"", "url": "https://cdn.example/short1080"},
                  {"itag": 136, "width": 720, "height": 1280, "bitrate": 1400000, "mimeType": "video/mp4; codecs=\"avc1.4d401f\"", "url": "https://cdn.example/short720"},
                  {"itag": 135, "width": 480, "height": 854, "bitrate": 800000, "mimeType": "video/mp4; codecs=\"avc1.4d401e\"", "url": "https://cdn.example/short480"},
                  {"itag": 140, "bitrate": 128000, "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "url": "https://cdn.example/aud_dub", "audioTrack": {"id": "es.3", "displayName": "Spanish (auto-dubbed)", "audioIsDefault": false}},
                  {"itag": 141, "bitrate": 127000, "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "url": "https://cdn.example/aud_orig", "audioTrack": {"id": "en.4", "displayName": "English original", "audioIsDefault": true}},
                  {"itag": 142, "bitrate": 192000, "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "url": "https://cdn.example/aud_desc", "audioTrack": {"id": "en.10", "displayName": "English descriptive", "audioIsDefault": false}}
                ]
              }
            }
        """.trimIndent()

        val parsed = InnerTubeStreamParser.parsePlayerResponse("short123456", json, "UA", "IOS_PRODUCER")
        assertNotNull(parsed)
        assertEquals(listOf(1080, 720, 480), parsed!!.videoVariants.map { it.height })
        assertEquals("https://manifest.googlevideo.com/api/manifest/hls_variant/example.m3u8", parsed.hlsManifestUrl)
        assertEquals(141, parsed.bestAudio!!.itag)
        assertEquals("https://cdn.example/aud_orig", parsed.bestAudio!!.url)
    }

    @Test
    fun streamParserAcceptsHlsOnlyPayload() {
        val json = """
            {
              "playabilityStatus": {"status": "OK"},
              "videoDetails": {"title": "Live Stream", "lengthSeconds": "0"},
              "streamingData": {
                "hlsManifestUrl": "https://manifest.googlevideo.com/live/playlist.m3u8"
              }
            }
        """.trimIndent()

        val parsed = InnerTubeStreamParser.parsePlayerResponse("live1234567", json, "UA", "IOS_PRODUCER")
        assertNotNull(parsed)
        assertTrue(parsed!!.isPlayable)
        assertEquals("https://manifest.googlevideo.com/live/playlist.m3u8", parsed.hlsManifestUrl)
    }

    @Test
    fun commandBuilderSupportsVerticalVideoSelectorAndUniqueClipRanges() {
        val policy = VaultPathPolicy("/storage/emulated/0/Download/YtDw")
        val cfg = DownloadConfig(mode = MediaMode.VIDEO, videoQuality = VideoQuality.P720)
        val args = CommandBuilder.build("https://youtube.com/shorts/abc12345678", cfg, policy)
        val fIdx = args.indexOf("-f")
        assertTrue(fIdx >= 0)
        val selector = args[fIdx + 1]
        assertTrue(selector.contains("height<=720"))
        assertTrue(selector.contains("width<=720"))

        val clipCfg = DownloadConfig(
            mode = MediaMode.AUDIO,
            audioFormat = AudioFormat.M4A,
            clipRange = ClipRange(startSeconds = 10L, endSeconds = 25L, exactCut = true)
        )
        val clipArgs = CommandBuilder.build("https://youtu.be/abc12345678", clipCfg, policy)
        assertFalse(clipArgs.contains("--continue"))
        assertTrue(clipArgs.contains("ffmpeg:-threads 2"))
        assertTrue(clipArgs.any { it.contains("[clip 00-10-00-25]") })

        val normM4a = CommandBuilder.buildAudioNormalizationArgs("/bin/ffmpeg", "/in.m4a", "/out.m4a", "m4a", 192)
        assertTrue(normM4a.contains("0:v?"))
        assertFalse(normM4a.contains("-vn"))

        val normOpus = CommandBuilder.buildAudioNormalizationArgs("/bin/ffmpeg", "/in.opus", "/out.opus", "opus", 160)
        assertTrue(normOpus.contains("-vn"))
    }

    @Test
    fun engineDiagnosticsClassifies403SabrPoTokenAndNonDateVersions() {
        assertTrue(EngineDiagnostics.isYouTubeBotOrRateLimitError("ERROR: HTTP Error 403: Forbidden"))
        assertTrue(EngineDiagnostics.isYouTubeBotOrRateLimitError("WARNING: SABR streaming enabled"))
        assertTrue(EngineDiagnostics.isYouTubeBotOrRateLimitError("ERROR: Requested format is not available"))
        assertTrue(EngineDiagnostics.isYouTubeBotOrRateLimitError("failed to load player for js challenge"))
        assertFalse(EngineDiagnostics.isTransientNetworkError("failed to load player for js challenge"))
        assertEquals(EngineErrorKind.YOUTUBE_BOT_OR_403, EngineDiagnostics.classifyError("HTTP Error 403: Forbidden"))
        assertEquals(EngineErrorKind.YOUTUBE_RATE_LIMIT, EngineDiagnostics.classifyError("HTTP Error 429: Too Many Requests"))

        val today = LocalDate.of(2026, 12, 31)
        assertTrue(EngineDiagnostics.isVersionOutdated("Integrada", referenceDate = today))
        assertFalse(EngineDiagnostics.isVersionOutdated("2026.12.20", referenceDate = today))
    }

    @Test
    fun urlExtractorHandlesUnicodeTrailingBangMixesChannelsAndTwitchReservedPaths() {
        val extracted = UrlExtractor.extract("Mira https://youtu.be/dQw4w9WgXcQ! genialisimo")
        assertEquals(listOf("https://youtu.be/dQw4w9WgXcQ"), extracted)
        assertEquals("dQw4w9WgXcQ", UrlExtractor.extractYouTubeVideoId("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ"))
        assertFalse(UrlExtractor.isPlaylistUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=RDdQw4w9WgXcQ"))
        assertFalse(UrlExtractor.isPlaylistUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=WL"))
        assertTrue(UrlExtractor.isPlaylistUrl("https://www.youtube.com/playlist?list=PL1234567890"))
        assertTrue(UrlExtractor.isYouTubeChannelUrl("https://www.youtube.com/@Cesahz"))
        assertFalse(UrlExtractor.isTwitchLiveChannelUrl("https://www.twitch.tv/settings"))
        assertTrue(UrlExtractor.isTwitchLiveChannelUrl("https://www.twitch.tv/some_streamer"))
        assertNull(UrlExtractor.detectTwitchNoticeKind("https://www.twitch.tv/some_streamer", "Connection reset by peer"))
        assertEquals(
            TwitchNoticeKind.OFFLINE,
            UrlExtractor.detectTwitchNoticeKind("https://www.twitch.tv/some_streamer", "ERROR: channel is offline")
        )
    }

    @Test
    fun searchParserHandlesLockupViewModelAndDistinguishesLiveFromPremiere() {
        val json = """
            {
              "contents": [
                {
                  "videoRenderer": {
                    "videoId": "prem1234567",
                    "title": {"simpleText": "Upcoming Premiere"},
                    "ownerText": {"runs": [{"text": "Channel A"}]}
                  }
                },
                {
                  "lockupViewModel": {
                    "contentId": "lock1234567",
                    "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                    "contentImage": {
                      "thumbnailViewModel": {
                        "image": {"sources": [{"url": "https://i.ytimg.com/vi/lock1234567/hqdefault.jpg"}]},
                        "overlays": [{"thumbnailBottomOverlayViewModel": {"badges": [
                          {"thumbnailBadgeViewModel": {"text": "4K"}},
                          {"thumbnailBadgeViewModel": {"text": "12:34"}}
                        ]}}]
                      }
                    },
                    "metadata": {
                      "lockupMetadataViewModel": {
                        "title": {"content": "Modern Video"},
                        "metadata": {"contentMetadataViewModel": {"metadataRows": [{"metadataParts": [{"text": {"content": "Creator"}}]}]}}
                      }
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val results = InnerTubeSearchParser.parse(json)
        assertEquals(2, results.size)
        assertFalse(results[0].isLive)
        assertEquals("lock1234567", results[1].videoId)
        assertEquals("12:34", results[1].durationLabel)
    }

    @Test
    fun progressParserClassifiesFixupAndStageKinds() {
        val fixup = ProgressParser.parse("[FixupM4a] Correcting container")
        assertTrue(fixup is ProgressEvent.PostProcessing)
        assertEquals(ProgressStageKind.MERGING, (fixup as ProgressEvent.PostProcessing).kind)

        val move = ProgressParser.parse("[MoveFiles] Moving file")
        assertTrue(move is ProgressEvent.PostProcessing)
        assertEquals(ProgressStageKind.POST_PROCESSING, (move as ProgressEvent.PostProcessing).kind)
    }

    @Test
    fun atomicEngineUpdaterStripsDotSlashPrefixFromChecksums() {
        val hash = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        assertEquals(hash, AtomicEngineUpdater.parseExpectedSha256("$hash  ./yt-dlp", "yt-dlp"))
        assertEquals(hash, AtomicEngineUpdater.parseExpectedSha256("$hash *./yt-dlp", "yt-dlp"))
    }

    @Test
    fun queueEngineAttemptScopedCancelDoesNotKillImmediateRetry() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val firstStarted = CompletableDeferred<Unit>()
            val firstGate = CompletableDeferred<Unit>()
            val secondCompleted = CompletableDeferred<Unit>()
            val cancelledExecIds = CopyOnWriteArrayList<String>()

            val executor = DownloadExecutor { task, _, _ ->
                if (task.attemptCount == 1) {
                    firstStarted.complete(Unit)
                    firstGate.await()
                } else {
                    secondCompleted.complete(Unit)
                }
            }
            val engine = DownloadQueueEngine(
                scope = scope,
                executor = executor,
                maxConcurrentDownloads = 1,
                onCancelTask = { execId -> cancelledExecIds.add(execId) }
            )

            val task = engine.enqueue(
                urls = listOf("https://youtu.be/dQw4w9WgXcQ"),
                config = DownloadConfig(mode = MediaMode.AUDIO)
            ).first()
            firstStarted.await()

            engine.cancel(task.id)
            assertTrue(engine.retry(task.id))
            secondCompleted.await()

            assertEquals(listOf("${task.id}#1"), cancelledExecIds.toList())
            val finalTask = engine.tasks.value.first { it.id == task.id }
            assertEquals(DownloadStatus.COMPLETED, finalTask.status)
            assertEquals(2, finalTask.attemptCount)
        } finally {
            scope.cancel()
        }
    }
}
