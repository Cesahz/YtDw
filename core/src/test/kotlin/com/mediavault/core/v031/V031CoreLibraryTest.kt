package com.mediavault.core.v031

import com.mediavault.core.library.DurationFilter
import com.mediavault.core.library.MappedFolderNoiseFilter
import com.mediavault.core.library.PlaylistOrderHelper
import com.mediavault.core.library.SessionSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V031CoreLibraryTest {

    @Test
    fun durationFilterMatchesAudioAndVideoRangesAccurately() {
        assertTrue(DurationFilter.ALL.matches(0L))
        assertTrue(DurationFilter.ALL.matches(250_000L))

        assertTrue(DurationFilter.UNDER_5M.matches(180_000L))
        assertFalse(DurationFilter.UNDER_5M.matches(300_000L))
        assertFalse(DurationFilter.UNDER_5M.matches(0L))

        assertTrue(DurationFilter.BETWEEN_5_20M.matches(300_000L))
        assertTrue(DurationFilter.BETWEEN_5_20M.matches(900_000L))
        assertTrue(DurationFilter.BETWEEN_5_20M.matches(1_200_000L))
        assertFalse(DurationFilter.BETWEEN_5_20M.matches(1_200_001L))

        assertTrue(DurationFilter.OVER_20M.matches(1_800_000L))
        assertFalse(DurationFilter.OVER_20M.matches(1_200_000L))
    }

    @Test
    fun mappedFolderNoiseFilterBlocksWhatsAppAndShortMemeAudiosOnlyForExternalFolders() {
        assertTrue(MappedFolderNoiseFilter.isNoisyDirectory("WhatsApp Audio", excludeNoisyFolders = true))
        assertTrue(MappedFolderNoiseFilter.isNoisyDirectory("WhatsApp Voice Notes", excludeNoisyFolders = true))
        assertTrue(MappedFolderNoiseFilter.isNoisyDirectory("Notifications", excludeNoisyFolders = true))
        assertTrue(MappedFolderNoiseFilter.isNoisyDirectory(".thumbnails", excludeNoisyFolders = true))
        assertFalse(MappedFolderNoiseFilter.isNoisyDirectory("Rock 90s", excludeNoisyFolders = true))
        assertFalse(MappedFolderNoiseFilter.isNoisyDirectory("WhatsApp Audio", excludeNoisyFolders = false))

        // Audios cortos externos (< 30 s) se ocultan, pero archivos en Bóveda o videos no se filtran por el escudo de audio
        assertFalse(
            MappedFolderNoiseFilter.passesDurationShield(
                durationMs = 12_000L,
                minDurationSeconds = 30,
                isMappedExternal = true,
                isAudio = true
            )
        )
        assertTrue(
            MappedFolderNoiseFilter.passesDurationShield(
                durationMs = 185_000L,
                minDurationSeconds = 30,
                isMappedExternal = true,
                isAudio = true
            )
        )
        assertTrue(
            MappedFolderNoiseFilter.passesDurationShield(
                durationMs = 8_000L,
                minDurationSeconds = 30,
                isMappedExternal = false,
                isAudio = true
            )
        )
        // Aún sin indexar (durationMs == 0) no se oculta prematuramente
        assertTrue(
            MappedFolderNoiseFilter.passesDurationShield(
                durationMs = 0L,
                minDurationSeconds = 30,
                isMappedExternal = true,
                isAudio = true
            )
        )
    }

    @Test
    fun playlistOrderHelperReordersLargeListsSafely() {
        val tracks = (1..130).map { "/music/track_$it.m4a" }
        val movedDown = PlaylistOrderHelper.reorder(tracks, fromIndex = 0, toIndex = 129)
        assertEquals(130, movedDown.size)
        assertEquals("/music/track_2.m4a", movedDown.first())
        assertEquals("/music/track_1.m4a", movedDown.last())

        val movedUp = PlaylistOrderHelper.reorder(movedDown, fromIndex = 100, toIndex = 2)
        assertEquals("/music/track_102.m4a", movedUp[2])

        // Índices inválidos devuelven la lista intacta
        assertEquals(tracks, PlaylistOrderHelper.reorder(tracks, -1, 5))
        assertEquals(tracks, PlaylistOrderHelper.reorder(tracks, 5, 999))
    }

    @Test
    fun sessionSnapshotRoundTripsAndIgnoresFutureUnknownKeys() {
        val original = SessionSnapshot(
            tabName = "VAULT",
            vaultSubTabName = "PLAYLISTS",
            vaultOpenFolder = null,
            vaultOpenPlaylistId = 42L,
            queueTrackPaths = listOf("/Download/YtDw/audio/General/a.m4a", "/Music/b.mp3"),
            currentIndex = 1,
            positionMs = 94_500L,
            shuffleEnabled = true,
            repeatModeName = "ALL"
        )
        val encodedWithFutureField = original.encode() + "futureKeyV5=someNewValue\n"
        val decoded = SessionSnapshot.decode(encodedWithFutureField)

        assertNotNull(decoded)
        assertEquals("VAULT", decoded!!.tabName)
        assertEquals("PLAYLISTS", decoded.vaultSubTabName)
        assertNull(decoded.vaultOpenFolder)
        assertEquals(42L, decoded.vaultOpenPlaylistId)
        assertEquals(original.queueTrackPaths, decoded.queueTrackPaths)
        assertEquals(1, decoded.currentIndex)
        assertEquals(94_500L, decoded.positionMs)
        assertTrue(decoded.shuffleEnabled)
        assertEquals("ALL", decoded.repeatModeName)
        assertNull(SessionSnapshot.decode(""))
    }
}
