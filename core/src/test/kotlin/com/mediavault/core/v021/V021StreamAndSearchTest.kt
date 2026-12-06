package com.mediavault.core.v021

import com.mediavault.core.player.PlayableTrack
import com.mediavault.core.player.PlaybackQueueState
import com.mediavault.core.search.InnerTubeSearchParser
import com.mediavault.core.stream.InnerTubeStreamParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V021StreamAndSearchTest {

    @Test
    fun streamParserPrefersH264OverAv1AndSelectsRequestedQuality() {
        val sampleJson = """
            {
              "playabilityStatus": {"status": "OK"},
              "videoDetails": {"title": "Nirvana - Unplugged", "lengthSeconds": "218"},
              "streamingData": {
                "formats": [
                  {"itag": 18, "height": 360, "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"", "url": "https://cdn.example/mux360"}
                ],
                "adaptiveFormats": [
                  {"itag": 398, "height": 720, "bitrate": 1500000, "mimeType": "video/mp4; codecs=\"av01.0.05M.08\"", "url": "https://cdn.example/av1_720"},
                  {"itag": 136, "height": 720, "bitrate": 1200000, "mimeType": "video/mp4; codecs=\"avc1.4d401f\"", "url": "https://cdn.example/h264_720"},
                  {"itag": 137, "height": 1080, "bitrate": 2400000, "mimeType": "video/mp4; codecs=\"avc1.640028\"", "url": "https://cdn.example/h264_1080"},
                  {"itag": 134, "height": 360, "bitrate": 450000, "mimeType": "video/mp4; codecs=\"avc1.4d401e\"", "url": "https://cdn.example/h264_360"},
                  {"itag": 140, "bitrate": 131000, "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "url": "https://cdn.example/audio140"},
                  {"itag": 139, "bitrate": 49000, "mimeType": "audio/mp4; codecs=\"mp4a.40.5\"", "url": "https://cdn.example/audio139"}
                ]
              }
            }
        """.trimIndent()

        val parsed = InnerTubeStreamParser.parsePlayerResponse(
            videoId = "fregObNcHC8",
            json = sampleJson,
            userAgent = "TestUA",
            clientName = "ANDROID"
        )

        assertNotNull(parsed)
        assertEquals("Nirvana - Unplugged", parsed!!.title)
        assertEquals(218L, parsed.durationSeconds)
        assertEquals(3, parsed.videoVariants.size)
        assertEquals(listOf(1080, 720, 360), parsed.videoVariants.map { it.height })

        val v720 = parsed.selectVideoVariant(720)
        assertNotNull(v720)
        assertEquals(136, v720!!.itag)
        assertTrue(v720.isH264)
        assertEquals("https://cdn.example/h264_720", v720.url)

        val v480 = parsed.selectVideoVariant(480)
        assertEquals(360, v480!!.height)

        assertEquals(140, parsed.bestAudio!!.itag)
        assertEquals("https://cdn.example/mux360", parsed.muxedFallbackUrl)
    }

    @Test
    fun streamParserSupportsVp9WebmForHdPreviewAndPrefersVp9OverAv1() {
        val sampleJson = """
            {
              "playabilityStatus": {"status": "OK"},
              "videoDetails": {"title": "HD Sample", "lengthSeconds": "180"},
              "streamingData": {
                "formats": [
                  {"itag": 18, "height": 360, "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"", "url": "https://cdn.example/mux360"}
                ],
                "adaptiveFormats": [
                  {"itag": 399, "height": 1080, "bitrate": 2200000, "mimeType": "video/mp4; codecs=\"av01.0.08M.08\"", "url": "https://cdn.example/av1_1080"},
                  {"itag": 248, "height": 1080, "bitrate": 2000000, "mimeType": "video/webm; codecs=\"vp9\"", "url": "https://cdn.example/vp9_1080"},
                  {"itag": 247, "height": 720, "bitrate": 1100000, "mimeType": "video/webm; codecs=\"vp09.00.31.08\"", "url": "https://cdn.example/vp9_720"},
                  {"itag": 251, "bitrate": 130000, "mimeType": "audio/webm; codecs=\"opus\"", "url": "https://cdn.example/audio251"}
                ]
              }
            }
        """.trimIndent()

        val parsed = InnerTubeStreamParser.parsePlayerResponse(
            videoId = "abc12345678",
            json = sampleJson,
            userAgent = "TestUA",
            clientName = "ANDROID_VR"
        )

        assertNotNull(parsed)
        assertEquals(listOf(1080, 720), parsed!!.videoVariants.map { it.height })
        val v1080 = parsed.selectVideoVariant(1080)
        assertEquals(248, v1080!!.itag)
        assertEquals("https://cdn.example/vp9_1080", v1080.url)
        assertEquals(251, parsed.bestAudio!!.itag)
    }

    @Test
    fun streamParserRejectsLoginRequiredPayload() {
        val blockedJson = """
            {
              "playabilityStatus": {
                "status": "LOGIN_REQUIRED",
                "reason": "Sign in to confirm you are not a bot"
              }
            }
        """.trimIndent()

        val parsed = InnerTubeStreamParser.parsePlayerResponse("fregObNcHC8", blockedJson, "UA", "ANDROID_VR")
        assertNull(parsed)
    }

    @Test
    fun parsesFirefoxAutocompleteSuggestionsCleanly() {
        val raw = """["nirvana",["nirvana unplugged","nirvana smells like teen spirit","nirvana unplugged","nirvana live"]]"""
        val suggestions = InnerTubeSearchParser.parseSuggestions(raw, maxSuggestions = 5)
        assertEquals(
            listOf("nirvana unplugged", "nirvana smells like teen spirit", "nirvana live"),
            suggestions
        )
    }

    @Test
    fun parsesRelatedVideosFromModernLockupAndClassicCompactRenderers() {
        val nextJson = """
            {
              "contents": [
                {
                  "lockupViewModel": {
                    "contentId": "jVBVZ_v61O8",
                    "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                    "contentImage": {
                      "thumbnailViewModel": {
                        "image": {"sources": [{"url": "https://i.ytimg.com/vi/jVBVZ_v61O8/hqdefault.jpg"}]},
                        "overlays": [{"thumbnailBottomOverlayViewModel": {"badges": [{"thumbnailBadgeViewModel": {"text": "4:08"}}]}}]
                      }
                    },
                    "metadata": {
                      "lockupMetadataViewModel": {
                        "title": {"content": "Pearl Jam - Black (MTV Unplugged)"},
                        "metadata": {
                          "contentMetadataViewModel": {
                            "metadataRows": [{"metadataParts": [{"text": {"content": "Pearl Jam"}}]}]
                          }
                        }
                      }
                    }
                  }
                },
                {
                  "compactVideoRenderer": {
                    "videoId": "fregObNcHC8",
                    "title": {"simpleText": "Current Video Should Be Excluded"},
                    "shortBylineText": {"runs": [{"text": "Nirvana"}]},
                    "lengthText": {"simpleText": "3:38"}
                  }
                },
                {
                  "compactVideoRenderer": {
                    "videoId": "hTWKbfoikeg",
                    "title": {"simpleText": "Nirvana - Smells Like Teen Spirit"},
                    "shortBylineText": {"runs": [{"text": "NirvanaVEVO"}]},
                    "lengthText": {"simpleText": "4:39"}
                  }
                }
              ]
            }
        """.trimIndent()

        val related = InnerTubeSearchParser.parseRelatedVideos(nextJson, excludeVideoId = "fregObNcHC8")
        assertEquals(2, related.size)
        assertEquals("jVBVZ_v61O8", related[0].videoId)
        assertEquals("Pearl Jam - Black (MTV Unplugged)", related[0].title)
        assertEquals("Pearl Jam", related[0].channelName)
        assertEquals("4:08", related[0].durationLabel)
        assertFalse(related[0].isLive)

        assertEquals("hTWKbfoikeg", related[1].videoId)
        assertEquals("NirvanaVEVO", related[1].channelName)
    }

    @Test
    fun queueReorderKeepsCurrentTrackSelectedAndUpdatesPlayOrder() {
        val tracks = (1..4).map { i ->
            PlayableTrack(
                id = "t$i",
                title = "Track $i",
                subtitle = "General",
                sourceUri = "/t$i.m4a",
                isLocal = true,
                isVideo = false
            )
        }
        // Pista actual: Track 2 (índice 1)
        val initial = PlaybackQueueState.fromTracks(tracks, startIndex = 1)
        assertEquals("t2", initial.currentTrack?.id)

        // Mover Track 4 (pos 3) al principio (pos 0) -> Track 2 debe seguir siendo actual (ahora en pos 2)
        val movedBefore = initial.moveInPlayOrder(fromPos = 3, toPos = 0)
        assertEquals(listOf("t4", "t1", "t2", "t3"), movedBefore.orderedTracks.map { it.id })
        assertEquals("t2", movedBefore.currentTrack?.id)
        assertEquals(2, movedBefore.orderPosition)

        // Mover la pista actual (pos 2) a pos 0 -> sigue siendo actual en pos 0
        val movedCurrent = movedBefore.moveInPlayOrder(fromPos = 2, toPos = 0)
        assertEquals(listOf("t2", "t4", "t1", "t3"), movedCurrent.orderedTracks.map { it.id })
        assertEquals("t2", movedCurrent.currentTrack?.id)
        assertEquals(0, movedCurrent.orderPosition)

        // Saltar a pos 3 -> Track 3
        val jumped = movedCurrent.jumpToOrderPosition(3)
        assertEquals("t3", jumped.currentTrack?.id)
    }
}
