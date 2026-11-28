package com.mediavault.core.player

import kotlin.random.Random

enum class RepeatMode {
    OFF,
    ALL,
    ONE
}

data class PlayableTrack(
    val id: String,
    val title: String,
    val subtitle: String,
    val sourceUri: String,
    val isLocal: Boolean,
    val isVideo: Boolean,
    val thumbnailUrl: String? = null,
    val originalUrl: String? = null,
    val videoId: String? = null,
    val folderName: String? = null
)

/**
 * Máquina de estados pura para la cola del reproductor: soporta modo aleatorio (Fisher-Yates
 * manteniendo la pista actual al frente), repetición (OFF/ALL/ONE) y navegación anterior/siguiente.
 */
class PlaybackQueueState(
    val tracks: List<PlayableTrack> = emptyList(),
    val playOrder: List<Int> = emptyList(),
    val orderPosition: Int = -1,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF
) {
    val currentTrack: PlayableTrack?
        get() = playOrder.getOrNull(orderPosition)?.let { tracks.getOrNull(it) }

    val hasNext: Boolean
        get() = when {
            tracks.isEmpty() -> false
            repeatMode != RepeatMode.OFF -> true
            else -> orderPosition + 1 < playOrder.size
        }

    val hasPrevious: Boolean
        get() = when {
            tracks.isEmpty() -> false
            repeatMode != RepeatMode.OFF -> true
            else -> orderPosition > 0
        }

    fun toggleShuffle(random: Random = Random.Default): PlaybackQueueState {
        if (tracks.isEmpty()) return copyState(shuffleEnabled = !shuffleEnabled)
        val currentIdx = playOrder.getOrNull(orderPosition) ?: 0
        return if (!shuffleEnabled) {
            val rest = tracks.indices.filter { it != currentIdx }.shuffled(random)
            PlaybackQueueState(
                tracks = tracks,
                playOrder = listOf(currentIdx) + rest,
                orderPosition = 0,
                shuffleEnabled = true,
                repeatMode = repeatMode
            )
        } else {
            PlaybackQueueState(
                tracks = tracks,
                playOrder = tracks.indices.toList(),
                orderPosition = currentIdx,
                shuffleEnabled = false,
                repeatMode = repeatMode
            )
        }
    }

    fun cycleRepeatMode(): PlaybackQueueState {
        val nextMode = when (repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        return copyState(repeatMode = nextMode)
    }

    fun next(fromAutoComplete: Boolean = false): PlaybackQueueState {
        if (tracks.isEmpty()) return this
        if (fromAutoComplete && repeatMode == RepeatMode.ONE) return this
        val nextPos = orderPosition + 1
        return when {
            nextPos < playOrder.size -> copyState(orderPosition = nextPos)
            repeatMode == RepeatMode.ALL -> copyState(orderPosition = 0)
            else -> this
        }
    }

    fun previous(): PlaybackQueueState {
        if (tracks.isEmpty()) return this
        val prevPos = orderPosition - 1
        return when {
            prevPos >= 0 -> copyState(orderPosition = prevPos)
            repeatMode == RepeatMode.ALL -> copyState(orderPosition = playOrder.lastIndex)
            else -> this
        }
    }

    private fun copyState(
        orderPosition: Int = this.orderPosition,
        shuffleEnabled: Boolean = this.shuffleEnabled,
        repeatMode: RepeatMode = this.repeatMode
    ) = PlaybackQueueState(tracks, playOrder, orderPosition, shuffleEnabled, repeatMode)

    companion object {
        fun fromTracks(
            tracks: List<PlayableTrack>,
            startIndex: Int = 0,
            shuffle: Boolean = false,
            repeatMode: RepeatMode = RepeatMode.OFF,
            random: Random = Random.Default
        ): PlaybackQueueState {
            if (tracks.isEmpty()) return PlaybackQueueState(shuffleEnabled = shuffle, repeatMode = repeatMode)
            val safeStart = startIndex.coerceIn(0, tracks.lastIndex)
            val base = PlaybackQueueState(
                tracks = tracks,
                playOrder = tracks.indices.toList(),
                orderPosition = safeStart,
                shuffleEnabled = false,
                repeatMode = repeatMode
            )
            return if (shuffle) base.toggleShuffle(random) else base
        }
    }
}
