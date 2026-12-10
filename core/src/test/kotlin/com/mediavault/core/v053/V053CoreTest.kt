package com.mediavault.core.v053

import com.mediavault.core.library.LyricsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V053CoreTest {

    @Test
    fun shiftLrcTimestampsAppliesPositiveAndNegativeOffsetsWithZeroClamp() {
        val raw = """
            [ti:Heart to Heart]
            [ar:Mac DeMarco]
            [00:01.00]First line
            [00:12.50]Second line
            [01:05.25]Third line
        """.trimIndent()

        val delayed = LyricsParser.shiftLrcTimestamps(raw, +1_500L)
        assertTrue(delayed.contains("[ti:Heart to Heart]"))
        assertTrue(delayed.contains("[ar:Mac DeMarco]"))
        assertTrue(delayed.contains("[00:02.50]First line"))
        assertTrue(delayed.contains("[00:14.00]Second line"))
        assertTrue(delayed.contains("[01:06.75]Third line"))

        val advanced = LyricsParser.shiftLrcTimestamps(raw, -2_000L)
        assertTrue(advanced.contains("[00:00.00]First line"))
        assertTrue(advanced.contains("[00:10.50]Second line"))
        assertTrue(advanced.contains("[01:03.25]Third line"))
    }

    @Test
    fun shiftLrcTimestampsHandlesMultiTimestampLinesAndZeroOffset() {
        val raw = "[00:10.00][01:00.00]Chorus\nPlain note without timestamp"
        assertEquals(raw, LyricsParser.shiftLrcTimestamps(raw, 0L))

        val shifted = LyricsParser.shiftLrcTimestamps(raw, -500L)
        assertEquals("[00:09.50][00:59.50]Chorus\nPlain note without timestamp", shifted)
    }

    @Test
    fun livePreviewFormulaMatchesPersistedShiftedTimestampsWithoutDiscontinuity() {
        val raw = """
            [00:05.00]Line A
            [00:10.00]Line B
            [00:15.00]Line C
            [00:20.00]Line D
        """.trimIndent()
        val originalLines = LyricsParser.parse(raw).syncedLines

        for (offsetMs in listOf(-2_500L, -500L, 500L, 2_500L)) {
            val savedLines = LyricsParser.parse(LyricsParser.shiftLrcTimestamps(raw, offsetMs)).syncedLines
            for (posMs in listOf(4_000L, 7_500L, 12_000L, 18_000L, 24_000L)) {
                val previewEffectivePos = (posMs - offsetMs).coerceAtLeast(0L)
                val previewIdx = LyricsParser.findActiveLineIndex(originalLines, previewEffectivePos)
                val persistedIdx = LyricsParser.findActiveLineIndex(savedLines, posMs)
                assertEquals(
                    "Mismatch for offsetMs=$offsetMs at posMs=$posMs",
                    previewIdx,
                    persistedIdx
                )
            }
        }
    }

    @Test
    fun formatLrcTimestampPadsMinutesSecondsAndCentiseconds() {
        assertEquals("[00:00.00]", LyricsParser.formatLrcTimestamp(0L))
        assertEquals("[00:00.00]", LyricsParser.formatLrcTimestamp(-500L))
        assertEquals("[00:09.05]", LyricsParser.formatLrcTimestamp(9_050L))
        assertEquals("[03:45.99]", LyricsParser.formatLrcTimestamp(225_990L))
    }
}
