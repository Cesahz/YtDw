package com.mediavault.core.v020

import com.mediavault.core.model.MediaMode
import com.mediavault.core.player.PlayableTrack
import com.mediavault.core.player.PlaybackQueueState
import com.mediavault.core.player.RepeatMode
import com.mediavault.core.search.InnerTubeSearchParser
import com.mediavault.core.storage.DuplicateDetector
import com.mediavault.core.storage.IndexedMediaRecord
import com.mediavault.core.storage.PendingDownloadCandidate
import com.mediavault.core.update.ChangelogParser
import com.mediavault.core.url.UrlExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class V020CoreModulesTest {

    @Test
    fun `parses innertube youtube search json deduplicating ids`() {
        val payload = """
            {
              "contents": {
                "twoColumnSearchResultsRenderer": {
                  "primaryContents": {
                    "sectionListRenderer": {
                      "contents": [
                        {
                          "itemSectionRenderer": {
                            "contents": [
                              {
                                "videoRenderer": {
                                  "videoId": "fregObNcHC8",
                                  "title": { "runs": [{ "text": "Nirvana - The Man Who Sold The World" }] },
                                  "ownerText": { "runs": [{ "text": "Nirvana" }] },
                                  "lengthText": { "simpleText": "4:21" },
                                  "thumbnail": { "thumbnails": [{ "url": "https://i.ytimg.com/vi/fregObNcHC8/hqdefault.jpg" }] }
                                }
                              },
                              {
                                "videoRenderer": {
                                  "videoId": "fregObNcHC8",
                                  "title": { "runs": [{ "text": "Duplicate" }] }
                                }
                              }
                            ]
                          }
                        }
                      ]
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val results = InnerTubeSearchParser.parse(payload)
        assertEquals(1, results.size)
        assertEquals("fregObNcHC8", results[0].videoId)
        assertEquals("Nirvana - The Man Who Sold The World", results[0].title)
        assertEquals("Nirvana", results[0].channelName)
        assertEquals("4:21", results[0].durationLabel)
    }

    @Test
    fun `parses and sorts embedded release changelogs newest first`() {
        val files = mapOf(
            "v0.1.0.md" to "# YtDw v0.1.0\n\nBase inicial.\n\n## Novedades\n- **Motor**: yt-dlp",
            "v0.2.0.md" to "# YtDw v0.2.0\n\nBuscador y reproductor.\n\n## Mejoras\n- Buscador nativo\n- Reproductor offline",
            "v0.1.2.md" to "# YtDw v0.1.2\n\nOptimización.\n\n## Correcciones\n- Caché limpia"
        )
        val parsed = ChangelogParser.parseAll(files)
        assertEquals(listOf("v0.2.0", "v0.1.2", "v0.1.0"), parsed.map { it.versionTag })
        assertEquals(2, parsed[0].sections.first().items.size)
        assertEquals("Motor: yt-dlp", parsed[2].sections.first().items.first())
    }

    @Test
    fun `detects duplicate downloads across folders while ignoring clips`() {
        val existing = listOf(
            IndexedMediaRecord(
                videoId = "fregObNcHC8",
                mode = MediaMode.AUDIO,
                isClip = false,
                title = "Nirvana",
                folderName = "General",
                filePath = "/Download/media/audio/General/Nirvana.m4a"
            )
        )
        val candidates = listOf(
            PendingDownloadCandidate(
                url = "https://youtu.be/fregObNcHC8",
                videoId = "fregObNcHC8",
                title = "Nirvana",
                mode = MediaMode.AUDIO,
                targetFolder = "Gym",
                isClip = false
            ),
            PendingDownloadCandidate(
                url = "https://youtu.be/fregObNcHC8",
                videoId = "fregObNcHC8",
                title = "Nirvana clip",
                mode = MediaMode.AUDIO,
                targetFolder = "clips",
                isClip = true
            )
        )

        val conflicts = DuplicateDetector.findConflicts(candidates, existing) { true }
        assertEquals(1, conflicts.size)
        assertFalse(conflicts[0].sameFolder)
        assertEquals("General", conflicts[0].existing.folderName)
        assertEquals("Gym", conflicts[0].candidate.targetFolder)
    }

    @Test
    fun `playback queue handles shuffle keeping current track first and repeat modes`() {
        val tracks = (1..5).map { i ->
            PlayableTrack("id$i", "Track $i", "General", "/path/$i.m4a", isLocal = true, isVideo = false)
        }
        var state = PlaybackQueueState.fromTracks(tracks, startIndex = 2, shuffle = false)
        assertEquals("id3", state.currentTrack?.id)

        state = state.toggleShuffle(Random(42))
        assertTrue(state.shuffleEnabled)
        assertEquals("id3", state.currentTrack?.id)
        assertEquals(0, state.orderPosition)
        assertEquals(5, state.playOrder.distinct().size)

        state = state.cycleRepeatMode()
        assertEquals(RepeatMode.ALL, state.repeatMode)
        state = state.previous()
        assertEquals(4, state.orderPosition)
    }

    @Test
    fun `detects youtube playlist urls accurately`() {
        assertTrue(UrlExtractor.isPlaylistUrl("https://www.youtube.com/playlist?list=PL123456"))
        assertTrue(UrlExtractor.isPlaylistUrl("https://www.youtube.com/watch?v=fregObNcHC8&list=PL123456"))
        assertFalse(UrlExtractor.isPlaylistUrl("https://youtu.be/fregObNcHC8"))
    }
}
