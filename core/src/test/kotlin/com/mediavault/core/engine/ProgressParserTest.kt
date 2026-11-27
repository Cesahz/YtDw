package com.mediavault.core.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressParserTest {

    @Test
    fun `parses structured download progress line with playlist counters`() {
        val line = "[MV_PROG]|downloading| 42.5%| 3.2MiB/s|18|5|50|Mi Cancion | En Vivo"
        val event = ProgressParser.parse(line) as ProgressEvent.Downloading

        assertEquals(42.5f, event.percent!!, 0.01f)
        assertEquals("3.2MiB/s", event.speedLabel)
        assertEquals(18L, event.etaSeconds)
        assertEquals(5, event.playlistIndex)
        assertEquals(50, event.playlistTotal)
        assertEquals("Mi Cancion | En Vivo", event.title)
    }

    @Test
    fun `detects ffmpeg post-processing lines and ignores noise`() {
        val merge = ProgressParser.parse("[Merger] Merging formats into \"x.mp4\"")
        assertTrue(merge is ProgressEvent.PostProcessing)

        val extract = ProgressParser.parse("[ExtractAudio] Destination: song.m4a")
        assertTrue(extract is ProgressEvent.PostProcessing)

        val noise = ProgressParser.parse("[youtube] Extracting URL: https://youtu.be/abc")
        assertEquals(ProgressEvent.Ignored, noise)
    }
}
