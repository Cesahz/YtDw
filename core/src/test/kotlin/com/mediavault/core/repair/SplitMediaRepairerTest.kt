package com.mediavault.core.repair

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SplitMediaRepairerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `merges orphan video and audio pair and deletes split sources`() {
        val sub = tempFolder.newFolder("PlaylistA")
        val vid = File(sub, "01 - Video.f137.mp4").apply { writeText("vdata") }
        val aud = File(sub, "01 - Video.f140.m4a").apply { writeText("adata") }

        val repairer = SplitMediaRepairer { _, _, out ->
            out.writeText("merged-mp4")
            null
        }

        val summary = repairer.repair(tempFolder.root)
        assertEquals(1, summary.mergedCount)
        assertEquals(0, summary.errorCount)
        assertTrue(File(sub, "01 - Video.mp4").isFile)
        assertFalse(vid.exists())
        assertFalse(aud.exists())
    }

    @Test
    fun `preserves split files if muxer fails`() {
        val sub = tempFolder.newFolder("PlaylistB")
        val vid = File(sub, "02 - Clip.f248.webm").apply { writeText("vdata") }
        val aud = File(sub, "02 - Clip.f251.opus").apply { writeText("adata") }

        val repairer = SplitMediaRepairer { _, _, _ -> "ffmpeg error" }
        val summary = repairer.repair(tempFolder.root)

        assertEquals(0, summary.mergedCount)
        assertEquals(1, summary.errorCount)
        assertTrue(vid.exists())
        assertTrue(aud.exists())
        assertFalse(File(sub, "02 - Clip.mp4").exists())
    }
}
