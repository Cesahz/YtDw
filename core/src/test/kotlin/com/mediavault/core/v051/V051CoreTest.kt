package com.mediavault.core.v051

import com.mediavault.core.backup.BackupListeningEvent
import com.mediavault.core.backup.BackupLyricEntry
import com.mediavault.core.backup.BackupMappedFolder
import com.mediavault.core.backup.BackupPlaylist
import com.mediavault.core.backup.BackupPreferences
import com.mediavault.core.backup.BackupTrackMetadata
import com.mediavault.core.backup.VaultBackupCodec
import com.mediavault.core.backup.VaultBackupPayload
import com.mediavault.core.engine.CommandBuilder
import com.mediavault.core.engine.ProgressEvent
import com.mediavault.core.importer.ImportedSourceTrack
import com.mediavault.core.importer.PlaylistImportMatcher
import com.mediavault.core.library.FolderDuplicatePolicy
import com.mediavault.core.library.MetadataCleaner
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.model.MediaMode
import com.mediavault.core.player.PlayableTrack
import com.mediavault.core.player.PlaybackQueueState
import com.mediavault.core.player.RepeatMode
import com.mediavault.core.queue.DownloadQueueEngine
import com.mediavault.core.queue.DownloadStatus
import com.mediavault.core.search.SearchResult
import com.mediavault.core.stats.ListeningEventRecord
import com.mediavault.core.stats.ListeningStatsCalculator
import com.mediavault.core.storage.VaultPathPolicy
import com.mediavault.core.update.DeltaApkPatcher
import com.mediavault.core.update.DeltaPatchResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream

class V051CoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun queueEngineReleasesWaitingSlotOnCancellationAndDeduplicatesInFlight() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val firstStarted = CompletableDeferred<Unit>()
            val gate1 = CompletableDeferred<Unit>()
            val thirdStarted = CompletableDeferred<Unit>()
            val engine = DownloadQueueEngine(
                scope = scope,
                executor = { task, onProgress, _ ->
                    onProgress(
                        ProgressEvent.Downloading(
                            percent = 10f,
                            speedLabel = "1MiB/s",
                            etaSeconds = 5,
                            playlistIndex = 1,
                            playlistTotal = 1,
                            title = task.url
                        )
                    )
                    when {
                        task.url.endsWith("aaaaaaaaaa1") -> {
                            firstStarted.complete(Unit)
                            gate1.await()
                        }
                        task.url.endsWith("aaaaaaaaaa3") -> {
                            thirdStarted.complete(Unit)
                        }
                    }
                },
                maxConcurrentDownloads = 1
            )

            val config = DownloadConfig(mode = MediaMode.AUDIO)
            val createdFirst = engine.enqueue(
                listOf("https://youtube.com/watch?v=aaaaaaaaaa1"),
                config
            )
            assertEquals(1, createdFirst.size)
            withTimeout(5_000L) { firstStarted.await() }

            // Enqueue task #2 only after task #1 definitely holds the single semaphore permit
            val createdSecond = engine.enqueue(
                listOf("https://youtube.com/watch?v=aaaaaaaaaa2"),
                config
            )
            assertEquals(1, createdSecond.size)

            // Deduplicate identical in-flight URL while task #1 is actively holding the slot
            val dupes = engine.enqueue(listOf("https://youtube.com/watch?v=aaaaaaaaaa1"), config)
            assertTrue(dupes.isEmpty())

            // Cancel queued task #2 while #1 holds slot, then release #1 and enqueue #3: slot must not leak
            engine.cancel(createdSecond[0].id)
            gate1.complete(Unit)

            val createdThird = engine.enqueue(listOf("https://youtube.com/watch?v=aaaaaaaaaa3"), config)
            assertEquals(1, createdThird.size)
            withTimeout(5_000L) { thirdStarted.await() }
            assertEquals(DownloadStatus.CANCELLED, engine.tasks.value.first { it.id == createdSecond[0].id }.status)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun commandBuilderBuildOptionPairsValidatesUrlsAndLeadingHyphenTemplates() {
        val root = tempFolder.newFolder("vault").absolutePath
        val policy = VaultPathPolicy(root)

        val invalidUrlResult = runCatching {
            CommandBuilder.buildOptionPairs(
                url = "file:///etc/passwd",
                config = DownloadConfig(mode = MediaMode.AUDIO),
                paths = policy
            )
        }
        assertTrue(invalidUrlResult.isFailure)

        val pairs = CommandBuilder.buildOptionPairs(
            url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            config = DownloadConfig(mode = MediaMode.AUDIO),
            paths = policy
        )
        assertTrue(pairs.any { it.first == "-o" && it.second != null })
        assertTrue(pairs.any { it.first == "--extract-audio" && it.second == null })
    }

    @Test
    fun backupCodecRejectsMalformedJsonAndRoundTripsValidPayload() {
        assertNull(VaultBackupCodec.decode("""{"schemaVersion": 1, "appVersion": "unterminated"""))
        assertNull(VaultBackupCodec.decode("""{"schemaVersion": 1} trailing garbage"""))
        assertNull(VaultBackupCodec.decode("""{"schemaVersion": tru}"""))
        assertNull(VaultBackupCodec.decode("""{"schemaVersion": 1 "appVersion": "0.5.1"}"""))

        val payload = VaultBackupPayload(
            schemaVersion = VaultBackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAtMillis = 123_456L,
            appVersion = "0.5.1-rc.1",
            playlists = listOf(BackupPlaylist("Rock", false, "CUSTOM", listOf("/a/b.m4a"))),
            trackMetadata = listOf(BackupTrackMetadata("/a/b.m4a", "Song", "Artist", "Album", null)),
            lyrics = listOf(BackupLyricEntry("artist::song", "/a/b.m4a", "Hello", "", "MANUAL")),
            mappedFolders = listOf(BackupMappedFolder("/sdcard/Music", "Music", true, false)),
            listeningEvents = listOf(BackupListeningEvent("artist::song", "Song", "Artist", null, 200_000L, 180_000L, false, 123_456L)),
            preferences = BackupPreferences(pinnedFolders = listOf("Rock"))
        )
        val encoded = VaultBackupCodec.encode(payload)
        val decoded = VaultBackupCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals(payload.appVersion, decoded!!.appVersion)
        assertEquals(1, decoded.playlists.size)
        assertEquals("Rock", decoded.playlists.first().name)
    }

    @Test
    fun deltaApkPatcherRejectsOversizedOrOutOfBoundsCopyPatches() {
        val baseFile = tempFolder.newFile("base.apk")
        baseFile.writeBytes(ByteArray(8192) { (it % 251).toByte() })
        val baseSha = MessageDigest.getInstance("SHA-256").digest(baseFile.readBytes())
        val zeroTargetSha = ByteArray(32)

        // 1. Oversized target declared (> 512 MB)
        val oversizedPatch = tempFolder.newFile("oversized.ydelta")
        DataOutputStream(GZIPOutputStream(FileOutputStream(oversizedPatch))).use { out ->
            out.write("YTDWDLT1".toByteArray(Charsets.US_ASCII))
            out.write(baseSha)
            out.write(zeroTargetSha)
            out.writeLong(600L * 1024L * 1024L)
            out.writeByte(0)
        }
        val outApk = tempFolder.newFile("out.apk")
        val oversizedRes = DeltaApkPatcher.applyPatch(baseFile, oversizedPatch, outApk)
        assertTrue(oversizedRes is DeltaPatchResult.Failed)

        // 2. OP_COPY with out-of-bounds offset + len > base.length()
        val oobPatch = tempFolder.newFile("oob.ydelta")
        DataOutputStream(GZIPOutputStream(FileOutputStream(oobPatch))).use { out ->
            out.write("YTDWDLT1".toByteArray(Charsets.US_ASCII))
            out.write(baseSha)
            out.write(zeroTargetSha)
            out.writeLong(1024L)
            out.writeByte(1) // OP_COPY
            out.writeLong(8000L)
            out.writeInt(1024) // exceeds base length 8192
            out.writeByte(0)
        }
        val oobRes = DeltaApkPatcher.applyPatch(baseFile, oobPatch, outApk)
        assertTrue(oobRes is DeltaPatchResult.Failed)
    }

    @Test
    fun playbackQueueStateWrapsManuallyUnderRepeatOneAndPreservesExactOrder() {
        val t1 = PlayableTrack("1", "T1", "A1", "/tmp/a.m4a", isLocal = true, isVideo = false)
        val t2 = PlayableTrack("2", "T2", "A2", "/tmp/b.m4a", isLocal = true, isVideo = false)
        val restored = PlaybackQueueState.restoreExactOrder(
            tracks = listOf(t2, t1),
            orderPosition = 1,
            shuffleEnabled = true,
            repeatMode = RepeatMode.ONE
        )
        assertEquals(listOf("2", "1"), restored.orderedTracks.map { it.id })
        assertEquals("1", restored.currentTrack?.id)

        // Auto-complete repeats current track under RepeatMode.ONE
        assertEquals("1", restored.next(fromAutoComplete = true).currentTrack?.id)
        // Manual next wraps around to index 0 under RepeatMode.ONE
        assertEquals("2", restored.next(fromAutoComplete = false).currentTrack?.id)

        // Remap and remove paths
        val remapped = restored.remapLocalPaths(mapOf("/tmp/a.m4a" to "/vault/a.m4a"))
        assertEquals("/vault/a.m4a", remapped.currentTrack?.sourceUri)
        val removed = remapped.removeLocalPaths(setOf("/vault/a.m4a"))
        assertEquals(1, removed.tracks.size)
        assertEquals("2", removed.currentTrack?.id)
    }

    @Test
    fun metadataCleanerPreservesUnicodeComparisonKeysAndPreNormalizedArtists() {
        assertEquals("café niña".let { MetadataCleaner.normalizeComparisonKey("Café, Niña!") }, "cafe nina")
        assertTrue(MetadataCleaner.normalizeComparisonKey("東京 夜の街").contains("東京"))
        assertTrue(MetadataCleaner.normalizeComparisonKey("Кино Группа крови").contains("кино"))

        val preNorm = MetadataCleaner.normalizeKnownArtistSet(setOf("Mitski"))
        val cleaned = MetadataCleaner.clean(
            rawFileName = "Washing Machine Heart - Mitski (Official Audio).m4a",
            preNormalizedKnownArtists = preNorm
        )
        assertEquals("Mitski", cleaned.artist)
        assertEquals("Washing Machine Heart", cleaned.cleanTitle)
    }

    @Test
    fun playlistImportMatcherUsesWordBoundariesForUnwantedTokens() {
        val source = ImportedSourceTrack(
            index = 0,
            sourceId = "abc",
            rawTitle = "Discover",
            cleanTitle = "Discover",
            artists = "Daft Punk",
            primaryArtist = "Daft Punk",
            durationMs = 200_000L
        )
        val cleanCand = SearchResult(
            videoId = "v1",
            title = "Daft Punk - Discover (Official Audio)",
            channelName = "Daft Punk - Topic",
            durationLabel = "3:20",
            thumbnailUrl = "https://i.ytimg.com/vi/v1/hqdefault.jpg",
            url = "https://youtube.com/watch?v=v1"
        )
        val coverCand = SearchResult(
            videoId = "v2",
            title = "Daft Punk - Discover (Acoustic Cover)",
            channelName = "Random Covers",
            durationLabel = "3:20",
            thumbnailUrl = "https://i.ytimg.com/vi/v2/hqdefault.jpg",
            url = "https://youtube.com/watch?v=v2"
        )
        val cleanScore = PlaylistImportMatcher.scoreCandidate(source, cleanCand)
        val coverScore = PlaylistImportMatcher.scoreCandidate(source, coverCand)
        assertFalse(cleanScore.reason.contains("variante no pedida"))
        assertTrue(cleanScore.score >= coverScore.score + 50)
    }

    @Test
    fun folderDuplicatePolicyIgnoresYearsAndHashesLargeFiles() {
        assertFalse(FolderDuplicatePolicy.hasGeneratedCopySuffix("Song Title (2024).mp3"))
        assertTrue(FolderDuplicatePolicy.hasGeneratedCopySuffix("Song Title (2).mp3"))
        assertTrue(FolderDuplicatePolicy.hasGeneratedCopySuffix("Song Title (12).mp3"))

        val largeA = tempFolder.newFile("largeA.bin")
        val largeB = tempFolder.newFile("largeB.bin")
        val data = ByteArray(9 * 1024 * 1024) { (it % 199).toByte() }
        largeA.writeBytes(data)
        data[data.size / 2] = (data[data.size / 2].toInt() xor 0xFF).toByte()
        largeB.writeBytes(data)

        val sigA = FolderDuplicatePolicy.computeFastContentSignature(largeA)
        val sigB = FolderDuplicatePolicy.computeFastContentSignature(largeB)
        assertNotNull(sigA)
        assertNotNull(sigB)
        assertFalse(sigA == sigB)
    }

    @Test
    fun listeningStatsCalculatorUnifiesThresholdAcrossRealListenAndFilter() {
        val tooShortPlay = ListeningEventRecord(
            trackKey = "artist::song",
            title = "Long Song",
            artist = "Real Artist",
            durationMs = 210_000L,
            listenedMs = 22_000L,
            isVideo = false,
            playedAtMillis = 1_700_000_000_000L
        )
        assertFalse(ListeningStatsCalculator.qualifiesAsRealListen(22_000L, 210_000L))
        assertFalse(ListeningStatsCalculator.isMusicListenEvent(tooShortPlay))

        val validPlay = tooShortPlay.copy(listenedMs = 35_000L)
        assertTrue(ListeningStatsCalculator.qualifiesAsRealListen(35_000L, 210_000L))
        assertTrue(ListeningStatsCalculator.isMusicListenEvent(validPlay))
    }
}
