package com.mediavault.core.url

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlExtractorTest {

    @Test
    fun `extracts and deduplicates preserving order from mixed share text`() {
        val input = """
            Mira este video: https://youtu.be/dQw4w9WgXcQ.
            Tambien esta playlist (https://www.youtube.com/playlist?list=PL12345),
            y repetido https://youtu.be/dQw4w9WgXcQ;
        """.trimIndent()

        val result = UrlExtractor.extract(input)
        assertEquals(
            listOf(
                "https://youtu.be/dQw4w9WgXcQ",
                "https://www.youtube.com/playlist?list=PL12345"
            ),
            result
        )
    }

    @Test
    fun `returns empty list for blank or invalid input`() {
        assertTrue(UrlExtractor.extract(null).isEmpty())
        assertTrue(UrlExtractor.extract("   ").isEmpty())
        assertTrue(UrlExtractor.extract("ftp://example.com/file.mp4").isEmpty())
        assertTrue(UrlExtractor.extract("https://").isEmpty())
    }
}
