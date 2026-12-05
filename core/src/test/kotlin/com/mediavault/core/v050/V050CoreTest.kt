package com.mediavault.core.v050

import com.mediavault.core.importer.ImportedSourceTrack
import com.mediavault.core.importer.LocalPlaylistTrackSnapshot
import com.mediavault.core.importer.PlaylistSyncDiffer
import com.mediavault.core.player.PlayableTrack
import com.mediavault.core.stats.ListeningEventRecord
import com.mediavault.core.stats.ListeningStatsCalculator
import com.mediavault.core.stats.StatsTimeWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class V050CoreTest {

    @Test
    fun listeningStatsCalculatorEnforcesRealListenThresholdAndAggregatesAcrossYears() {
        assertEquals(30_000L, ListeningStatsCalculator.realListenThresholdMs(durationMs = 210_000L))
        assertEquals(30_000L, ListeningStatsCalculator.realListenThresholdMs(durationMs = 0L))
        assertEquals(21_000L, ListeningStatsCalculator.realListenThresholdMs(durationMs = 30_000L))
        assertEquals(Long.MAX_VALUE, ListeningStatsCalculator.realListenThresholdMs(durationMs = 12_000L))
        assertFalse(ListeningStatsCalculator.qualifiesAsRealListen(listenedMs = 8_000L, durationMs = 210_000L))
        assertFalse(ListeningStatsCalculator.qualifiesAsRealListen(listenedMs = 9_000L, durationMs = 12_000L))
        assertTrue(ListeningStatsCalculator.qualifiesAsRealListen(listenedMs = 30_000L, durationMs = 210_000L))
        assertTrue(ListeningStatsCalculator.qualifiesAsRealListen(listenedMs = 22_000L, durationMs = 30_000L))

        val zone = ZoneOffset.UTC
        val now = LocalDateTime.of(2026, 12, 4, 12, 0).toInstant(zone).toEpochMilli()
        val twoDaysAgo = LocalDateTime.of(2026, 12, 2, 18, 0).toInstant(zone).toEpochMilli()
        val twentyDaysAgo = LocalDateTime.of(2026, 11, 14, 18, 0).toInstant(zone).toEpochMilli()
        val lastYear = LocalDateTime.of(2025, 6, 10, 12, 0).toInstant(zone).toEpochMilli()

        val keyNumb = ListeningStatsCalculator.buildTrackKey("Numb", "Linkin Park")
        val keyRain = ListeningStatsCalculator.buildTrackKey("November Rain", "Guns N' Roses")

        val events = listOf(
            ListeningEventRecord(keyNumb, "Numb", "Linkin Park", null, 185_000L, 185_000L, false, twoDaysAgo),
            ListeningEventRecord(keyNumb, "Numb", "Linkin Park", null, 185_000L, 180_000L, false, twentyDaysAgo),
            ListeningEventRecord(keyRain, "November Rain", "Guns N' Roses", null, 537_000L, 420_000L, false, lastYear),
            // Ruido histórico que debe excluirse: clip corto, video meme y carpeta usada como artista
            ListeningEventRecord("clips::meme", "Gohan y su machete (00-04-00-13)", "Clips", null, 9_000L, 9_000L, false, twoDaysAgo),
            ListeningEventRecord("vid::meme2", "Gohan y su machete", "My_ Drawings • 0:24", null, 24_000L, 21_000L, true, twoDaysAgo),
            ListeningEventRecord("folder::track", "Tema Sin Tag", "MiCarpeta", null, 200_000L, 60_000L, false, twoDaysAgo)
        )

        val week = ListeningStatsCalculator.compute(
            events = events,
            window = StatsTimeWindow.WEEK,
            nowMillis = now,
            zoneId = zone,
            excludedFolderNames = setOf("MiCarpeta")
        )
        assertEquals(2, week.totalPlays)
        assertEquals(2, week.uniqueTracks)
        assertEquals(1, week.uniqueArtists)
        assertEquals(listOf("Linkin Park"), week.topArtists.map { it.artist })

        val allTime = ListeningStatsCalculator.compute(
            events = events,
            window = StatsTimeWindow.ALL_TIME,
            nowMillis = now,
            zoneId = zone,
            excludedFolderNames = setOf("MiCarpeta")
        )
        assertEquals(4, allTime.totalPlays)
        assertEquals(3, allTime.uniqueTracks)
        assertEquals(2, allTime.uniqueArtists)
        assertEquals("Numb", allTime.topTracks.first().title)
        assertEquals(2, allTime.topTracks.first().playCount)
        assertEquals("Linkin Park", allTime.topArtists.first().artist)
        assertEquals(listOf(2026, 2025), allTime.yearlyBreakdown.map { it.year })
    }

    @Test
    fun playlistSyncDifferDetectsAddedAndRemovedWithoutDeletingLocalTracks() {
        val local = listOf(
            LocalPlaylistTrackSnapshot("/vault/audio/Pl/Numb.m4a", "Numb", "Numb", "Linkin Park", null, 185_000L),
            LocalPlaylistTrackSnapshot("/vault/audio/Pl/OldSong.m4a", "Old Song", "Old Song", "Rare Artist", null, 200_000L)
        )
        val remote = listOf(
            ImportedSourceTrack(
                index = 0,
                sourceId = "id1",
                rawTitle = "Numb",
                cleanTitle = "Numb",
                artists = "Linkin Park",
                primaryArtist = "Linkin Park",
                durationMs = 185_000L
            ),
            ImportedSourceTrack(
                index = 1,
                sourceId = "id2",
                rawTitle = "In The End",
                cleanTitle = "In The End",
                artists = "Linkin Park",
                primaryArtist = "Linkin Park",
                durationMs = 216_000L
            )
        )

        val diff = PlaylistSyncDiffer.computeDiff(local, remote)
        assertEquals(1, diff.matchedLocalPaths.size)
        assertEquals("/vault/audio/Pl/Numb.m4a", diff.matchedLocalPaths.first())
        assertEquals(1, diff.newTracks.size)
        assertEquals("In The End", diff.newTracks.first().cleanTitle)
        assertEquals(1, diff.missingOnRemote.size)
        assertEquals("Old Song", diff.missingOnRemote.first().cleanTitle)
    }

    @Test
    fun playableTrackDefaultsToPersistentAndSupportsEphemeralMode() {
        val normal = PlayableTrack("1", "Song", "Artist", "/a.m4a", isLocal = true, isVideo = false)
        val ephemeral = normal.copy(isEphemeral = true)
        assertFalse(normal.isEphemeral)
        assertTrue(ephemeral.isEphemeral)
    }

    @Test
    fun backupCodecV2PreservesListeningEventsAndCloudSyncMergerUnionsNonDestructively() {
        val local = com.mediavault.core.backup.VaultBackupPayload(
            exportedAtMillis = 2_000L,
            appVersion = "0.5.0",
            playlists = listOf(
                com.mediavault.core.backup.BackupPlaylist(
                    name = "Rock",
                    isFavorites = false,
                    sortMode = "CUSTOM",
                    trackPaths = listOf("/vault/audio/Rock/a.m4a"),
                    sourceUrl = "https://open.spotify.com/playlist/abc",
                    lastSyncedAtMillis = 2_000L
                )
            ),
            lyrics = listOf(
                com.mediavault.core.backup.BackupLyricEntry("k1", "/a.m4a", "plain", "", "MANUAL")
            ),
            listeningEvents = listOf(
                com.mediavault.core.backup.BackupListeningEvent("lp::numb", "Numb", "Linkin Park", null, 185_000L, 185_000L, false, 1_000L),
                com.mediavault.core.backup.BackupListeningEvent("lp::numb", "Numb", "Linkin Park", null, 185_000L, 185_000L, false, 2_000L)
            ),
            preferences = com.mediavault.core.backup.BackupPreferences(pinnedFolders = listOf("Rock"))
        )

        val remote = com.mediavault.core.backup.VaultBackupPayload(
            exportedAtMillis = 1_500L,
            appVersion = "0.5.0",
            playlists = listOf(
                com.mediavault.core.backup.BackupPlaylist(
                    name = "Rock",
                    isFavorites = false,
                    sortMode = "CUSTOM",
                    trackPaths = listOf("/vault/audio/Rock/b.m4a")
                ),
                com.mediavault.core.backup.BackupPlaylist(
                    name = "Gym",
                    isFavorites = false,
                    sortMode = "CUSTOM",
                    trackPaths = listOf("/vault/audio/Gym/c.m4a")
                )
            ),
            lyrics = listOf(
                com.mediavault.core.backup.BackupLyricEntry("k1", "/a.m4a", "plain", "[00:01.00] synced", "LOCAL_LRC")
            ),
            listeningEvents = listOf(
                com.mediavault.core.backup.BackupListeningEvent("lp::numb", "Numb", "Linkin Park", null, 185_000L, 185_000L, false, 1_000L),
                com.mediavault.core.backup.BackupListeningEvent("gnr::rain", "November Rain", "Guns N' Roses", null, 537_000L, 420_000L, false, 1_500L)
            ),
            preferences = com.mediavault.core.backup.BackupPreferences(pinnedFolders = listOf("Gym"))
        )

        val encoded = com.mediavault.core.backup.VaultBackupCodec.encode(local)
        val decoded = com.mediavault.core.backup.VaultBackupCodec.decode(encoded)
        assertEquals(local, decoded)

        val merged = com.mediavault.core.backup.CloudSyncMerger.merge(local, remote)
        assertEquals(2, merged.playlists.size)
        assertEquals(listOf("/vault/audio/Rock/a.m4a", "/vault/audio/Rock/b.m4a"), merged.playlists.first { it.name == "Rock" }.trackPaths)
        assertEquals("https://open.spotify.com/playlist/abc", merged.playlists.first { it.name == "Rock" }.sourceUrl)
        // Prefers synced LRC over plain lyrics
        assertEquals("[00:01.00] synced", merged.lyrics.first().syncedLrc)
        // Deduplicates shared event at 1_000L while preserving unique events from both phones
        assertEquals(3, merged.listeningEvents.size)
        assertEquals(listOf("Rock", "Gym"), merged.preferences.pinnedFolders)
    }
}
