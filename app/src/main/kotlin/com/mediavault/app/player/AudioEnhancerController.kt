package com.mediavault.app.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer

enum class AudioEqualizerPreset(
    val label: String,
    val subtitle: String
) {
    NORMAL("Normal", "Respuesta plana sin procesamiento"),
    BASS_BOOST("Graves profundos", "Subgraves cálidos con pegada controlada"),
    VOCALS("Voces claras", "Presencia vocal y diálogos nítidos"),
    ACOUSTIC("Acústico", "Calidez natural y agudos suaves"),
    ELECTRONIC("Electrónica", "Curva en V con graves y brillo marcados"),
    DYNAMIC("Dinámico", "Realce equilibrado de presencia y detalle")
}

/**
 * Controlador ligero de ecualización nativa de Android (`Equalizer` + `BassBoost`) acoplado
 * directamente al `audioSessionId` de `ExoPlayer`. Degrada silenciosamente en dispositivos o
 * entornos donde AudioEffect no está disponible.
 */
class AudioEnhancerController {

    private var boundSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var currentPreset: AudioEqualizerPreset = AudioEqualizerPreset.NORMAL
    private var playbackActive: Boolean = true

    fun attachToSession(audioSessionId: Int, preset: AudioEqualizerPreset = currentPreset) {
        currentPreset = preset
        if (audioSessionId <= 0) return
        if (boundSessionId != audioSessionId) {
            release()
            boundSessionId = audioSessionId
        }
        applyPreset(preset)
    }

    fun applyPreset(preset: AudioEqualizerPreset) {
        currentPreset = preset
        if (boundSessionId <= 0) return

        if (preset == AudioEqualizerPreset.NORMAL) {
            // Liberar instancias DSP nativas para que Android use la ruta de audio de bajo consumo
            runCatching { equalizer?.enabled = false }
            runCatching { bassBoost?.enabled = false }
            runCatching { equalizer?.release() }
            runCatching { bassBoost?.release() }
            equalizer = null
            bassBoost = null
            return
        }

        val strength: Short = bassStrengthForPreset(preset)
        ensureEffectsCreated(boundSessionId, needsBassBoost = strength > 0)
        val eq = equalizer
        if (eq != null) {
            runCatching {
                val bands = eq.numberOfBands.toInt()
                val range = eq.bandLevelRange
                val minLevel = range[0].toInt()
                val maxLevel = range[1].toInt()
                for (bandIdx in 0 until bands) {
                    val centerHz = eq.getCenterFreq(bandIdx.toShort()) / 1000 // milliHz -> Hz
                    val gainMb = targetGainMillibels(preset, centerHz).coerceIn(minLevel, maxLevel)
                    eq.setBandLevel(bandIdx.toShort(), gainMb.toShort())
                }
                eq.enabled = playbackActive
            }
        }

        if (strength > 0) {
            val bass = bassBoost
            if (bass != null) {
                runCatching {
                    if (bass.strengthSupported) {
                        bass.setStrength(strength)
                        bass.enabled = playbackActive
                    } else {
                        bass.enabled = false
                    }
                }
            }
        } else {
            runCatching { bassBoost?.enabled = false }
            runCatching { bassBoost?.release() }
            bassBoost = null
        }
    }

    fun setPlaybackActive(active: Boolean) {
        playbackActive = active
        if (currentPreset == AudioEqualizerPreset.NORMAL || boundSessionId <= 0) return
        runCatching { equalizer?.enabled = active }
        val bass = bassBoost
        if (bass != null) {
            runCatching {
                bass.enabled = active && bassStrengthForPreset(currentPreset) > 0 && bass.strengthSupported
            }
        }
    }

    fun release() {
        runCatching { equalizer?.enabled = false }
        runCatching { bassBoost?.enabled = false }
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        boundSessionId = 0
    }

    private fun bassStrengthForPreset(preset: AudioEqualizerPreset): Short = when (preset) {
        AudioEqualizerPreset.BASS_BOOST -> 380
        AudioEqualizerPreset.ELECTRONIC -> 260
        AudioEqualizerPreset.DYNAMIC -> 180
        else -> 0
    }

    private fun ensureEffectsCreated(sessionId: Int, needsBassBoost: Boolean) {
        if (equalizer == null) {
            equalizer = runCatching { Equalizer(0, sessionId) }.getOrNull()
        }
        if (needsBassBoost && bassBoost == null) {
            bassBoost = runCatching { BassBoost(0, sessionId) }.getOrNull()
        }
    }

    private fun targetGainMillibels(preset: AudioEqualizerPreset, centerHz: Int): Int {
        return when (preset) {
            AudioEqualizerPreset.NORMAL -> 0
            AudioEqualizerPreset.BASS_BOOST -> when {
                centerHz < 120 -> 500
                centerHz < 350 -> 350
                centerHz < 1_200 -> 50
                centerHz < 4_500 -> 100
                else -> 180
            }
            AudioEqualizerPreset.VOCALS -> when {
                centerHz < 120 -> -180
                centerHz < 350 -> -80
                centerHz < 1_500 -> 320
                centerHz < 4_500 -> 280
                else -> 120
            }
            AudioEqualizerPreset.ACOUSTIC -> when {
                centerHz < 120 -> 220
                centerHz < 350 -> 140
                centerHz < 1_500 -> 120
                centerHz < 4_500 -> 220
                else -> 260
            }
            AudioEqualizerPreset.ELECTRONIC -> when {
                centerHz < 120 -> 450
                centerHz < 350 -> 260
                centerHz < 1_500 -> -140
                centerHz < 4_500 -> 240
                else -> 400
            }
            AudioEqualizerPreset.DYNAMIC -> when {
                centerHz < 120 -> 280
                centerHz < 350 -> 150
                centerHz < 1_500 -> 180
                centerHz < 4_500 -> 260
                else -> 300
            }
        }
    }
}
