package com.mediavault.core.v040

import com.mediavault.core.backup.BackupLyricEntry
import com.mediavault.core.backup.BackupMappedFolder
import com.mediavault.core.backup.BackupPlaylist
import com.mediavault.core.backup.BackupPreferences
import com.mediavault.core.backup.BackupTrackMetadata
import com.mediavault.core.backup.VaultBackupCodec
import com.mediavault.core.backup.VaultBackupPayload
import com.mediavault.core.importer.ImportMatchConfidence
import com.mediavault.core.importer.ImportedSourceTrack
import com.mediavault.core.importer.PlaylistImportMatcher
import com.mediavault.core.importer.SpotifyEntityKind
import com.mediavault.core.importer.VaultMatchIndexItem
import com.mediavault.core.importer.VersionIteratorMode
import com.mediavault.core.library.MetadataCleaner
import com.mediavault.core.search.SearchResult
import com.mediavault.core.url.UrlExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V040CoreTest {

    @Test
    fun metadataCleanerV2RemovesExtraParenthesesAndFixesInvertedArtistOrOst() {
        // Paréntesis comunes que antes sobrevivían
        val albumVer = MetadataCleaner.clean("Audioslave - Like A Stone (Album Version).mp3")
        assertEquals("Like A Stone", albumVer.cleanTitle)
        assertEquals("Audioslave", albumVer.artist)

        val spanishSub = MetadataCleaner.clean("Soda Stereo - De Música Ligera (Videoclip Oficial) (Sub Español 2024).m4a")
        assertEquals("De Música Ligera", spanishSub.cleanTitle)
        assertEquals("Soda Stereo", spanishSub.artist)

        // Formato "Título by Artista"
        val byFormat = MetadataCleaner.clean("Nuclear by Mike Oldfield.mp3")
        assertEquals("Nuclear", byFormat.cleanTitle)
        assertEquals("Mike Oldfield", byFormat.artist)

        // Orden invertido "Título - Artista" detectado con artistas conocidos
        val inverted = MetadataCleaner.clean(
            rawFileName = "The Man Who Sold The World - Nirvana.mp3",
            knownArtists = setOf("Nirvana", "Audioslave")
        )
        assertEquals("The Man Who Sold The World", inverted.cleanTitle)
        assertEquals("Nirvana", inverted.artist)

        // Juego / OST no debe ponerse como artista
        val ost = MetadataCleaner.clean("Metal Gear Solid V - Here's To You.mp3")
        assertEquals("Here's To You", ost.cleanTitle)
        assertNull(ost.artist)
    }

    @Test
    fun spotifyUrlParserAndPlatformLabelWorkForPlaylistsAlbumsTracksAndIntl() {
        val pl = PlaylistImportMatcher.parseSpotifyUrl("https://open.spotify.com/intl-es/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc123")
        assertNotNull(pl)
        assertEquals(SpotifyEntityKind.PLAYLIST, pl!!.kind)
        assertEquals("37i9dQZF1DXcBWIGoYBM5M", pl.id)
        assertEquals("https://open.spotify.com/embed/playlist/37i9dQZF1DXcBWIGoYBM5M", pl.embedUrl)

        assertTrue(UrlExtractor.isSpotifyUrl("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertTrue(UrlExtractor.isSpotifyUrl("https://spotify.link/abc123"))
        assertTrue(PlaylistImportMatcher.isSpotifyShortLink("https://spotify.link/abc123"))
    }

    @Test
    fun offlineVaultMatcherReusesExistingSongAndRespectsVariants() {
        val srcStandard = ImportedSourceTrack(
            index = 0,
            sourceId = "t1",
            rawTitle = "Smells Like Teen Spirit",
            cleanTitle = "Smells Like Teen Spirit",
            artists = "Nirvana",
            primaryArtist = "Nirvana",
            durationMs = 301_000L,
            variantTag = null
        )
        val srcSlowed = srcStandard.copy(variantTag = "slowed")

        val vault = listOf(
            VaultMatchIndexItem(
                filePath = "/vault/audio/Rock/nirvana.m4a",
                displayTitle = "Smells Like Teen Spirit",
                cleanTitle = "Smells Like Teen Spirit",
                artist = "Nirvana",
                variantTag = null,
                durationMs = 303_000L
            )
        )

        assertNotNull(PlaylistImportMatcher.matchInOfflineVault(srcStandard, vault))
        assertNull(PlaylistImportMatcher.matchInOfflineVault(srcSlowed, vault))
    }

    @Test
    fun candidateScoringRespectsOfficialVsVariantAndVersionIteratorQueries() {
        val srcStandard = ImportedSourceTrack(
            index = 0,
            sourceId = "t1",
            rawTitle = "Let It Happen",
            cleanTitle = "Let It Happen",
            artists = "Tame Impala",
            primaryArtist = "Tame Impala",
            durationMs = 467_000L,
            variantTag = null
        )
        val candidates = listOf(
            SearchResult("v1", "Tame Impala - Let It Happen (Slowed + Reverb)", "Slowed Club", "9:00", "", "https://youtu.be/v1"),
            SearchResult("v2", "Let It Happen (Official Audio)", "Tame Impala - Topic", "7:48", "", "https://youtu.be/v2")
        )
        val res = PlaylistImportMatcher.rankCandidates(srcStandard, candidates)
        assertEquals(ImportMatchConfidence.EXACT, res.confidence)
        assertEquals("v2", res.bestCandidate?.candidate?.videoId)

        // Si el origen SÍ pide slowed, debe preferir la versión slowed
        val srcSlowed = srcStandard.copy(variantTag = "slowed", durationMs = 538_000L)
        val resSlowed = PlaylistImportMatcher.rankCandidates(srcSlowed, candidates)
        assertEquals("v1", resSlowed.bestCandidate?.candidate?.videoId)

        assertTrue(PlaylistImportMatcher.buildSearchQuery(srcStandard, VersionIteratorMode.COVER).contains("cover"))
        assertTrue(PlaylistImportMatcher.buildSearchQuery(srcStandard, VersionIteratorMode.ACOUSTIC).contains("acoustic"))
    }

    @Test
    fun vaultBackupCodecRoundTripPreservesAllSectionsAndUnicode() {
        val original = VaultBackupPayload(
            exportedAtMillis = 1_796_000_000_000L,
            appVersion = "0.4.0",
            playlists = listOf(
                BackupPlaylist("Favoritas", isFavorites = true, sortMode = "CUSTOM", trackPaths = listOf("/a/1.m4a", "/a/2.mp3")),
                BackupPlaylist("Rock \"90s\"\nLive", isFavorites = false, sortMode = "CUSTOM", trackPaths = listOf("/a/3.m4a"))
            ),
            trackMetadata = listOf(
                BackupTrackMetadata("/a/1.m4a", "Música Ligera", "Soda Stereo", "Canción Animal", "live")
            ),
            lyrics = listOf(
                BackupLyricEntry("soda stereo::musica ligera", "/a/1.m4a", "Ella durmió\nal calor", "[00:10.00]Ella durmió", "LOCAL_LRC")
            ),
            mappedFolders = listOf(
                BackupMappedFolder("/storage/emulated/0/Music/Rock", "Rock", includeAudio = true, includeVideo = false)
            ),
            preferences = BackupPreferences(
                themeMode = "OLED_DARK",
                accentColorArgb = 0xFFA855F7.toInt(),
                backgroundStyle = "AURORA",
                useOriginalCoverAspect = true,
                minMappedAudioDurationSec = 45,
                excludeNoisyFolders = true,
                audioFormat = "OPUS",
                audioBitrateKbps = 256,
                pinnedFolders = listOf("Rock", "Cezah 2026")
            )
        )

        val encoded = VaultBackupCodec.encode(original)
        val decoded = VaultBackupCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals(original, decoded)
    }

    @Test
    fun commandBuilderAppliesOptionalAddonsAndSupportsFourWorkers() {
        val cfg = com.mediavault.core.model.DownloadConfig(
            workers = 4,
            enableSponsorBlock = true,
            enableAudioNormalization = true
        )
        assertEquals(4, cfg.workers)
        val args = com.mediavault.core.engine.CommandBuilder.build(
            url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            config = cfg,
            paths = com.mediavault.core.storage.VaultPathPolicy("/vault")
        )
        assertTrue(args.contains("--sponsorblock-remove"))
        // loudnorm no se inyecta en --postprocessor-args para no chocar con -c copy en FFmpeg 7
        assertFalse(args.contains("--postprocessor-args"))
        // Usa --paths home: + -P temp: con plantilla relativa en -o para que yt-dlp respete tempDir
        assertTrue(args.contains("--paths"))
        assertTrue(args.contains("home:/vault/audio"))
        val oIdx = args.indexOf("-o")
        assertTrue(oIdx >= 0 && !args[oIdx + 1].startsWith("/"))

        val normArgs = com.mediavault.core.engine.CommandBuilder.buildAudioNormalizationArgs(
            ffmpegBinPath = "/lib/libffmpeg.so",
            inputPath = "/vault/audio/General/song.m4a",
            outputPath = "/cache/norm.m4a",
            extension = "m4a",
            bitrateKbps = 192
        )
        assertTrue(normArgs.contains("-af"))
        assertTrue(normArgs.any { it.contains("loudnorm=I=-14") })
        assertTrue(normArgs.contains("-map_metadata"))
        assertTrue(normArgs.contains("aac"))
    }

    @Test
    fun engineDiagnosticsMapsPlatformAndTransientNetworkErrors() {
        val drmErr = "ERROR: [DRM] The requested site is known to use DRM protection."
        assertTrue(com.mediavault.core.engine.EngineDiagnostics.summarizeError(drmErr).contains("DRM"))

        val igErr = "ERROR: [Instagram] Dc0Kdj3Rvc7: The webpage request was redirected to the login page."
        assertTrue(com.mediavault.core.engine.EngineDiagnostics.summarizeError(igErr).contains("Instagram"))

        val dnsErr = "WARNING: [youtube] [Errno 7] No address associated with hostname."
        assertTrue(com.mediavault.core.engine.EngineDiagnostics.isTransientNetworkError(dnsErr))
        assertFalse(com.mediavault.core.engine.EngineDiagnostics.isYouTubeBotOrRateLimitError(dnsErr))
        assertTrue(com.mediavault.core.engine.EngineDiagnostics.summarizeError(dnsErr).contains("DNS"))

        val rateErr = "WARNING: [youtube] HTTP Error 429: Too Many Requests"
        assertTrue(com.mediavault.core.engine.EngineDiagnostics.isYouTubeBotOrRateLimitError(rateErr))
        assertTrue(com.mediavault.core.engine.EngineDiagnostics.summarizeError(rateErr).contains("429"))
    }

    @Test
    fun playlistCsvParserParsesExportifyAndTxtBeyond100TracksAndRejectsNonPlaylistCsv() {
        val exportifyCsv = buildString {
            appendLine("Track URI,Track Name,Artist Name(s),Album Name,Duration (ms)")
            appendLine("spotify:track:4uLU6hMCjMI75M1A2tKUQC,\"Never Gonna Give You Up, Remastered\",Rick Astley,Whenever You Need Somebody,213573")
            appendLine("spotify:track:60a0Rd6pjrkxjPbaKzXjfq,In the End,\"Linkin Park;Mike Shinoda\",Hybrid Theory,216880")
            for (i in 3..135) {
                appendLine(",Canción $i,Artista $i,Álbum $i,180000")
            }
        }

        assertTrue(com.mediavault.core.importer.PlaylistCsvParser.looksLikePlaylistCsv(exportifyCsv))
        assertFalse(com.mediavault.core.importer.PlaylistCsvParser.looksLikePlaylistCsv("Date,Description,Amount,Balance\n2026-01-01,Coffee,-5.00,100.00"))

        val parsed = com.mediavault.core.importer.PlaylistCsvParser.parse(exportifyCsv, "Cesah_2k23.csv").getOrThrow()
        assertEquals("Cesah 2k23", parsed.title)
        assertEquals(135, parsed.tracks.size)
        assertEquals("4uLU6hMCjMI75M1A2tKUQC", parsed.tracks[0].sourceId)
        assertTrue(com.mediavault.core.importer.PlaylistCsvParser.isValidSpotifyTrackId(parsed.tracks[0].sourceId))
        assertEquals("Linkin Park, Mike Shinoda", parsed.tracks[1].artists)
        assertEquals(216880L, parsed.tracks[1].durationMs)
        assertEquals(null, parsed.tracks[0].coverUrl)

        val txt = """
            # mi lista
            Zoé - Labios Rotos
            Guns N' Roses - November Rain
        """.trimIndent()
        val parsedTxt = com.mediavault.core.importer.PlaylistCsvParser.parse(txt, "favoritas.txt").getOrThrow()
        assertEquals(2, parsedTxt.tracks.size)
        assertEquals("Zoé", parsedTxt.tracks[0].primaryArtist)
        assertEquals("Labios Rotos", parsedTxt.tracks[0].cleanTitle)
    }
}
