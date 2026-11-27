package com.mediavault.core.storage

import com.mediavault.core.model.MediaMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VaultPathPolicyTest {

    private val policy = VaultPathPolicy("/storage/emulated/0/Download/media")

    @Test
    fun `separates audio and video roots and download archives`() {
        assertEquals(
            "/storage/emulated/0/Download/media/audio",
            policy.mediaRoot(MediaMode.AUDIO)
        )
        assertEquals(
            "/storage/emulated/0/Download/media/video",
            policy.mediaRoot(MediaMode.VIDEO)
        )
        assertEquals(
            "/storage/emulated/0/Download/media/.meta/archive_audio.txt",
            policy.archiveFile(MediaMode.AUDIO)
        )
        assertEquals(
            "/storage/emulated/0/Download/media/.meta/archive_video.txt",
            policy.archiveFile(MediaMode.VIDEO)
        )
    }

    @Test
    fun `sanitizes illegal characters and blocks path traversal`() {
        assertEquals("Gym 2026 Rock", VaultPathPolicy.sanitizeFolderName("  Gym:2026/Rock*?  "))
        assertEquals("mi_lista", VaultPathPolicy.sanitizeFolderName("../../mi_lista"))
        assertNull(VaultPathPolicy.sanitizeFolderName("...///:::"))
    }

    @Test
    fun `builds yt-dlp template with custom folder or automatic playlist fallback`() {
        val autoTemplate = policy.buildOutputTemplate(MediaMode.AUDIO, customFolder = null)
        assertEquals(
            "/storage/emulated/0/Download/media/audio/%(playlist_title|sueltos)s/%(playlist_index&{:02d} - |)s%(title)s.%(ext)s",
            autoTemplate
        )

        val customTemplate = policy.buildOutputTemplate(MediaMode.AUDIO, customFolder = "Entrenamiento 2026")
        assertEquals(
            "/storage/emulated/0/Download/media/audio/Entrenamiento 2026/%(playlist_index&{:02d} - |)s%(title)s.%(ext)s",
            customTemplate
        )
    }

    @Test
    fun `generates clean m3u8 playlist content`() {
        val m3u8 = PlaylistM3u8Builder.build(
            listOf("01 - Track Uno.m4a", "  ", "#ignored", "02 - Track Dos.m4a")
        )
        val lines = m3u8.trim().lines()
        assertEquals(listOf("#EXTM3U", "01 - Track Uno.m4a", "02 - Track Dos.m4a"), lines)
    }
}
