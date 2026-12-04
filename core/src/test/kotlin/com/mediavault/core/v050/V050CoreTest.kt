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
        assertFalse(ListeningStatsCalculator.qualifiesAsRealListen(listenedMs = 8_000L, durationMs = 210_000L))
        assertTrue(ListeningStatsCalculator.qualifiesAsRealListen(listenedMs = 30_000L, durationMs = 210_000L))
        assertTrue(ListeningStatsCalculator.qualifiesAsRealListen(listenedMs = 16_000L, durationMs = 30_000L))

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
            ListeningEventRecord(keyRain, "November Rain", "Guns N' Roses", null, 537_000L, 420_000L, false, lastYear)
        )

        val week = ListeningStatsCalculator.compute(events, StatsTimeWindow.WEEK, nowMillis = now, zoneId = zone)
        assertEquals(1, week.totalPlays)
        assertEquals(1, week.uniqueTracks)

        val allTime = ListeningStatsCalculator.compute(events, StatsTimeWindow.ALL_TIME, nowMillis = now, zoneId = zone)
        assertEquals(3, allTime.totalPlays)
        assertEquals(2, allTime.uniqueTracks)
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
}
