package com.mediavault.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadConfigTest {

    @Test
    fun `default config is mobile-safe with 1 worker and fast m4a audio`() {
        val cfg = DownloadConfig()
        assertEquals(MediaMode.AUDIO, cfg.mode)
        assertEquals(AudioFormat.M4A, cfg.audioFormat)
        assertFalse(cfg.audioFormat.requiresTranscode)
        assertEquals(1, cfg.workers)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects workers above mobile safety cap`() {
        DownloadConfig(workers = 5)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects zero workers`() {
        DownloadConfig(workers = 0)
    }

    @Test
    fun `mp3 marks transcode requirement while opus does not`() {
        assertTrue(AudioFormat.MP3.requiresTranscode)
        assertFalse(AudioFormat.OPUS.requiresTranscode)
    }
}
