package com.mediavault.core.engine

import com.mediavault.core.model.AudioBitrate
import com.mediavault.core.model.AudioFormat
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.model.MediaMode
import com.mediavault.core.model.VideoQuality
import com.mediavault.core.storage.VaultPathPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandBuilderTest {

    private val policy = VaultPathPolicy("/storage/emulated/0/Download/media")
    private val env = EnginePaths(
        ffmpegDir = "/data/user/0/com.mediavault.app/files/bin",
        quickJsBin = "/data/user/0/com.mediavault.app/lib/arm64/libqjs.so"
    )

    @Test
    fun `builds audio playlist command with quickjs, separate archive and temp dir`() {
        val cfg = DownloadConfig(
            mode = MediaMode.AUDIO,
            audioFormat = AudioFormat.M4A,
            audioBitrate = AudioBitrate.K192,
            customFolder = "Gym 50"
        )
        val args = CommandBuilder.build("https://youtube.com/playlist?list=PL50", cfg, policy, env)

        assertTrue(args.contains("--extract-audio"))
        assertTrue(args.contains("m4a"))
        assertTrue(args.contains("192K"))
        assertTrue(args.contains("/storage/emulated/0/Download/media/.meta/archive_audio.txt"))
        assertTrue(args.contains("temp:/storage/emulated/0/Download/media/.tmp"))
        assertTrue(args.contains("quickjs:/data/user/0/com.mediavault.app/lib/arm64/libqjs.so"))
        assertFalse(args.contains("--merge-output-format"))
        assertEquals("--", args[args.size - 2])
        assertEquals("https://youtube.com/playlist?list=PL50", args.last())
    }

    @Test
    fun `builds video 1080p command with mp4 merge and subtitles`() {
        val cfg = DownloadConfig(
            mode = MediaMode.VIDEO,
            videoQuality = VideoQuality.P1080,
            downloadSubtitles = true,
            subtitleLanguages = listOf("es", "en")
        )
        val args = CommandBuilder.build("https://youtu.be/abc123", cfg, policy, env)

        assertTrue(args.any { it.contains("height<=1080") })
        assertTrue(args.contains("--merge-output-format"))
        assertTrue(args.contains("mp4"))
        assertTrue(args.contains("--write-subs"))
        assertTrue(args.contains("es,en"))
        assertFalse(args.contains("--download-archive"))
        assertFalse(args.contains("--ignore-errors"))
        assertTrue(args.contains("--force-overwrites"))
    }

    @Test
    fun `max video quality prioritizes hardware decoded codecs over av01 with fallback`() {
        val cfg = DownloadConfig(
            mode = MediaMode.VIDEO,
            videoQuality = VideoQuality.BEST
        )
        val args = CommandBuilder.build("https://youtu.be/abc123", cfg, policy, env)
        val formatIdx = args.indexOf("-f")
        assertTrue(formatIdx >= 0 && formatIdx + 1 < args.size)
        val selector = args[formatIdx + 1]
        assertTrue(selector.startsWith("bestvideo[vcodec!^=av01]"))
        assertTrue(selector.contains("bestvideo+bestaudio/best"))
    }
}
