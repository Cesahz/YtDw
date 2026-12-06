package com.mediavault.app.player

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AudioEnhancerControllerTest {

    @Test
    fun attachesReleasesAndTracksPlaybackActiveSafely() {
        val controller = AudioEnhancerController()
        controller.attachToSession(audioSessionId = 42, preset = AudioEqualizerPreset.NORMAL)
        controller.applyPreset(AudioEqualizerPreset.VOCALS)
        controller.setPlaybackActive(false)
        controller.applyPreset(AudioEqualizerPreset.BASS_BOOST)
        controller.setPlaybackActive(true)
        controller.applyPreset(AudioEqualizerPreset.NORMAL)
        controller.release()
    }
}
