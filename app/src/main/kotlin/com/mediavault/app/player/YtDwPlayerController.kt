package com.mediavault.app.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.mediavault.app.data.LocalCoverArtStore
import com.mediavault.app.engine.AndroidEngineBridge
import com.mediavault.app.search.YouTubeSearchRepository
import com.mediavault.core.player.PlayableTrack
import com.mediavault.core.player.PlaybackQueueState
import com.mediavault.core.player.RepeatMode
import com.mediavault.core.search.SearchResult
import com.mediavault.core.stream.ResolvedMediaStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class PlayerUiState(
    val queueState: PlaybackQueueState = PlaybackQueueState(),
    val currentTrack: PlayableTrack? = null,
    val resolvedStream: ResolvedMediaStream? = null,
    val selectedVideoHeight: Int = 720,
    val availableVideoQualities: List<Int> = emptyList(),
    val relatedVideos: List<SearchResult> = emptyList(),
    val isLoadingRelated: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isResolvingStream: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isExpanded: Boolean = false,
    val isFullscreenVideo: Boolean = false,
    val errorMessage: String? = null
) {
    val hasActiveTrack: Boolean get() = currentTrack != null
}

/**
 * Controlador unificado del reproductor nativo de YtDw (offline Bóveda + streaming HD en línea).
 * Utiliza InnerTube directo (`ANDROID`/`IOS`) + `MergingMediaSource` en ExoPlayer para
 * reproducción instantánea en H.264 HD y cambio inmediato entre Video, Solo Audio y calidades.
 */
@OptIn(UnstableApi::class)
class YtDwPlayerController(
    private val context: Context,
    private val engineBridge: AndroidEngineBridge,
    private val searchRepo: YouTubeSearchRepository,
    private val coverArtStore: LocalCoverArtStore? = null
) {
    private val streamResolver = InnerTubeStreamResolver(engineBridge)
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var exoPlayer: ExoPlayer? = null
    private var mediaControllerFuture: ListenableFuture<MediaController>? = null
    private var progressJob: Job? = null
    private var resolveJob: Job? = null
    private var relatedJob: Job? = null
    private var localPlaybackJob: Job? = null
    private var autoRefreshAttemptedKey: String? = null
    private var lastArtworkBytes: ByteArray? = null

    fun hasNextTrack(): Boolean {
        val state = _uiState.value
        val track = state.currentTrack
        return state.queueState.hasNext || (track != null && !track.isLocal && state.relatedVideos.isNotEmpty())
    }

    private val _activeExoPlayer = MutableStateFlow<ExoPlayer?>(null)
    val activeExoPlayer: StateFlow<ExoPlayer?> = _activeExoPlayer.asStateFlow()

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.value = _uiState.value.copy(isPlaying = isPlaying)
            if (isPlaying) startProgressTicker() else stopProgressTicker()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val player = exoPlayer
            val buffering = playbackState == Player.STATE_BUFFERING
            val dur = player?.duration?.takeIf { it > 0L } ?: _uiState.value.durationMs
            _uiState.value = _uiState.value.copy(
                isBuffering = buffering,
                durationMs = dur
            )
            if (playbackState == Player.STATE_ENDED) {
                handleTrackEnded()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            stopProgressTicker()
            val current = _uiState.value
            val stream = current.resolvedStream
            val track = current.currentTrack
            val resumeAt = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: current.positionMs

            if (track != null && !track.isLocal) {
                val vid = track.videoId
                val url = track.originalUrl
                val refreshKey = "${vid}_${track.isVideo}_${current.selectedVideoHeight}"
                val isRecoverableHttp = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED

                // Auto-recuperación transparente: si el CDN devolvió 403/HTTP inválido (p. ej. al cambiar
                // de Video a Solo audio), refresca el stream y retoma en el mismo segundo sin mostrar error.
                if (isRecoverableHttp && vid != null && url != null && autoRefreshAttemptedKey != refreshKey) {
                    autoRefreshAttemptedKey = refreshKey
                    refreshOnlineStreamAtPosition(
                        track = track,
                        videoId = vid,
                        originalUrl = url,
                        audioOnly = !track.isVideo,
                        resumePosMs = resumeAt
                    )
                    return
                }

                // Segundo respaldo: intentar fallback muxed si aún no se probó
                if (stream != null && !stream.muxedFallbackUrl.isNullOrBlank() &&
                    track.sourceUri != stream.muxedFallbackUrl
                ) {
                    val fallbackTrack = track.copy(sourceUri = stream.muxedFallbackUrl!!)
                    _uiState.value = current.copy(
                        currentTrack = fallbackTrack,
                        errorMessage = null,
                        isBuffering = true
                    )
                    startHttpSingleSource(fallbackTrack, stream.userAgent, resumePosMs = resumeAt)
                    return
                }
            }

            _uiState.value = _uiState.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = "Error de reproducción (${error.errorCodeName}). Toca Reintentar."
            )
        }
    }

    fun getOrCreatePlayer(): ExoPlayer {
        exoPlayer?.let { return it }
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        val created = ExoPlayer.Builder(context.applicationContext)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        created.addListener(playerListener)
        exoPlayer = created
        _activeExoPlayer.value = created
        return created
    }

    fun playOfflineQueue(
        tracks: List<PlayableTrack>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        expandPlayer: Boolean? = null
    ) {
        if (tracks.isEmpty()) return
        resolveJob?.cancel()
        relatedJob?.cancel()
        localPlaybackJob?.cancel()
        val currentRepeat = _uiState.value.queueState.repeatMode
        val queue = PlaybackQueueState.fromTracks(
            tracks = tracks,
            startIndex = startIndex,
            shuffle = shuffle,
            repeatMode = currentRepeat
        )
        val track = queue.currentTrack ?: return
        val shouldExpand = expandPlayer ?: track.isVideo

        mainScope.launch {
            _uiState.value = _uiState.value.copy(
                queueState = queue,
                currentTrack = track,
                resolvedStream = null,
                availableVideoQualities = emptyList(),
                relatedVideos = emptyList(),
                isLoadingRelated = false,
                isResolvingStream = false,
                isBuffering = true,
                positionMs = 0L,
                durationMs = 0L,
                isExpanded = shouldExpand,
                isFullscreenVideo = false,
                errorMessage = null
            )
            startLocalPlayback(track)
        }
    }

    fun playOnlineSearchResult(result: SearchResult, audioOnly: Boolean = false) {
        resolveJob?.cancel()
        relatedJob?.cancel()
        localPlaybackJob?.cancel()
        autoRefreshAttemptedKey = null

        val subtitle = listOf(result.channelName, result.durationLabel)
            .filter { it.isNotBlank() }
            .joinToString(" • ")

        val placeholderTrack = PlayableTrack(
            id = "online_${result.videoId}_${if (audioOnly) "a" else "v"}",
            title = result.title,
            subtitle = subtitle,
            sourceUri = "",
            isLocal = false,
            isVideo = !audioOnly,
            thumbnailUrl = result.thumbnailUrl,
            originalUrl = result.url,
            videoId = result.videoId
        )
        val queue = PlaybackQueueState.fromTracks(
            tracks = listOf(placeholderTrack),
            startIndex = 0,
            shuffle = false,
            repeatMode = RepeatMode.OFF
        )

        // Cargar relacionados en paralelo sin bloquear el inicio del video
        relatedJob = mainScope.launch {
            _uiState.value = _uiState.value.copy(relatedVideos = emptyList(), isLoadingRelated = true)
            val related = searchRepo.fetchRelatedVideos(result.videoId)
            if (_uiState.value.currentTrack?.videoId == result.videoId) {
                _uiState.value = _uiState.value.copy(relatedVideos = related, isLoadingRelated = false)
            }
        }

        resolveJob = mainScope.launch {
            exoPlayer?.pause()
            stopProgressTicker()
            val preferredHeight = _uiState.value.selectedVideoHeight
            _uiState.value = _uiState.value.copy(
                queueState = queue,
                currentTrack = placeholderTrack,
                resolvedStream = null,
                availableVideoQualities = emptyList(),
                isPlaying = false,
                isBuffering = false,
                isResolvingStream = true,
                positionMs = 0L,
                durationMs = 0L,
                isExpanded = true,
                isFullscreenVideo = false,
                errorMessage = null
            )

            val artworkDeferred = async(Dispatchers.IO) {
                coverArtStore?.fetchUrlArtworkBytes(result.thumbnailUrl)
            }
            val resolved = streamResolver.resolve(
                videoId = result.videoId,
                originalUrl = result.url,
                audioOnly = audioOnly
            )
            lastArtworkBytes = artworkDeferred.await()

            if (resolved == null || !resolved.isPlayable) {
                _uiState.value = _uiState.value.copy(
                    isResolvingStream = false,
                    errorMessage = "No se pudo iniciar la reproducción. Revisa tu conexión o intenta de nuevo."
                )
                return@launch
            }

            val qualities = resolved.videoVariants.map { it.height }
            val chosenVideo = resolved.selectVideoVariant(preferredHeight)
            val canPlayVideo = !audioOnly && ((chosenVideo != null && resolved.bestAudio != null) || !resolved.muxedFallbackUrl.isNullOrBlank())
            val effectiveHeight = chosenVideo?.height ?: preferredHeight

            val activeTrack = placeholderTrack.copy(
                title = result.title.ifBlank { resolved.title ?: result.videoId },
                isVideo = canPlayVideo,
                sourceUri = if (canPlayVideo) {
                    chosenVideo?.url ?: resolved.muxedFallbackUrl.orEmpty()
                } else {
                    resolved.bestAudio?.url ?: resolved.muxedFallbackUrl.orEmpty()
                }
            )
            val resolvedQueue = PlaybackQueueState.fromTracks(
                tracks = listOf(activeTrack),
                startIndex = 0,
                shuffle = false,
                repeatMode = _uiState.value.queueState.repeatMode
            )

            _uiState.value = _uiState.value.copy(
                queueState = resolvedQueue,
                currentTrack = activeTrack,
                resolvedStream = resolved,
                selectedVideoHeight = effectiveHeight,
                availableVideoQualities = qualities,
                durationMs = (resolved.durationSeconds ?: 0L) * 1000L,
                isResolvingStream = false,
                isBuffering = true,
                errorMessage = null
            )

            playResolvedOnlineStream(activeTrack, resolved, effectiveHeight, resumePosMs = 0L)
        }
    }

    fun retryCurrentOnlineTrack() {
        val track = _uiState.value.currentTrack ?: return
        if (track.isLocal) return
        val vid = track.videoId ?: return
        val url = track.originalUrl ?: return
        playOnlineSearchResult(
            SearchResult(
                videoId = vid,
                title = track.title,
                channelName = track.subtitle.substringBefore(" • "),
                durationLabel = track.subtitle.substringAfter(" • ", ""),
                thumbnailUrl = track.thumbnailUrl.orEmpty(),
                url = url
            ),
            audioOnly = !track.isVideo
        )
    }

    /**
     * Cambia entre Video y Solo Audio conservando el segundo exacto.
     * Cierra limpiamente el socket anterior antes de iniciar la nueva fuente y, ante cualquier
     * rechazo HTTP del CDN, re-resuelve automáticamente el stream sin interrumpir al usuario.
     */
    fun switchOnlineStreamMode(audioOnly: Boolean) {
        val current = _uiState.value
        val track = current.currentTrack ?: return
        if (track.isLocal) return
        val stream = current.resolvedStream
        if (stream == null) {
            retryCurrentOnlineTrack()
            return
        }

        val currentPos = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: current.positionMs
        val updatedTrack = track.copy(isVideo = !audioOnly)
        autoRefreshAttemptedKey = null
        mainScope.launch {
            exoPlayer?.stop()
            exoPlayer?.clearMediaItems()
            _uiState.value = current.copy(
                currentTrack = updatedTrack,
                isFullscreenVideo = if (audioOnly) false else current.isFullscreenVideo,
                isBuffering = true,
                errorMessage = null
            )
            playResolvedOnlineStream(updatedTrack, stream, current.selectedVideoHeight, resumePosMs = currentPos)
        }
    }

    private fun refreshOnlineStreamAtPosition(
        track: PlayableTrack,
        videoId: String,
        originalUrl: String,
        audioOnly: Boolean,
        resumePosMs: Long
    ) {
        resolveJob?.cancel()
        resolveJob = mainScope.launch {
            exoPlayer?.stop()
            exoPlayer?.clearMediaItems()
            _uiState.value = _uiState.value.copy(
                isBuffering = true,
                errorMessage = null
            )
            val fresh = streamResolver.resolve(videoId, originalUrl, audioOnly)
            if (fresh == null || !fresh.isPlayable) {
                _uiState.value = _uiState.value.copy(
                    isBuffering = false,
                    isPlaying = false,
                    errorMessage = "No se pudo reconectar el stream. Toca Reintentar."
                )
                return@launch
            }
            val current = _uiState.value
            val chosenHeight = fresh.selectVideoVariant(current.selectedVideoHeight)?.height
                ?: current.selectedVideoHeight
            _uiState.value = current.copy(
                resolvedStream = fresh,
                availableVideoQualities = fresh.videoVariants.map { it.height },
                selectedVideoHeight = chosenHeight,
                errorMessage = null
            )
            playResolvedOnlineStream(track, fresh, chosenHeight, resumePosMs = resumePosMs)
        }
    }

    /**
     * Cambia la resolución de video en vivo (`360p` / `480p` / `720p` / `1080p`) conservando el minuto actual.
     */
    fun selectVideoQuality(height: Int) {
        val current = _uiState.value
        val track = current.currentTrack ?: return
        val stream = current.resolvedStream ?: return
        if (track.isLocal || !track.isVideo) return

        val currentPos = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: current.positionMs
        autoRefreshAttemptedKey = null
        mainScope.launch {
            exoPlayer?.stop()
            exoPlayer?.clearMediaItems()
            _uiState.value = current.copy(
                selectedVideoHeight = height,
                isBuffering = true,
                errorMessage = null
            )
            playResolvedOnlineStream(track, stream, height, resumePosMs = currentPos)
        }
    }

    fun togglePlayPause() {
        mainScope.launch {
            val player = exoPlayer ?: return@launch
            if (player.isPlaying) {
                player.pause()
            } else {
                if (player.playbackState == Player.STATE_ENDED) {
                    player.seekTo(0L)
                }
                ensureServiceStarted()
                player.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        mainScope.launch {
            val player = exoPlayer ?: return@launch
            val safePos = positionMs.coerceAtLeast(0L)
            player.seekTo(safePos)
            _uiState.value = _uiState.value.copy(positionMs = safePos)
        }
    }

    fun seekBy(deltaMs: Long) {
        mainScope.launch {
            val player = exoPlayer ?: return@launch
            val dur = player.duration.takeIf { it > 0L } ?: _uiState.value.durationMs
            val target = (player.currentPosition + deltaMs).coerceIn(0L, dur.coerceAtLeast(0L))
            player.seekTo(target)
            _uiState.value = _uiState.value.copy(positionMs = target)
        }
    }

    fun next() {
        mainScope.launch {
            val current = _uiState.value
            val currentTrack = current.currentTrack
            // En vista previa en línea, Siguiente reproduce el primer video relacionado ("A continuación")
            if (currentTrack != null && !currentTrack.isLocal && current.relatedVideos.isNotEmpty()) {
                playOnlineSearchResult(current.relatedVideos.first(), audioOnly = !currentTrack.isVideo)
                return@launch
            }
            val queue = current.queueState
            val advanced = queue.next(fromAutoComplete = false)
            if (advanced.orderPosition == queue.orderPosition && queue.tracks.size > 1) return@launch
            val nextTrack = advanced.currentTrack ?: return@launch
            _uiState.value = current.copy(
                queueState = advanced,
                currentTrack = nextTrack,
                positionMs = 0L,
                durationMs = 0L,
                errorMessage = null
            )
            startLocalPlayback(nextTrack)
        }
    }

    fun previous() {
        mainScope.launch {
            val player = exoPlayer
            if (player != null && player.currentPosition > 3_500L) {
                player.seekTo(0L)
                _uiState.value = _uiState.value.copy(positionMs = 0L)
                return@launch
            }
            val current = _uiState.value.queueState
            val prev = current.previous()
            val prevTrack = prev.currentTrack ?: return@launch
            if (!prevTrack.isLocal) {
                player?.seekTo(0L)
                return@launch
            }
            _uiState.value = _uiState.value.copy(
                queueState = prev,
                currentTrack = prevTrack,
                positionMs = 0L,
                durationMs = 0L,
                errorMessage = null
            )
            startLocalPlayback(prevTrack)
        }
    }

    fun toggleShuffle() {
        val nextQueue = _uiState.value.queueState.toggleShuffle()
        _uiState.value = _uiState.value.copy(queueState = nextQueue)
    }

    fun cycleRepeatMode() {
        val nextQueue = _uiState.value.queueState.cycleRepeatMode()
        _uiState.value = _uiState.value.copy(queueState = nextQueue)
    }

    fun playQueueOrderPosition(orderPos: Int) {
        mainScope.launch {
            val current = _uiState.value
            val jumped = current.queueState.jumpToOrderPosition(orderPos)
            val track = jumped.currentTrack ?: return@launch
            if (!track.isLocal) return@launch
            _uiState.value = current.copy(
                queueState = jumped,
                currentTrack = track,
                positionMs = 0L,
                durationMs = 0L,
                errorMessage = null
            )
            startLocalPlayback(track)
        }
    }

    fun moveQueueItem(fromOrderPos: Int, toOrderPos: Int) {
        val nextQueue = _uiState.value.queueState.moveInPlayOrder(fromOrderPos, toOrderPos)
        _uiState.value = _uiState.value.copy(queueState = nextQueue)
    }

    fun setExpanded(expanded: Boolean) {
        _uiState.value = _uiState.value.copy(
            isExpanded = expanded,
            isFullscreenVideo = if (!expanded) false else _uiState.value.isFullscreenVideo
        )
    }

    fun setFullscreenVideo(fullscreen: Boolean) {
        _uiState.value = _uiState.value.copy(isFullscreenVideo = fullscreen)
    }

    fun stopAndClose() {
        resolveJob?.cancel()
        relatedJob?.cancel()
        localPlaybackJob?.cancel()
        stopProgressTicker()
        lastArtworkBytes = null
        mainScope.launch {
            mediaControllerFuture?.let { future ->
                runCatching { MediaController.releaseFuture(future) }
            }
            mediaControllerFuture = null
            runCatching {
                context.stopService(Intent(context, PlaybackService::class.java))
            }
            exoPlayer?.let { player ->
                player.removeListener(playerListener)
                player.stop()
                player.clearMediaItems()
                player.release()
            }
            exoPlayer = null
            _activeExoPlayer.value = null
            _uiState.value = PlayerUiState()
        }
    }

    private fun playResolvedOnlineStream(
        track: PlayableTrack,
        stream: ResolvedMediaStream,
        preferredHeight: Int,
        resumePosMs: Long
    ) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(stream.userAgent)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
            .setAllowCrossProtocolRedirects(true)
        val sourceFactory = ProgressiveMediaSource.Factory(httpFactory)
        val metadata = buildMetadata(track)

        val player = getOrCreatePlayer()
        ensureServiceStarted()

        if (track.isVideo) {
            val videoVar = stream.selectVideoVariant(preferredHeight)
            val audioVar = stream.bestAudio
            if (videoVar != null && audioVar != null) {
                val videoItem = MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(Uri.parse(videoVar.url))
                    .setMediaMetadata(metadata)
                    .build()
                val audioItem = MediaItem.Builder()
                    .setUri(Uri.parse(audioVar.url))
                    .build()
                val merged = MergingMediaSource(
                    sourceFactory.createMediaSource(videoItem),
                    sourceFactory.createMediaSource(audioItem)
                )
                player.setMediaSource(merged, resumePosMs)
                player.prepare()
                player.playWhenReady = true
                return
            }
            val muxed = stream.muxedFallbackUrl
            if (!muxed.isNullOrBlank()) {
                startHttpSingleSource(track.copy(sourceUri = muxed), stream.userAgent, resumePosMs)
                return
            }
        }

        val audioUrl = stream.bestAudio?.url ?: stream.muxedFallbackUrl
        if (!audioUrl.isNullOrBlank()) {
            startHttpSingleSource(track.copy(sourceUri = audioUrl), stream.userAgent, resumePosMs)
        } else {
            _uiState.value = _uiState.value.copy(
                isBuffering = false,
                errorMessage = "No hay pistas reproducibles disponibles para este video."
            )
        }
    }

    private fun startHttpSingleSource(track: PlayableTrack, userAgent: String, resumePosMs: Long) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
            .setAllowCrossProtocolRedirects(true)
        val mediaItem = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(Uri.parse(track.sourceUri))
            .setMediaMetadata(buildMetadata(track))
            .build()
        val source = ProgressiveMediaSource.Factory(httpFactory).createMediaSource(mediaItem)
        val player = getOrCreatePlayer()
        ensureServiceStarted()
        player.setMediaSource(source, resumePosMs)
        player.prepare()
        player.playWhenReady = true
    }

    private fun startLocalPlayback(track: PlayableTrack) {
        localPlaybackJob?.cancel()
        localPlaybackJob = mainScope.launch {
            val coverPath = track.thumbnailUrl?.takeIf { !it.startsWith("http") && File(it).isFile }
            lastArtworkBytes = withContext(Dispatchers.IO) {
                coverArtStore?.readLocalArtworkBytes(
                    localFilePath = track.sourceUri,
                    coverFilePath = coverPath,
                    videoId = track.videoId
                )
            }
            val player = getOrCreatePlayer()
            val mediaItem = MediaItem.Builder()
                .setMediaId(track.id)
                .setUri(Uri.fromFile(File(track.sourceUri)))
                .setMediaMetadata(buildMetadata(track))
                .build()
            ensureServiceConnected()
            player.setMediaItem(mediaItem)
            player.prepare()
            player.playWhenReady = true
        }
    }

    private fun buildMetadata(track: PlayableTrack): MediaMetadata =
        MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.subtitle)
            .setAlbumTitle(track.folderName ?: if (track.isLocal) "Bóveda" else "YouTube")
            .apply {
                val artBytes = lastArtworkBytes
                if (artBytes != null && artBytes.isNotEmpty()) {
                    setArtworkData(artBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                } else {
                    track.thumbnailUrl?.takeIf { it.startsWith("http") }?.let { setArtworkUri(Uri.parse(it)) }
                }
            }
            .build()

    private fun handleTrackEnded() {
        val current = _uiState.value
        val currentQueue = current.queueState
        if (currentQueue.repeatMode == RepeatMode.ONE) {
            exoPlayer?.seekTo(0L)
            exoPlayer?.play()
            return
        }
        val track = current.currentTrack
        if (track != null && !track.isLocal) {
            stopProgressTicker()
            _uiState.value = current.copy(isPlaying = false)
            return
        }
        val nextQueue = currentQueue.next(fromAutoComplete = true)
        if (nextQueue.orderPosition != currentQueue.orderPosition) {
            val nextTrack = nextQueue.currentTrack ?: return
            _uiState.value = current.copy(
                queueState = nextQueue,
                currentTrack = nextTrack,
                positionMs = 0L,
                durationMs = 0L,
                errorMessage = null
            )
            startLocalPlayback(nextTrack)
        } else {
            stopProgressTicker()
            _uiState.value = current.copy(isPlaying = false)
        }
    }

    private fun ensureServiceStarted() {
        ensureServiceConnected()
    }

    /**
     * Conecta un MediaController oficial al MediaSessionService de Media3 para garantizar la
     * promoción a servicio en primer plano, tarjeta moderna en pantalla de bloqueo, barra de
     * estado e isla dinámica en Android 13-16.
     */
    private fun ensureServiceConnected() {
        if (mediaControllerFuture != null) return
        runCatching {
            val token = SessionToken(context.applicationContext, ComponentName(context.applicationContext, PlaybackService::class.java))
            val future = MediaController.Builder(context.applicationContext, token).buildAsync()
            mediaControllerFuture = future
            future.addListener(
                { runCatching { future.get() } },
                ContextCompat.getMainExecutor(context.applicationContext)
            )
        }
    }

    private fun startProgressTicker() {
        if (progressJob?.isActive == true) return
        progressJob = mainScope.launch {
            while (isActive) {
                val player = exoPlayer ?: break
                val pos = player.currentPosition.coerceAtLeast(0L)
                val dur = player.duration.takeIf { it > 0L } ?: _uiState.value.durationMs
                _uiState.value = _uiState.value.copy(positionMs = pos, durationMs = dur)
                delay(500L)
            }
        }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }
}
