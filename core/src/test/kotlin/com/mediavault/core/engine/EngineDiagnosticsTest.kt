package com.mediavault.core.engine

import com.mediavault.core.url.UrlExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class EngineDiagnosticsTest {

    @Test
    fun `extracts real ERROR line skipping yt-dlp outdated WARNING lines`() {
        val raw = """
            WARNING: Your yt-dlp version (2025.11.12) is older than 90 days!
            It is strongly recommended to always use the latest version.
            Run "yt-dlp --update" or "yt-dlp -U" to update.
            ERROR: [youtube] fregObNcHC8: Sign in to confirm you're not a bot
        """.trimIndent()

        val summary = EngineDiagnostics.summarizeError(raw)
        assertEquals("[youtube] fregObNcHC8: Sign in to confirm you're not a bot", summary)
    }

    @Test
    fun `detects outdated yt-dlp version dates`() {
        val today = LocalDate.of(2026, 11, 28)
        assertTrue(EngineDiagnostics.isVersionOutdated("2025.11.12", referenceDate = today))
        assertFalse(EngineDiagnostics.isVersionOutdated("2026.11.10", referenceDate = today))
        assertTrue(EngineDiagnostics.isVersionOutdated(null, referenceDate = today))
    }

    @Test
    fun `extracts youtube video id and thumbnail url across common formats`() {
        assertEquals("fregObNcHC8", UrlExtractor.extractYouTubeVideoId("https://youtu.be/fregObNcHC8?si=GBZ_TDwXjx-h9FAp"))
        assertEquals("dQw4w9WgXcQ", UrlExtractor.extractYouTubeVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL123"))
        assertEquals("abc123XYZ_9", UrlExtractor.extractYouTubeVideoId("https://music.youtube.com/watch?v=abc123XYZ_9"))
        assertEquals("abc123XYZ_9", UrlExtractor.extractYouTubeVideoId("https://youtube.com/shorts/abc123XYZ_9"))
        assertNull(UrlExtractor.extractYouTubeVideoId("https://example.com/video.mp4"))
        assertEquals(
            "https://i.ytimg.com/vi/fregObNcHC8/hqdefault.jpg",
            UrlExtractor.youTubeThumbnailUrl("https://youtu.be/fregObNcHC8?si=GBZ")
        )
    }
}
