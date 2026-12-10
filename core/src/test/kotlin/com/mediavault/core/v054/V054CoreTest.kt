package com.mediavault.core.v054

import com.mediavault.core.engine.CommandBuilder
import com.mediavault.core.importer.VersionIteratorMode
import com.mediavault.core.library.TrackVersionSwapPolicy
import com.mediavault.core.model.AudioFormat
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.model.MediaMode
import com.mediavault.core.player.PlayableTrack
import com.mediavault.core.player.PlaybackQueueState
import com.mediavault.core.storage.VaultPathPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class V054CoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun buildSearchQueryRespectsDirectUrlsModesAndAvoidsDuplicateSuffixes() {
        val source = TrackVersionSwapPolicy.buildSourceTrack(
            displayTitle = "Heart to Heart",
            rawFileName = "Heart to Heart.m4a",
            artist = "Mac DeMarco",
            durationMs = 211_000L,
            variantTag = null
        )

        val directUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        assertEquals(
            directUrl,
            TrackVersionSwapPolicy.buildSearchQuery(source, directUrl, VersionIteratorMode.COVER, applyModeSuffix = true)
        )

        assertEquals(
            "Mac DeMarco Heart to Heart studio session",
            TrackVersionSwapPolicy.buildSearchQuery(
                source,
                "Mac DeMarco Heart to Heart studio session",
                VersionIteratorMode.OFFICIAL,
                applyModeSuffix = false
            )
        )

        val slowed = TrackVersionSwapPolicy.buildSearchQuery(
            source,
            "Mac DeMarco Heart to Heart",
            VersionIteratorMode.SLOWED,
            applyModeSuffix = true
        )
        assertTrue(slowed.contains("slowed reverb", ignoreCase = true))

        val alreadySlowed = TrackVersionSwapPolicy.buildSearchQuery(
            source,
            "Mac DeMarco Heart to Heart slowed reverb",
            VersionIteratorMode.SLOWED,
            applyModeSuffix = true
        )
        assertEquals("Mac DeMarco Heart to Heart slowed reverb", alreadySlowed)
    }

    @Test
    fun planReplacementFileNamePreservesNewExtensionAndAvoidsSiblingCollisions() {
        val siblings = setOf("Heart to Heart.m4a", "Other Track.m4a", "Heart to Heart.opus")
        // Al conservar metadatos y cambiar de .m4a a .m4a, reutiliza su propio nombre sin sufijo
        val sameExt = TrackVersionSwapPolicy.planReplacementFileName(
            oldFileName = "Heart to Heart.m4a",
            stagedFileName = "track_abcd.m4a",
            keepOriginalMetadata = true,
            preferredTitle = "Heart to Heart",
            existingSiblingNames = siblings
        )
        assertEquals("Heart to Heart.m4a", sameExt)

        // Si cambió de extensión a .opus y ya existe otro archivo .opus distinto, genera nombre único
        val collidingExt = TrackVersionSwapPolicy.planReplacementFileName(
            oldFileName = "Heart to Heart.m4a",
            stagedFileName = "track_abcd.opus",
            keepOriginalMetadata = true,
            preferredTitle = "Heart to Heart",
            existingSiblingNames = siblings
        )
        assertTrue(collidingExt.endsWith(".opus"))
        assertFalse(collidingExt.equals("Heart to Heart.opus", ignoreCase = true))

        // Sin conservar metadatos, adopta el nuevo título con la extensión real descargada
        val freshName = TrackVersionSwapPolicy.planReplacementFileName(
            oldFileName = "Heart to Heart.m4a",
            stagedFileName = "track_abcd.mp3",
            keepOriginalMetadata = false,
            preferredTitle = "Heart to Heart Acoustic",
            existingSiblingNames = siblings
        )
        assertEquals("Heart to Heart Acoustic.mp3", freshName)
    }

    @Test
    fun resolveVariantTagUpdatesOrClearsVariantCleanly() {
        assertNull(
            TrackVersionSwapPolicy.resolveVariantTag(
                mode = VersionIteratorMode.OFFICIAL,
                candidateTitle = "Mac DeMarco - Heart to Heart (Official Audio)",
                originalVariantTag = "Live",
                keepOriginalMetadata = true
            )
        )
        assertEquals(
            "Acoustic",
            TrackVersionSwapPolicy.resolveVariantTag(
                mode = VersionIteratorMode.ACOUSTIC,
                candidateTitle = "Heart to Heart Unplugged",
                originalVariantTag = null,
                keepOriginalMetadata = true
            )
        )
        assertEquals(
            "Slowed",
            TrackVersionSwapPolicy.resolveVariantTag(
                mode = VersionIteratorMode.SLOWED,
                candidateTitle = "Heart to Heart",
                originalVariantTag = null,
                keepOriginalMetadata = true
            )
        )
    }

    @Test
    fun commandBuilderStagingModeIsolatesOutputAndDisablesPlaylistAndArchive() {
        val root = tempFolder.newFolder("vault").absolutePath
        val staging = tempFolder.newFolder("swap_stage").absolutePath
        val policy = VaultPathPolicy(root)
        val pairs = CommandBuilder.buildOptionPairs(
            url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL123456",
            config = DownloadConfig(mode = MediaMode.AUDIO, audioFormat = AudioFormat.M4A),
            paths = policy,
            bypassArchive = true,
            stagingOutputDir = staging,
            stagingBaseName = "track_1234"
        )

        assertTrue(pairs.any { it.first == "--paths" && it.second == "home:$staging" })
        assertTrue(pairs.any { it.first == "-P" && it.second == "temp:$staging" })
        assertTrue(pairs.any { it.first == "-o" && it.second == "track_1234.%(ext)s" })
        assertTrue(pairs.any { it.first == "--no-playlist" })
        assertTrue(pairs.any { it.first == "--force-overwrites" })
        assertFalse(pairs.any { it.first == "--download-archive" })
    }

    @Test
    fun playbackQueueStateReplaceLocalTrackPreservesOrderAndCurrentPosition() {
        val t1 = PlayableTrack("p1", "Track 1", "A", "/vault/1.m4a", isLocal = true, isVideo = false)
        val t2 = PlayableTrack("p2", "Track 2", "B", "/vault/2.m4a", isLocal = true, isVideo = false)
        val t3 = PlayableTrack("p3", "Track 3", "C", "/vault/3.m4a", isLocal = true, isVideo = false)
        val queue = PlaybackQueueState.restoreExactOrder(
            tracks = listOf(t1, t2, t3),
            orderPosition = 1,
            shuffleEnabled = true
        )
        val replacement = PlayableTrack(
            id = "/vault/2_new.opus",
            title = "Track 2",
            subtitle = "B",
            sourceUri = "/vault/2_new.opus",
            isLocal = true,
            isVideo = false,
            videoId = "newVid12345"
        )

        val updated = queue.replaceLocalTrack("/vault/2.m4a", replacement)
        assertEquals(1, updated.orderPosition)
        assertTrue(updated.shuffleEnabled)
        assertEquals(listOf(0, 1, 2), updated.playOrder)
        assertEquals("/vault/2_new.opus", updated.currentTrack?.sourceUri)
        assertEquals("newVid12345", updated.currentTrack?.videoId)
    }
}
