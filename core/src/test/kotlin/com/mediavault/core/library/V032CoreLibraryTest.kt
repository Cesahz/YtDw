package com.mediavault.core.library

import com.mediavault.core.url.UrlExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V032CoreLibraryTest {

    @Test
    fun metadataCleanerStripsNoiseExtractsArtistAndVariant() {
        val cleaned = MetadataCleaner.clean(
            rawFileName = "y2mate.com - Nirvana - Smells Like Teen Spirit (Official Music Video) [4K] [hTWKbfoikeg].mp3"
        )
        assertEquals("Smells Like Teen Spirit", cleaned.cleanTitle)
        assertEquals("Nirvana", cleaned.artist)
        assertNull(cleaned.variantTag)
        assertFalse(cleaned.isUnidentified)
        assertTrue(cleaned.changed)

        val slowed = MetadataCleaner.clean(
            rawFileName = "Tame Impala - Let It Happen (Slowed + Reverb) (Lyrics).m4a"
        )
        assertEquals("Let It Happen", slowed.cleanTitle)
        assertEquals("Tame Impala", slowed.artist)
        assertEquals("slowed + reverb", slowed.variantTag)
        assertFalse(slowed.isUnidentified)
    }

    @Test
    fun metadataCleanerRescuesRawFilenameUsingEmbeddedTags() {
        val rescued = MetadataCleaner.clean(
            rawFileName = "AUD-20240115-WA0042.mp3",
            embeddedTitle = "Creep (Acoustic)",
            embeddedArtist = "Radiohead - Topic"
        )
        assertEquals("Creep", rescued.cleanTitle)
        assertEquals("Radiohead", rescued.artist)
        assertEquals("acoustic", rescued.variantTag)
        assertFalse(rescued.isUnidentified)

        val stillRaw = MetadataCleaner.clean(
            rawFileName = "AUD-20240115-WA0042.mp3",
            embeddedTitle = null,
            embeddedArtist = null
        )
        assertTrue(stillRaw.isUnidentified)
        assertEquals("AUD-20240115-WA0042", stillRaw.cleanTitle)

        assertTrue(MetadataCleaner.isRawOrUnidentifiedName("8f91a2bc_track"))
        assertFalse(MetadataCleaner.isRawOrUnidentifiedName("Like A Stone"))
    }

    @Test
    fun semanticDuplicatePolicyGroupsSameSongAcrossBitratesAndRespectsVariants() {
        val candidates = listOf(
            SemanticCandidate(
                filePath = "/vault/audio/General/nirvana_128.mp3",
                displayName = "Nirvana - Come As You Are.mp3",
                cleanTitle = "Come As You Are",
                artist = "Nirvana",
                variantTag = null,
                durationMs = 219_000L,
                sizeBytes = 3_500_000L,
                folderName = "General",
                isAudio = true
            ),
            SemanticCandidate(
                filePath = "/vault/audio/Rock/nirvana_320.m4a",
                displayName = "Come As You Are (Official Video).m4a",
                cleanTitle = "Come As You Are",
                artist = "Nirvana",
                variantTag = null,
                durationMs = 220_500L,
                sizeBytes = 8_200_000L,
                folderName = "Rock",
                isAudio = true
            ),
            SemanticCandidate(
                filePath = "/vault/audio/Rock/nirvana_acoustic.mp3",
                displayName = "Come As You Are (Acoustic).mp3",
                cleanTitle = "Come As You Are",
                artist = "Nirvana",
                variantTag = "acoustic",
                durationMs = 220_000L,
                sizeBytes = 5_000_000L,
                folderName = "Rock",
                isAudio = true
            )
        )

        val groups = SemanticDuplicatePolicy.findSemanticDuplicates(candidates)
        assertEquals(1, groups.size)
        assertEquals(2, groups[0].items.size)
        // Recomienda primero el archivo de mayor calidad/tamaño
        assertEquals("/vault/audio/Rock/nirvana_320.m4a", groups[0].items.first().filePath)
    }

    @Test
    fun lyricsParserParsesLrcMultiTimestampAndFindsActiveLine() {
        val rawLrc = """
            [ar:Nirvana]
            [ti:Lithium]
            [00:05.00]I'm so happy
            [00:10.50][00:40.50]Yeah, yeah
            [00:20.00]I found my friends
        """.trimIndent()

        val parsed = LyricsParser.parse(rawLrc)
        assertTrue(parsed.isSynced)
        assertEquals(4, parsed.syncedLines.size)
        assertEquals(5_000L, parsed.syncedLines[0].timestampMs)
        assertEquals(10_500L, parsed.syncedLines[1].timestampMs)
        assertEquals(20_000L, parsed.syncedLines[2].timestampMs)
        assertEquals(40_500L, parsed.syncedLines[3].timestampMs)

        assertEquals(-1, LyricsParser.findActiveLineIndex(parsed.syncedLines, 2_000L))
        assertEquals(0, LyricsParser.findActiveLineIndex(parsed.syncedLines, 5_000L))
        assertEquals(1, LyricsParser.findActiveLineIndex(parsed.syncedLines, 15_000L))
        assertEquals(3, LyricsParser.findActiveLineIndex(parsed.syncedLines, 50_000L))
    }

    @Test
    fun twitchAndTikTokHelpersDetectPlatformsAndLiveChannels() {
        assertTrue(UrlExtractor.isTikTokUrl("https://vm.tiktok.com/ZM6abc123/"))
        assertTrue(UrlExtractor.isTwitchUrl("https://www.twitch.tv/ibai"))
        assertTrue(UrlExtractor.isTwitchLiveChannelUrl("https://www.twitch.tv/ibai"))
        assertFalse(UrlExtractor.isTwitchLiveChannelUrl("https://www.twitch.tv/videos/123456789"))
        assertFalse(UrlExtractor.isTwitchLiveChannelUrl("https://clips.twitch.tv/FunClipSlug"))
        assertTrue(UrlExtractor.detectTwitchNotice("https://www.twitch.tv/ibai")!!.contains("directo en vivo"))
        assertTrue(
            UrlExtractor.detectTwitchNotice(
                "https://www.twitch.tv/videos/123456789",
                "WARNING: some segments are muted due to copyright"
            )!!.contains("silenciados")
        )
    }
}
