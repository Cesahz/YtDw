package com.mediavault.app.player

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mediavault.app.data.ConfigRepository
import com.mediavault.core.library.SessionSnapshot
import com.mediavault.core.player.PlayableTrack
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaybackBatteryPolicyTest {

    @Test
    fun offloadPolicyAllowsOnlyLocalAudioWithFlatEqNormalSpeedAndNoCrossfade() {
        val localAudio = PlayableTrack("1", "Song", "Artist", "/music/song.m4a", isLocal = true, isVideo = false)
        val localVideo = PlayableTrack("2", "Clip", "Artist", "/video/clip.mp4", isLocal = true, isVideo = true)
        val remoteAudio = PlayableTrack("3", "Stream", "YT", "https://example.com/a", isLocal = false, isVideo = false)

        assertTrue(YtDwPlayerController.shouldEnableAudioOffload(localAudio, AudioEqualizerPreset.NORMAL, 1.0f, 0))
        assertFalse(YtDwPlayerController.shouldEnableAudioOffload(null, AudioEqualizerPreset.NORMAL, 1.0f, 0))
        assertFalse(YtDwPlayerController.shouldEnableAudioOffload(localVideo, AudioEqualizerPreset.NORMAL, 1.0f, 0))
        assertFalse(YtDwPlayerController.shouldEnableAudioOffload(remoteAudio, AudioEqualizerPreset.NORMAL, 1.0f, 0))
        assertFalse(YtDwPlayerController.shouldEnableAudioOffload(localAudio, AudioEqualizerPreset.BASS_BOOST, 1.0f, 0))
        assertFalse(YtDwPlayerController.shouldEnableAudioOffload(localAudio, AudioEqualizerPreset.NORMAL, 1.25f, 0))
        assertFalse(YtDwPlayerController.shouldEnableAudioOffload(localAudio, AudioEqualizerPreset.NORMAL, 1.0f, 3))
    }

    @Test
    fun configRepositoryPersistsAndCapsSessionSnapshotInIsolatedStore() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = ConfigRepository(context)
        val oversizedQueue = (1..320).map { "/vault/track_$it.m4a" }
        val snapshot = SessionSnapshot(
            tabName = "VAULT",
            vaultSubTabName = "FOLDERS",
            vaultOpenFolder = "Rock",
            currentIndex = 12,
            positionMs = 45_000L,
            shuffleEnabled = true,
            repeatModeName = "ALL",
            queueTrackPaths = oversizedQueue
        )

        repo.saveSessionSnapshot(snapshot)
        val restored = repo.loadSessionSnapshotOnce()
        assertNotNull(restored)
        assertEquals("VAULT", restored!!.tabName)
        assertEquals(SessionSnapshot.MAX_PERSISTED_QUEUE_ITEMS, restored.queueTrackPaths.size)
        assertEquals(12, restored.currentIndex)
        assertTrue(restored.shuffleEnabled)
    }

    @Test
    fun equalizerCurvesUseSafeHeadroomWithDistinctSubtractiveContrast() {
        val controller = AudioEnhancerController()
        val bandsHz = listOf(60, 230, 910, 3_600, 14_000)

        for (preset in AudioEqualizerPreset.entries) {
            val gains = bandsHz.map { controller.targetGainMillibels(preset, it) }
            assertTrue("Preset $preset should stay <= +450 mB to avoid clipping", gains.all { it <= 450 })
            if (preset == AudioEqualizerPreset.NORMAL) {
                assertTrue(gains.all { it == 0 })
            } else {
                val spread = (gains.maxOrNull() ?: 0) - (gains.minOrNull() ?: 0)
                assertTrue("Preset $preset should provide audible tonal contrast (spread=$spread)", spread >= 450)
            }
        }
    }
}
