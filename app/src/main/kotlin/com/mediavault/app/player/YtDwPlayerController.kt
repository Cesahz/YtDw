package com.mediavault.app.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.mediavault.app.MediaVaultApp
import com.mediavault.app.R
import com.mediavault.app.data.DiagnosticLogger
import com.mediavault.app.data.LocalCoverArtStore
import com.mediavault.app.engine.AndroidEngineBridge
import com.mediavault.app.search.YouTubeSearchRepository
import com.mediavault.core.player.PlayableTrack
import com.mediavault.core.player.PlaybackQueueState
import com.mediavault.core.player.RepeatMode
import com.mediavault.core.search.SearchResult
import com.mediavault.core.stream.ResolvedMediaStream
import com.mediavault.core.url.UrlExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class SleepTimerMode {
    OFF,
    COUNTDOWN,
    END_OF_TRACK
}

data class SleepTimerState(
    val mode: SleepTimerMode = SleepTimerMode.OFF,
    val remainingSeconds: Long = 0L
) {
    val isActive: Boolean get() = mode != SleepTimerMode.OFF
}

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
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val sleepTimer: SleepTimerState = SleepTimerState(),
    val playbackSpeed: Float = 1.0f,
    val equalizerPreset: AudioEqualizerPreset = AudioEqualizerPreset.NORMAL,
    val crossfadeSeconds: Int = 0,
    val audioSessionId: Int = 0,
    val errorMessage: String? = null
) {
    val hasActiveTrack: Boolean get() = currentTrack != null
    val isVerticalVideo: Boolean get() = videoWidth > 0 && videoHeight > videoWidth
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
    private val coverArtStore: LocalCoverArtStore? = null,
    private val diagnosticLogger: DiagnosticLogger? = null
) {
    private val streamResolver = InnerTubeStreamResolver(
        engineBridge = engineBridge,
        diagnosticLogger = diagnosticLogger,
        languageProvider = {
            (context.applicationContext as? MediaVaultApp)?.localizedContext()?.resources?.configuration?.locales?.get(0)?.language ?: "en"
        }
    )
    private val enhancerController = AudioEnhancerController()
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var exoPlayer: ExoPlayer? = null
    private var mediaControllerFuture: ListenableFuture<MediaController>? = null
    private var progressJob: Job? = null
    private var resolveJob: Job? = null
    private var relatedJob: Job? = null
    private var localPlaybackJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var sleepUiTickerJob: Job? = null
    private var sleepTimerTargetElapsedMs: Long? = null
    private var fadeInJob: Job? = null
    private var crossfadeWakeJob: Job? = null
    private var clearFailedClientsJob: Job? = null
    private var uiVisible: Boolean = true
    private var crossfadeTriggeredTrackId: String? = null
    private var isCrossfadeTransitioning: Boolean = false
    private var localTransitionSeq: Long = 0L
    private val failedStreamClients = LinkedHashSet<String>()
    private var hlsFallbackAttemptedKey: String? = null
    private var muxedFallbackAttemptedKey: String? = null
    private var lastArtworkBytes: ByteArray? = null
    private var audioEffectSessionBroadcastOpen: Boolean = false
    private var audioEffectBroadcastSessionId: Int = 0
    private var lastOffloadModeApplied: Int? = null
    private var lastWakeModeApplied: Int? = null

    private fun tr(resId: Int, vararg args: Any): String {
        val app = context.applicationContext as? MediaVaultApp
        return if (app != null) {
            app.getLocalizedString(resId, *args)
        } else {
            context.getString(resId, *args)
        }
    }

    fun activeAudioSessionId(): Int = exoPlayer?.audioSessionId ?: 0

    private val _playbackPositionMs = MutableStateFlow(0L)
    val playbackPositionMs: StateFlow<Long> = _playbackPositionMs.asStateFlow()

    private val _playbackSessionToken = MutableStateFlow(0L)
    val playbackSessionToken: StateFlow<Long> = _playbackSessionToken.asStateFlow()

    private val _sleepTimerRemainingSeconds = MutableStateFlow(0L)
    val sleepTimerRemainingSeconds: StateFlow<Long> = _sleepTimerRemainingSeconds.asStateFlow()

    /**
     * Notifica al controlador si la interfaz está visible (`onStart`/`onStop`).
     * En segundo plano / pantalla apagada se detiene el polling de posición para llevar
     * el consumo de CPU en Kotlin prácticamente a 0 %.
     */
    fun setUiVisible(visible: Boolean) {
        if (uiVisible == visible) return
        uiVisible = visible
        if (visible) {
            crossfadeWakeJob?.cancel()
            crossfadeWakeJob = null
            val pos = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: _playbackPositionMs.value
            val dur = exoPlayer?.duration?.takeIf { it > 0L } ?: _uiState.value.durationMs
            _playbackPositionMs.value = pos
            _uiState.update { it.copy(positionMs = pos, durationMs = dur) }
            if (exoPlayer?.isPlaying == true) {
                startProgressTicker()
            }
            ensureSleepUiTickerIfVisible()
        } else {
            stopProgressTicker()
            stopSleepUiTicker()
            scheduleBackgroundCrossfadeIfNeeded()
        }
    }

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
        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _uiState.update {
                    it.copy(
                        videoWidth = videoSize.width,
                        videoHeight = videoSize.height
                    )
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val player = exoPlayer
            val pos = player?.currentPosition?.coerceAtLeast(0L) ?: _playbackPositionMs.value
            _playbackPositionMs.value = pos
            _uiState.update { it.copy(isPlaying = isPlaying, positionMs = pos) }
            enhancerController.setPlaybackActive(isPlaying)
            updateAudioEffectBroadcast(isPlaying, player?.audioSessionId ?: 0)
            if (isPlaying) {
                if (uiVisible) startProgressTicker() else scheduleBackgroundCrossfadeIfNeeded()
            } else {
                stopProgressTicker()
                crossfadeWakeJob?.cancel()
                crossfadeWakeJob = null
            }
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            _uiState.update { it.copy(audioSessionId = audioSessionId) }
            enhancerController.attachToSession(audioSessionId, _uiState.value.equalizerPreset)
            if (exoPlayer?.isPlaying == true) {
                updateAudioEffectBroadcast(active = true, sessionId = audioSessionId)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val player = exoPlayer
            val buffering = playbackState == Player.STATE_BUFFERING
            val dur = player?.duration?.takeIf { it > 0L } ?: _uiState.value.durationMs
            _uiState.update {
                it.copy(
                    isBuffering = buffering,
                    durationMs = dur
                )
            }
            if (playbackState == Player.STATE_READY) {
                clearFailedClientsJob?.cancel()
                clearFailedClientsJob = mainScope.launch {
                    delay(4_000L)
                    if (exoPlayer?.playbackState == Player.STATE_READY && exoPlayer?.isPlaying == true) {
                        failedStreamClients.clear()
                    }
                }
                if (!uiVisible && player?.isPlaying == true) {
                    scheduleBackgroundCrossfadeIfNeeded()
                }
            }
            if (playbackState == Player.STATE_ENDED) {
                clearFailedClientsJob?.cancel()
                if (isCrossfadeTransitioning || localPlaybackJob?.isActive == true) {
                    return
                }
                handleTrackEnded()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            stopProgressTicker()
            clearFailedClientsJob?.cancel()
            val current = _uiState.value
            val stream = current.resolvedStream
            val track = current.currentTrack
            val resumeAt = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: current.positionMs

            if (track != null && !track.isLocal) {
                val vid = track.videoId
                val url = track.originalUrl
                val attemptKey = "${vid}_${track.isVideo}_${current.selectedVideoHeight}"

                val isDecoderError = error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES

                if (isDecoderError && track.isVideo && stream != null) {
                    val lowerQuality = current.availableVideoQualities
                        .filter { it < current.selectedVideoHeight }
                        .maxOrNull()
                    if (lowerQuality != null) {
                        selectVideoQuality(lowerQuality)
                        return
                    }
                    if (!stream.muxedFallbackUrl.isNullOrBlank() && muxedFallbackAttemptedKey != attemptKey) {
                        muxedFallbackAttemptedKey = attemptKey
                        val fallbackTrack = track.copy(sourceUri = stream.muxedFallbackUrl!!)
                        _uiState.update { it.copy(currentTrack = fallbackTrack, errorMessage = null, isBuffering = true) }
                        startHttpSingleSource(fallbackTrack, stream.userAgent, stream.httpHeaders, isHls = false, resumePosMs = resumeAt)
                        return
                    }
                }

                val isRecoverableHttp = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                    error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED

                if (isRecoverableHttp && stream != null) {
                    // 1) Probar manifiesto HLS del mismo cliente si aún no se probó
                    val hlsUrl = stream.hlsManifestUrl
                    if (!hlsUrl.isNullOrBlank() && hlsFallbackAttemptedKey != attemptKey) {
                        hlsFallbackAttemptedKey = attemptKey
                        val fallbackTrack = track.copy(sourceUri = hlsUrl)
                        _uiState.update { it.copy(currentTrack = fallbackTrack, errorMessage = null, isBuffering = true) }
                        startHttpSingleSource(fallbackTrack, stream.userAgent, stream.httpHeaders, isHls = true, resumePosMs = resumeAt)
                        return
                    }

                    // 2) Probar fallback muxed del mismo cliente si aún no se probó
                    val muxedUrl = stream.muxedFallbackUrl
                    if (!muxedUrl.isNullOrBlank() && muxedFallbackAttemptedKey != attemptKey && track.sourceUri != muxedUrl) {
                        muxedFallbackAttemptedKey = attemptKey
                        val fallbackTrack = track.copy(sourceUri = muxedUrl)
                        _uiState.update { it.copy(currentTrack = fallbackTrack, errorMessage = null, isBuffering = true) }
                        startHttpSingleSource(fallbackTrack, stream.userAgent, stream.httpHeaders, isHls = muxedUrl.contains(".m3u8", ignoreCase = true), resumePosMs = resumeAt)
                        return
                    }

                    // 3) Rotar al siguiente cliente InnerTube / yt-dlp excluyendo el que falló
                    if (stream.clientName.isNotBlank() && stream.clientName != "YT_DLP") {
                        failedStreamClients.add(stream.clientName)
                    }
                    if (vid != null && url != null && failedStreamClients.size <= 5 && stream.clientName != "YT_DLP") {
                        refreshOnlineStreamAtPosition(
                            track = track,
                            videoId = vid,
                            originalUrl = url,
                            audioOnly = !track.isVideo,
                            resumePosMs = resumeAt,
                            excludeClients = failedStreamClients.toSet()
                        )
                        return
                    }
                }
            }

            _uiState.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = tr(R.string.player_error_playback_retry, error.errorCodeName)
                )
            }
        }
    }

    fun getOrCreatePlayer(): ExoPlayer {
        exoPlayer?.let { return it }
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        val renderersFactory = DefaultRenderersFactory(context.applicationContext)
            .setEnableDecoderFallback(true)
            .forceEnableMediaCodecAsynchronousQueueing()
        val created = ExoPlayer.Builder(context.applicationContext, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS)
            .build()
        created.addListener(playerListener)
        created.setPlaybackSpeed(_uiState.value.playbackSpeed)
        updateAudioOffloadPolicy(created)
        enhancerController.attachToSession(created.audioSessionId, _uiState.value.equalizerPreset)
        enhancerController.setPlaybackActive(false)
        exoPlayer = created
        _activeExoPlayer.value = created
        _uiState.update { it.copy(audioSessionId = created.audioSessionId) }
        return created
    }

    private fun updateAudioOffloadPolicy(
        player: ExoPlayer,
        track: PlayableTrack? = _uiState.value.currentTrack,
        eq: AudioEqualizerPreset = _uiState.value.equalizerPreset,
        speed: Float = _uiState.value.playbackSpeed,
        crossfadeSec: Int = _uiState.value.crossfadeSeconds
    ) {
        val wakeMode = if (track != null && !track.isLocal) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL
        if (lastWakeModeApplied != wakeMode) {
            player.setWakeMode(wakeMode)
            lastWakeModeApplied = wakeMode
        }

        val allowOffload = shouldEnableAudioOffload(
            track = track,
            eq = eq,
            speed = speed,
            crossfadeSec = crossfadeSec
        )

        val desiredMode = if (allowOffload) {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
        } else {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
        }
        if (lastOffloadModeApplied == desiredMode) return
        lastOffloadModeApplied = desiredMode

        val offloadPrefs = TrackSelectionParameters.AudioOffloadPreferences.Builder()
            .setAudioOffloadMode(desiredMode)
            .setIsGaplessSupportRequired(false)
            .setIsSpeedChangeSupportRequired(false)
            .build()
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setAudioOffloadPreferences(offloadPrefs)
            .build()
    }

    private fun updateAudioEffectBroadcast(active: Boolean, sessionId: Int) {
        // Evitar abrir sesión de efectos del sistema cuando nuestro EQ interno está activo
        // (previene doble ecualización/saturación y pops al pausar/reanudar).
        val usingInternalEq = _uiState.value.equalizerPreset != AudioEqualizerPreset.NORMAL
        val shouldOpen = active && !usingInternalEq
        if (shouldOpen) {
            if (sessionId <= 0) return
            if (audioEffectSessionBroadcastOpen && audioEffectBroadcastSessionId == sessionId) return
            if (audioEffectSessionBroadcastOpen && audioEffectBroadcastSessionId > 0) {
                updateAudioEffectBroadcast(active = false, sessionId = audioEffectBroadcastSessionId)
            }
            audioEffectSessionBroadcastOpen = true
            audioEffectBroadcastSessionId = sessionId
            runCatching {
                context.sendBroadcast(
                    Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
                        putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                        putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                    }
                )
            }
        } else if (!active || usingInternalEq) {
            if (!audioEffectSessionBroadcastOpen) return
            val targetId = if (sessionId > 0) sessionId else audioEffectBroadcastSessionId
            audioEffectSessionBroadcastOpen = false
            audioEffectBroadcastSessionId = 0
            if (targetId <= 0) return
            runCatching {
                context.sendBroadcast(
                    Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                        putExtra(AudioEffect.EXTRA_AUDIO_SESSION, targetId)
                        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                    }
                )
            }
        }
    }

    fun playOfflineQueue(
        tracks: List<PlayableTrack>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        expandPlayer: Boolean? = null
    ) {
        if (tracks.isEmpty()) return
        mainScope.launch {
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
            val track = queue.currentTrack ?: return@launch
            val shouldExpand = expandPlayer ?: track.isVideo

            _playbackSessionToken.value += 1L
            _playbackPositionMs.value = 0L
            _uiState.update {
                it.copy(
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
                    videoWidth = 0,
                    videoHeight = 0,
                    isExpanded = shouldExpand,
                    isFullscreenVideo = false,
                    errorMessage = null
                )
            }
            startLocalPlayback(track)
        }
    }

    /**
     * Restaura la última cola offline de la sesión anterior en pausa dentro del mini reproductor
     * sin instanciar ExoPlayer ni abrir hardware de audio hasta que el usuario toque Reproducir.
     */
    fun restoreOfflineQueuePaused(
        tracks: List<PlayableTrack>,
        startIndex: Int,
        positionMs: Long,
        durationMs: Long,
        shuffle: Boolean,
        repeatMode: RepeatMode
    ) {
        if (tracks.isEmpty()) return
        if (_uiState.value.currentTrack != null) return
        val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
        val queue = PlaybackQueueState.restoreExactOrder(
            tracks = tracks,
            orderPosition = safeIdx,
            shuffleEnabled = shuffle,
            repeatMode = repeatMode
        )
        val track = queue.currentTrack ?: return
        val safePos = positionMs.coerceAtLeast(0L)
        mainScope.launch {
            if (_uiState.value.currentTrack != null) return@launch
            _playbackPositionMs.value = safePos
            _uiState.update {
                it.copy(
                    queueState = queue,
                    currentTrack = track,
                    resolvedStream = null,
                    availableVideoQualities = emptyList(),
                    relatedVideos = emptyList(),
                    isLoadingRelated = false,
                    isResolvingStream = false,
                    isPlaying = false,
                    isBuffering = false,
                    positionMs = safePos,
                    durationMs = durationMs.coerceAtLeast(0L),
                    isExpanded = false,
                    isFullscreenVideo = false,
                    errorMessage = null
                )
            }
        }
    }

    fun playOnlineUrl(
        url: String,
        title: String? = null,
        thumbnailUrl: String? = null,
        audioOnly: Boolean = false
    ) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return
        val ytId = UrlExtractor.extractYouTubeVideoId(cleanUrl)
        val syntheticId = ytId ?: "ext_${cleanUrl.hashCode().toUInt().toString(16)}"
        val platform = UrlExtractor.detectPlatformLabel(cleanUrl) ?: "Web"
        playOnlineSearchResult(
            SearchResult(
                videoId = syntheticId,
                title = title?.takeIf { it.isNotBlank() } ?: platform,
                channelName = platform,
                durationLabel = "",
                thumbnailUrl = thumbnailUrl?.takeIf { it.isNotBlank() }
                    ?: UrlExtractor.youTubeThumbnailUrl(cleanUrl).orEmpty(),
                url = cleanUrl
            ),
            audioOnly = audioOnly
        )
    }

    fun playOnlineSearchResult(result: SearchResult, audioOnly: Boolean = false) {
        resolveJob?.cancel()
        relatedJob?.cancel()
        localPlaybackJob?.cancel()
        clearFailedClientsJob?.cancel()
        failedStreamClients.clear()
        hlsFallbackAttemptedKey = null
        muxedFallbackAttemptedKey = null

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

        // Cargar relacionados en paralelo solo si es un ID válido de YouTube
        if (UrlExtractor.isYouTubeUrl(result.url) && result.videoId.length == 11) {
            relatedJob = mainScope.launch {
                _uiState.value = _uiState.value.copy(relatedVideos = emptyList(), isLoadingRelated = true)
                val related = searchRepo.fetchRelatedVideos(result.videoId)
                if (_uiState.value.currentTrack?.videoId == result.videoId) {
                    _uiState.value = _uiState.value.copy(relatedVideos = related, isLoadingRelated = false)
                }
            }
        } else {
            _uiState.update { it.copy(relatedVideos = emptyList(), isLoadingRelated = false) }
        }

        resolveJob = mainScope.launch {
            exoPlayer?.pause()
            stopProgressTicker()
            val preferredHeight = _uiState.value.selectedVideoHeight
            _playbackSessionToken.value += 1L
            _playbackPositionMs.value = 0L
            lastArtworkBytes = null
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
                videoWidth = 0,
                videoHeight = 0,
                isExpanded = true,
                isFullscreenVideo = false,
                errorMessage = null
            )

            // Descargar portada en paralelo SIN bloquear el inicio del video
            val artworkJob = if (result.thumbnailUrl.isNotBlank()) {
                mainScope.launch(Dispatchers.IO) {
                    val bytes = coverArtStore?.fetchUrlArtworkBytes(result.thumbnailUrl)
                    if (bytes != null && _uiState.value.currentTrack?.videoId == result.videoId) {
                        lastArtworkBytes = bytes
                    }
                }
            } else null

            val resolved = streamResolver.resolve(
                videoId = result.videoId,
                originalUrl = result.url,
                audioOnly = audioOnly
            )

            if (resolved == null || !resolved.isPlayable) {
                artworkJob?.cancel()
                _uiState.value = _uiState.value.copy(
                    isResolvingStream = false,
                    errorMessage = tr(R.string.player_error_start_stream)
                )
                return@launch
            }

            val qualities = resolved.videoVariants.map { it.height }
            val chosenVideo = resolved.selectVideoVariant(preferredHeight)
            val canPlayVideo = !audioOnly && (
                (chosenVideo != null && resolved.bestAudio != null) ||
                    !resolved.muxedFallbackUrl.isNullOrBlank() ||
                    !resolved.hlsManifestUrl.isNullOrBlank() ||
                    !resolved.dashManifestUrl.isNullOrBlank()
                )
            val effectiveHeight = chosenVideo?.height ?: preferredHeight

            val activeTrack = placeholderTrack.copy(
                title = result.title.ifBlank { resolved.title ?: result.videoId },
                isVideo = canPlayVideo,
                sourceUri = if (canPlayVideo) {
                    chosenVideo?.url
                        ?: resolved.hlsManifestUrl
                        ?: resolved.dashManifestUrl
                        ?: resolved.muxedFallbackUrl.orEmpty()
                } else {
                    resolved.bestAudio?.url
                        ?: resolved.hlsManifestUrl
                        ?: resolved.muxedFallbackUrl.orEmpty()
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

    fun retryCurrentOnlineTrack() = retryCurrentTrack()

    fun retryCurrentTrack() {
        val track = _uiState.value.currentTrack ?: return
        if (track.isLocal) {
            val resumeAt = _playbackPositionMs.value.coerceAtLeast(0L)
            _uiState.update { it.copy(errorMessage = null, isBuffering = true) }
            startLocalPlayback(track, startPositionMs = resumeAt)
            return
        }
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
        val pre = _uiState.value
        val preTrack = pre.currentTrack ?: return
        if (preTrack.isLocal) return
        if (pre.resolvedStream == null) {
            retryCurrentTrack()
            return
        }

        hlsFallbackAttemptedKey = null
        muxedFallbackAttemptedKey = null
        mainScope.launch {
            val current = _uiState.value
            val track = current.currentTrack ?: return@launch
            if (track.isLocal) return@launch
            val stream = current.resolvedStream ?: return@launch
            val currentPos = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: current.positionMs
            val chosenUrl = if (audioOnly) {
                stream.bestAudio?.url ?: stream.hlsManifestUrl ?: stream.muxedFallbackUrl.orEmpty()
            } else {
                stream.selectVideoVariant(current.selectedVideoHeight)?.url
                    ?: stream.hlsManifestUrl
                    ?: stream.muxedFallbackUrl.orEmpty()
            }
            val updatedTrack = track.copy(isVideo = !audioOnly, sourceUri = chosenUrl)
            exoPlayer?.stop()
            exoPlayer?.clearMediaItems()
            _uiState.update {
                it.copy(
                    currentTrack = updatedTrack,
                    isFullscreenVideo = if (audioOnly) false else it.isFullscreenVideo,
                    isBuffering = true,
                    errorMessage = null
                )
            }
            playResolvedOnlineStream(updatedTrack, stream, current.selectedVideoHeight, resumePosMs = currentPos)
        }
    }

    private fun refreshOnlineStreamAtPosition(
        track: PlayableTrack,
        videoId: String,
        originalUrl: String,
        audioOnly: Boolean,
        resumePosMs: Long,
        excludeClients: Set<String> = emptySet()
    ) {
        resolveJob?.cancel()
        resolveJob = mainScope.launch {
            exoPlayer?.stop()
            exoPlayer?.clearMediaItems()
            _uiState.update {
                it.copy(
                    isBuffering = true,
                    errorMessage = null
                )
            }
            val fresh = streamResolver.resolve(
                videoId = videoId,
                originalUrl = originalUrl,
                audioOnly = audioOnly,
                excludeClients = excludeClients
            )
            if (fresh == null || !fresh.isPlayable) {
                _uiState.update {
                    it.copy(
                        isBuffering = false,
                        isPlaying = false,
                        errorMessage = tr(R.string.player_error_reconnect_stream)
                    )
                }
                return@launch
            }
            val current = _uiState.value
            val chosenHeight = fresh.selectVideoVariant(current.selectedVideoHeight)?.height
                ?: current.selectedVideoHeight
            val chosenUrl = if (audioOnly) {
                fresh.bestAudio?.url ?: fresh.hlsManifestUrl ?: fresh.muxedFallbackUrl.orEmpty()
            } else {
                fresh.selectVideoVariant(chosenHeight)?.url
                    ?: fresh.hlsManifestUrl
                    ?: fresh.dashManifestUrl
                    ?: fresh.muxedFallbackUrl.orEmpty()
            }
            val updatedTrack = track.copy(sourceUri = chosenUrl)
            _uiState.update {
                it.copy(
                    currentTrack = updatedTrack,
                    resolvedStream = fresh,
                    availableVideoQualities = fresh.videoVariants.map { v -> v.height },
                    selectedVideoHeight = chosenHeight,
                    errorMessage = null
                )
            }
            playResolvedOnlineStream(updatedTrack, fresh, chosenHeight, resumePosMs = resumePosMs)
        }
    }

    /**
     * Cambia la resolución de video en vivo (`360p` / `480p` / `720p` / `1080p` / `2160p`) conservando el minuto actual.
     */
    fun selectVideoQuality(height: Int) {
        val pre = _uiState.value
        val preTrack = pre.currentTrack ?: return
        if (pre.resolvedStream == null || preTrack.isLocal || !preTrack.isVideo) return

        hlsFallbackAttemptedKey = null
        muxedFallbackAttemptedKey = null
        mainScope.launch {
            val current = _uiState.value
            val track = current.currentTrack ?: return@launch
            val stream = current.resolvedStream ?: return@launch
            if (track.isLocal || !track.isVideo) return@launch
            val currentPos = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: current.positionMs
            val chosenUrl = stream.selectVideoVariant(height)?.url
                ?: stream.hlsManifestUrl
                ?: stream.muxedFallbackUrl.orEmpty()
            val updatedTrack = track.copy(sourceUri = chosenUrl)
            exoPlayer?.stop()
            exoPlayer?.clearMediaItems()
            _uiState.update {
                it.copy(
                    currentTrack = updatedTrack,
                    selectedVideoHeight = height,
                    isBuffering = true,
                    errorMessage = null
                )
            }
            playResolvedOnlineStream(updatedTrack, stream, height, resumePosMs = currentPos)
        }
    }

    fun togglePlayPause() {
        mainScope.launch {
            val player = exoPlayer
            if (player == null) {
                val restored = _uiState.value.currentTrack
                if (restored != null && restored.isLocal) {
                    val resumeAt = _playbackPositionMs.value.coerceAtLeast(0L)
                    _uiState.update { it.copy(isBuffering = true, errorMessage = null) }
                    startLocalPlayback(restored, startPositionMs = resumeAt)
                }
                return@launch
            }
            if (player.isPlaying) {
                player.pause()
            } else {
                if (player.playbackState == Player.STATE_ENDED) {
                    _playbackSessionToken.value += 1L
                    player.seekTo(0L)
                }
                player.volume = 1f
                ensureServiceStarted()
                player.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        mainScope.launch {
            val safePos = positionMs.coerceAtLeast(0L)
            val player = exoPlayer
            if (player != null) {
                player.seekTo(safePos)
                if (!uiVisible && player.isPlaying) {
                    scheduleBackgroundCrossfadeIfNeeded()
                }
            } else if (_uiState.value.currentTrack?.isLocal != true) {
                return@launch
            }
            _playbackPositionMs.value = safePos
            _uiState.update { it.copy(positionMs = safePos) }
        }
    }

    fun seekBy(deltaMs: Long) {
        mainScope.launch {
            val player = exoPlayer ?: return@launch
            val dur = player.duration.takeIf { it > 0L } ?: _uiState.value.durationMs
            val target = (player.currentPosition + deltaMs).coerceIn(0L, dur.coerceAtLeast(0L))
            player.seekTo(target)
            _playbackPositionMs.value = target
            _uiState.update { it.copy(positionMs = target) }
            if (!uiVisible && player.isPlaying) {
                scheduleBackgroundCrossfadeIfNeeded()
            }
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
            if (advanced.orderPosition == queue.orderPosition && queue.repeatMode == RepeatMode.OFF) return@launch
            val nextTrack = advanced.currentTrack ?: return@launch
            _playbackSessionToken.value += 1L
            _playbackPositionMs.value = 0L
            _uiState.update {
                it.copy(
                    queueState = advanced,
                    currentTrack = nextTrack,
                    positionMs = 0L,
                    durationMs = 0L,
                    videoWidth = 0,
                    videoHeight = 0,
                    isBuffering = true,
                    isFullscreenVideo = if (!nextTrack.isVideo) false else it.isFullscreenVideo,
                    errorMessage = null
                )
            }
            startLocalPlayback(nextTrack)
        }
    }

    fun previous() {
        mainScope.launch {
            val player = exoPlayer
            if (player != null && player.currentPosition > 3_500L) {
                if (player.currentPosition >= 30_000L) {
                    _playbackSessionToken.value += 1L
                }
                player.seekTo(0L)
                _playbackPositionMs.value = 0L
                _uiState.update { it.copy(positionMs = 0L) }
                if (!uiVisible && player.isPlaying) {
                    scheduleBackgroundCrossfadeIfNeeded()
                }
                return@launch
            }
            val current = _uiState.value.queueState
            val prev = current.previous()
            val prevTrack = prev.currentTrack ?: return@launch
            if (!prevTrack.isLocal || prev.orderPosition == current.orderPosition) {
                player?.seekTo(0L)
                _playbackPositionMs.value = 0L
                _uiState.update { it.copy(positionMs = 0L) }
                return@launch
            }
            _playbackSessionToken.value += 1L
            _playbackPositionMs.value = 0L
            _uiState.update {
                it.copy(
                    queueState = prev,
                    currentTrack = prevTrack,
                    positionMs = 0L,
                    durationMs = 0L,
                    videoWidth = 0,
                    videoHeight = 0,
                    isBuffering = true,
                    isFullscreenVideo = if (!prevTrack.isVideo) false else it.isFullscreenVideo,
                    errorMessage = null
                )
            }
            startLocalPlayback(prevTrack)
        }
    }

    fun toggleShuffle() {
        _uiState.update { it.copy(queueState = it.queueState.toggleShuffle()) }
    }

    fun setShuffleEnabled(enabled: Boolean) {
        _uiState.update {
            if (it.queueState.shuffleEnabled != enabled) {
                it.copy(queueState = it.queueState.toggleShuffle())
            } else it
        }
    }

    fun cycleRepeatMode() {
        _uiState.update { it.copy(queueState = it.queueState.cycleRepeatMode()) }
    }

    fun setRepeatMode(mode: RepeatMode) {
        _uiState.update {
            if (it.queueState.repeatMode != mode) {
                it.copy(queueState = it.queueState.withRepeatMode(mode))
            } else it
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        _uiState.update { it.copy(playbackSpeed = clamped) }
        mainScope.launch {
            exoPlayer?.let { player ->
                player.setPlaybackSpeed(clamped)
                updateAudioOffloadPolicy(player, speed = clamped)
            }
        }
    }

    fun setEqualizerPreset(preset: AudioEqualizerPreset) {
        _uiState.update { it.copy(equalizerPreset = preset) }
        mainScope.launch {
            val player = exoPlayer
            val wasOffload = lastOffloadModeApplied ==
                TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
            // Desactivar Audio Offload ANTES de adjuntar Equalizer/BassBoost para evitar saturación
            // del buffer en transición de hardware DSP a software AudioEffect.
            player?.let { updateAudioOffloadPolicy(it, eq = preset) }
            if (wasOffload && preset != AudioEqualizerPreset.NORMAL && player != null) {
                val resumePos = player.currentPosition.coerceAtLeast(0L)
                delay(60L)
                if (player.isPlaying && player.playbackState == Player.STATE_READY) {
                    player.seekTo(resumePos)
                }
            }
            val sessionId = player?.audioSessionId ?: 0
            if (sessionId > 0) {
                enhancerController.attachToSession(sessionId, preset)
                enhancerController.setPlaybackActive(player?.isPlaying == true)
            } else {
                enhancerController.applyPreset(preset)
            }
        }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(0, 8)
        _uiState.update { it.copy(crossfadeSeconds = clamped) }
        mainScope.launch {
            if (clamped == 0) {
                fadeInJob?.cancel()
                crossfadeWakeJob?.cancel()
                crossfadeWakeJob = null
                exoPlayer?.volume = 1f
            } else if (!uiVisible && exoPlayer?.isPlaying == true) {
                scheduleBackgroundCrossfadeIfNeeded()
            }
            exoPlayer?.let { updateAudioOffloadPolicy(it, crossfadeSec = clamped) }
        }
    }

    /**
     * Inserta pistas justo después de la pista actual; si no hay reproducción activa, inicia la cola.
     */
    fun playNextInQueue(tracks: List<PlayableTrack>) {
        if (tracks.isEmpty()) return
        val current = _uiState.value
        if (current.currentTrack == null || !current.currentTrack.isLocal) {
            playOfflineQueue(tracks, startIndex = 0, shuffle = false, expandPlayer = false)
            return
        }
        _uiState.update { it.copy(queueState = it.queueState.insertPlayNext(tracks)) }
    }

    /**
     * Añade pistas al final de la cola activa; si no hay reproducción activa, inicia la cola.
     */
    fun enqueueAtEndOfQueue(tracks: List<PlayableTrack>) {
        if (tracks.isEmpty()) return
        val current = _uiState.value
        if (current.currentTrack == null || !current.currentTrack.isLocal) {
            playOfflineQueue(tracks, startIndex = 0, shuffle = false, expandPlayer = false)
            return
        }
        _uiState.update { it.copy(queueState = it.queueState.appendToQueue(tracks)) }
    }

    /**
     * Programa el apagado automático por minutos con desvanecimiento suave de volumen en los últimos 3 s.
     */
    fun setSleepTimerMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(0, 240)
        if (clamped == 0) {
            cancelSleepTimer()
            return
        }
        startSleepCountdownSeconds(clamped * 60L)
    }

    fun extendSleepTimerMinutes(extraMinutes: Int) {
        val current = _uiState.value.sleepTimer
        val baseSeconds = if (current.mode == SleepTimerMode.COUNTDOWN) currentSleepRemainingSeconds() else 0L
        val nextSeconds = (baseSeconds + extraMinutes * 60L).coerceIn(60L, 240L * 60L)
        startSleepCountdownSeconds(nextSeconds)
    }

    fun setSleepTimerEndOfTrack() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        stopSleepUiTicker()
        sleepTimerTargetElapsedMs = null
        _sleepTimerRemainingSeconds.value = 0L
        mainScope.launch { exoPlayer?.volume = 1f }
        _uiState.update {
            it.copy(sleepTimer = SleepTimerState(mode = SleepTimerMode.END_OF_TRACK, remainingSeconds = 0L))
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        stopSleepUiTicker()
        sleepTimerTargetElapsedMs = null
        _sleepTimerRemainingSeconds.value = 0L
        mainScope.launch { exoPlayer?.volume = 1f }
        _uiState.update { it.copy(sleepTimer = SleepTimerState()) }
    }

    private fun currentSleepRemainingSeconds(): Long {
        val target = sleepTimerTargetElapsedMs ?: return 0L
        val remMs = target - SystemClock.elapsedRealtime()
        return if (remMs <= 0L) 0L else (remMs + 999L) / 1_000L
    }

    private fun ensureSleepUiTickerIfVisible() {
        if (!uiVisible || sleepTimerTargetElapsedMs == null) return
        if (sleepUiTickerJob?.isActive == true) return
        sleepUiTickerJob = mainScope.launch {
            while (isActive && uiVisible && sleepTimerTargetElapsedMs != null) {
                val rem = currentSleepRemainingSeconds()
                _sleepTimerRemainingSeconds.value = rem
                if (rem <= 0L) break
                delay(1_000L)
            }
        }
    }

    private fun stopSleepUiTicker() {
        sleepUiTickerJob?.cancel()
        sleepUiTickerJob = null
    }

    private fun startSleepCountdownSeconds(totalSeconds: Long) {
        sleepTimerJob?.cancel()
        stopSleepUiTicker()
        val safeTotal = totalSeconds.coerceAtLeast(1L)
        val targetElapsed = SystemClock.elapsedRealtime() + safeTotal * 1_000L
        sleepTimerTargetElapsedMs = targetElapsed
        _sleepTimerRemainingSeconds.value = safeTotal
        _uiState.update {
            it.copy(sleepTimer = SleepTimerState(mode = SleepTimerMode.COUNTDOWN, remainingSeconds = safeTotal))
        }
        ensureSleepUiTickerIfVisible()

        sleepTimerJob = mainScope.launch {
            exoPlayer?.volume = 1f
            // Espera única hasta la ventana de fade-out (sin despertar la CPU cada segundo en 2.º plano)
            while (isActive) {
                val remainingMs = targetElapsed - SystemClock.elapsedRealtime()
                if (remainingMs <= 3_100L) break
                delay(remainingMs - 3_100L)
            }
            if (!isActive) return@launch
            while (isActive) {
                val remainingMs = targetElapsed - SystemClock.elapsedRealtime()
                if (remainingMs <= 0L) break
                val player = exoPlayer
                if (player != null && player.isPlaying) {
                    player.volume = when {
                        remainingMs > 2_000L -> 0.68f
                        remainingMs > 1_000L -> 0.36f
                        else -> 0.14f
                    }
                }
                delay(minOf(remainingMs, 1_000L))
            }
            if (isActive) {
                sleepTimerTargetElapsedMs = null
                stopSleepUiTicker()
                _sleepTimerRemainingSeconds.value = 0L
                exoPlayer?.pause()
                exoPlayer?.volume = 1f
                _uiState.update { it.copy(sleepTimer = SleepTimerState()) }
            }
        }
    }

    fun playQueueOrderPosition(orderPos: Int) {
        mainScope.launch {
            val current = _uiState.value
            val jumped = current.queueState.jumpToOrderPosition(orderPos)
            val track = jumped.currentTrack ?: return@launch
            if (!track.isLocal) return@launch
            _playbackSessionToken.value += 1L
            _playbackPositionMs.value = 0L
            _uiState.update {
                it.copy(
                    queueState = jumped,
                    currentTrack = track,
                    positionMs = 0L,
                    durationMs = 0L,
                    videoWidth = 0,
                    videoHeight = 0,
                    isBuffering = true,
                    isFullscreenVideo = if (!track.isVideo) false else it.isFullscreenVideo,
                    errorMessage = null
                )
            }
            startLocalPlayback(track)
        }
    }

    fun moveQueueItem(fromOrderPos: Int, toOrderPos: Int) {
        _uiState.update { it.copy(queueState = it.queueState.moveInPlayOrder(fromOrderPos, toOrderPos)) }
    }

    fun setExpanded(expanded: Boolean) {
        _uiState.update {
            it.copy(
                isExpanded = expanded,
                isFullscreenVideo = if (!expanded) false else it.isFullscreenVideo
            )
        }
    }

    fun setFullscreenVideo(fullscreen: Boolean) {
        _uiState.update { it.copy(isFullscreenVideo = fullscreen) }
    }

    /**
     * Libera ExoPlayer y AudioEffects cuando el usuario cierra la app estando en pausa,
     * conservando la cola y la posición exacta para reanudar en 1 toque.
     */
    fun releasePlayerPreservingPausedQueue() {
        resolveJob?.cancel()
        relatedJob?.cancel()
        localPlaybackJob?.cancel()
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        stopSleepUiTicker()
        sleepTimerTargetElapsedMs = null
        _sleepTimerRemainingSeconds.value = 0L
        fadeInJob?.cancel()
        fadeInJob = null
        crossfadeWakeJob?.cancel()
        crossfadeWakeJob = null
        crossfadeTriggeredTrackId = null
        isCrossfadeTransitioning = false
        stopProgressTicker()

        mainScope.launch {
            val currentPos = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: _playbackPositionMs.value
            _playbackPositionMs.value = currentPos
            val sessionId = exoPlayer?.audioSessionId ?: 0
            updateAudioEffectBroadcast(active = false, sessionId = sessionId)
            enhancerController.release()
            mediaControllerFuture?.let { future ->
                runCatching { MediaController.releaseFuture(future) }
            }
            mediaControllerFuture = null
            exoPlayer?.let { player ->
                player.removeListener(playerListener)
                player.stop()
                player.clearMediaItems()
                player.release()
            }
            exoPlayer = null
            lastOffloadModeApplied = null
            lastWakeModeApplied = null
            _activeExoPlayer.value = null
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    positionMs = currentPos,
                    audioSessionId = 0,
                    sleepTimer = SleepTimerState()
                )
            }
        }
    }

    /**
     * Actualiza las rutas de la cola activa tras mover o renombrar archivos/carpetas en Bóveda.
     */
    fun remapLocalTrackPaths(remapped: Map<String, String>) {
        if (remapped.isEmpty()) return
        mainScope.launch {
            val updatedQueue = _uiState.value.queueState.remapLocalPaths(remapped)
            val currentTrack = _uiState.value.currentTrack
            val remappedCurrent = if (currentTrack != null && currentTrack.isLocal && !currentTrack.isEphemeral) {
                val newPath = remapped[currentTrack.sourceUri] ?: remapped[currentTrack.id]
                if (newPath != null && newPath != currentTrack.sourceUri) {
                    val newFolder = File(newPath).parentFile?.name ?: currentTrack.folderName
                    currentTrack.copy(
                        id = if (currentTrack.id == currentTrack.sourceUri) newPath else currentTrack.id,
                        sourceUri = newPath,
                        folderName = newFolder
                    )
                } else {
                    currentTrack
                }
            } else {
                currentTrack
            }
            _uiState.update {
                it.copy(
                    queueState = updatedQueue,
                    currentTrack = remappedCurrent
                )
            }
        }
    }

    /**
     * Elimina de la cola activa los archivos borrados en Bóveda; si se borró la pista actual,
     * avanza a la siguiente o detiene limpiamente si no quedan pistas.
     */
    fun removeLocalTrackPaths(deletedPaths: Set<String>) {
        if (deletedPaths.isEmpty()) return
        mainScope.launch {
            val state = _uiState.value
            val currentTrack = state.currentTrack
            val currentDeleted = currentTrack != null &&
                currentTrack.isLocal &&
                !currentTrack.isEphemeral &&
                (currentTrack.sourceUri in deletedPaths || currentTrack.id in deletedPaths)
            val updatedQueue = state.queueState.removeLocalPaths(deletedPaths)
            val nextTrack = updatedQueue.currentTrack
            if (nextTrack == null || updatedQueue.tracks.isEmpty()) {
                stopAndClose()
                return@launch
            }
            if (currentDeleted) {
                val wasPlaying = exoPlayer?.isPlaying == true || state.isPlaying
                _playbackSessionToken.value += 1L
                _playbackPositionMs.value = 0L
                _uiState.update {
                    it.copy(
                        queueState = updatedQueue,
                        currentTrack = nextTrack,
                        positionMs = 0L,
                        durationMs = 0L,
                        errorMessage = null
                    )
                }
                if (wasPlaying) {
                    startLocalPlayback(nextTrack)
                } else {
                    exoPlayer?.stop()
                    exoPlayer?.clearMediaItems()
                }
            } else {
                _uiState.update { it.copy(queueState = updatedQueue) }
            }
        }
    }

    /**
     * Sustituye en sitio una pista local cuya versión de audio fue reemplazada, manteniendo
     * la posición exacta en la cola y recargando la reproducción si era la pista activa.
     */
    fun replaceLocalTrackPath(oldPath: String, replacement: PlayableTrack) {
        if (oldPath.isBlank()) return
        mainScope.launch {
            val state = _uiState.value
            val currentTrack = state.currentTrack
            val isCurrent = currentTrack != null &&
                currentTrack.isLocal &&
                !currentTrack.isEphemeral &&
                (currentTrack.sourceUri == oldPath || currentTrack.id == oldPath)
            val updatedQueue = state.queueState.replaceLocalTrack(oldPath, replacement)
            if (isCurrent) {
                val wasPlaying = exoPlayer?.isPlaying == true || state.isPlaying
                _playbackSessionToken.value += 1L
                _playbackPositionMs.value = 0L
                _uiState.update {
                    it.copy(
                        queueState = updatedQueue,
                        currentTrack = replacement,
                        positionMs = 0L,
                        durationMs = 0L,
                        errorMessage = null
                    )
                }
                if (wasPlaying) {
                    startLocalPlayback(replacement)
                } else {
                    exoPlayer?.stop()
                    exoPlayer?.clearMediaItems()
                }
            } else if (updatedQueue !== state.queueState) {
                _uiState.update { it.copy(queueState = updatedQueue) }
            }
        }
    }

    fun stopAndClose() {
        resolveJob?.cancel()
        relatedJob?.cancel()
        localPlaybackJob?.cancel()
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        stopSleepUiTicker()
        sleepTimerTargetElapsedMs = null
        _sleepTimerRemainingSeconds.value = 0L
        fadeInJob?.cancel()
        fadeInJob = null
        crossfadeWakeJob?.cancel()
        crossfadeWakeJob = null
        crossfadeTriggeredTrackId = null
        isCrossfadeTransitioning = false
        stopProgressTicker()
        _playbackPositionMs.value = 0L
        lastArtworkBytes = null
        mainScope.launch {
            updateAudioEffectBroadcast(active = false, sessionId = exoPlayer?.audioSessionId ?: 0)
            enhancerController.release()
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
            lastOffloadModeApplied = null
            lastWakeModeApplied = null
            _activeExoPlayer.value = null
            _uiState.update { current ->
                PlayerUiState(
                    equalizerPreset = current.equalizerPreset,
                    crossfadeSeconds = current.crossfadeSeconds
                )
            }
        }
    }

    private fun buildHttpFactory(
        userAgent: String,
        headers: Map<String, String> = emptyMap()
    ): DefaultHttpDataSource.Factory = DefaultHttpDataSource.Factory()
        .setUserAgent(userAgent)
        .setConnectTimeoutMs(10_000)
        .setReadTimeoutMs(15_000)
        .setAllowCrossProtocolRedirects(true)
        .apply {
            if (headers.isNotEmpty()) {
                setDefaultRequestProperties(headers)
            }
        }

    private fun createSingleMediaSource(
        httpFactory: DefaultHttpDataSource.Factory,
        item: MediaItem,
        url: String,
        forceHls: Boolean = false
    ): MediaSource {
        val lower = url.lowercase()
        return when {
            forceHls || lower.contains(".m3u8") || lower.contains("mime=application%2fx-mpegurl") ->
                HlsMediaSource.Factory(httpFactory).createMediaSource(item)
            lower.contains(".mpd") || lower.contains("mime=application%2fdash") ->
                DashMediaSource.Factory(httpFactory).createMediaSource(item)
            else ->
                ProgressiveMediaSource.Factory(httpFactory).createMediaSource(item)
        }
    }

    private fun playResolvedOnlineStream(
        track: PlayableTrack,
        stream: ResolvedMediaStream,
        preferredHeight: Int,
        resumePosMs: Long
    ) {
        fadeInJob?.cancel()
        val httpFactory = buildHttpFactory(stream.userAgent, stream.httpHeaders)
        val progressiveFactory = ProgressiveMediaSource.Factory(httpFactory)
        val metadata = buildMetadata(track)

        val player = getOrCreatePlayer()
        player.volume = 1f
        updateAudioOffloadPolicy(player, track = track)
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
                    /* adjustPeriodTimeOffsets = */ true,
                    /* clipDurations = */ true,
                    progressiveFactory.createMediaSource(videoItem),
                    progressiveFactory.createMediaSource(audioItem)
                )
                player.setMediaSource(merged, resumePosMs)
                player.prepare()
                player.playWhenReady = true
                return
            }
            val hls = stream.hlsManifestUrl
            if (!hls.isNullOrBlank()) {
                startHttpSingleSource(track.copy(sourceUri = hls), stream.userAgent, stream.httpHeaders, isHls = true, resumePosMs = resumePosMs)
                return
            }
            val dash = stream.dashManifestUrl
            if (!dash.isNullOrBlank()) {
                startHttpSingleSource(track.copy(sourceUri = dash), stream.userAgent, stream.httpHeaders, isHls = false, resumePosMs = resumePosMs)
                return
            }
            val muxed = stream.muxedFallbackUrl
            if (!muxed.isNullOrBlank()) {
                startHttpSingleSource(track.copy(sourceUri = muxed), stream.userAgent, stream.httpHeaders, isHls = false, resumePosMs = resumePosMs)
                return
            }
        }

        val audioUrl = stream.bestAudio?.url ?: stream.hlsManifestUrl ?: stream.muxedFallbackUrl
        if (!audioUrl.isNullOrBlank()) {
            val isHlsAudio = audioUrl == stream.hlsManifestUrl || audioUrl.contains(".m3u8", ignoreCase = true)
            startHttpSingleSource(track.copy(sourceUri = audioUrl), stream.userAgent, stream.httpHeaders, isHls = isHlsAudio, resumePosMs = resumePosMs)
        } else {
            _uiState.update {
                it.copy(
                    isBuffering = false,
                    errorMessage = tr(R.string.player_error_no_playable_tracks)
                )
            }
        }
    }

    private fun startHttpSingleSource(
        track: PlayableTrack,
        userAgent: String,
        headers: Map<String, String> = emptyMap(),
        isHls: Boolean = false,
        resumePosMs: Long
    ) {
        fadeInJob?.cancel()
        val httpFactory = buildHttpFactory(userAgent, headers)
        val mediaItem = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(Uri.parse(track.sourceUri))
            .setMediaMetadata(buildMetadata(track))
            .build()
        val source = createSingleMediaSource(httpFactory, mediaItem, track.sourceUri, forceHls = isHls)
        val player = getOrCreatePlayer()
        player.volume = 1f
        updateAudioOffloadPolicy(player, track = track)
        ensureServiceStarted()
        player.setMediaSource(source, resumePosMs)
        player.prepare()
        player.playWhenReady = true
    }

    private fun startLocalPlayback(
        track: PlayableTrack,
        softFadeIn: Boolean = false,
        startPositionMs: Long = 0L
    ) {
        localPlaybackJob?.cancel()
        fadeInJob?.cancel()
        crossfadeTriggeredTrackId = null
        val token = ++localTransitionSeq
        isCrossfadeTransitioning = true
        localPlaybackJob = mainScope.launch {
            try {
                // Instanciar ExoPlayer inmediatamente para evitar pantalla negra esperando lectura de portada
                val player = getOrCreatePlayer()
                val coverPath = track.thumbnailUrl?.takeIf { !it.startsWith("http") && File(it).isFile }
                lastArtworkBytes = withContext(Dispatchers.IO) {
                    if (track.isEphemeral) {
                        null
                    } else {
                        coverArtStore?.readLocalArtworkBytes(
                            localFilePath = track.sourceUri,
                            coverFilePath = coverPath,
                            videoId = track.videoId
                        )
                    }
                }
                updateAudioOffloadPolicy(player, track = track)
                val mediaUri = if (
                    track.sourceUri.startsWith("content://") ||
                    track.sourceUri.startsWith("file://")
                ) {
                    Uri.parse(track.sourceUri)
                } else {
                    Uri.fromFile(File(track.sourceUri))
                }
                val mediaItem = MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(mediaUri)
                    .setMediaMetadata(buildMetadata(track))
                    .build()
                ensureServiceConnected()
                player.setPlaybackSpeed(_uiState.value.playbackSpeed)
                player.volume = if (softFadeIn) 0.14f else 1f
                player.setMediaItem(mediaItem, startPositionMs.coerceAtLeast(0L))
                player.prepare()
                player.playWhenReady = true
                if (softFadeIn) {
                    fadeInJob = mainScope.launch {
                        val steps = 10
                        for (i in 1..steps) {
                            delay(120L)
                            val p = exoPlayer ?: break
                            p.volume = (0.14f + 0.86f * (i / steps.toFloat())).coerceIn(0f, 1f)
                        }
                    }
                }
            } finally {
                if (localTransitionSeq == token) {
                    isCrossfadeTransitioning = false
                }
            }
        }
    }

    private fun buildMetadata(track: PlayableTrack): MediaMetadata =
        MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.subtitle)
            .setAlbumTitle(track.folderName ?: if (track.isLocal) tr(R.string.common_tab_vault) else "YouTube")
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
        if (current.sleepTimer.mode == SleepTimerMode.END_OF_TRACK) {
            sleepTimerJob?.cancel()
            sleepTimerJob = null
            stopSleepUiTicker()
            sleepTimerTargetElapsedMs = null
            _sleepTimerRemainingSeconds.value = 0L
            exoPlayer?.pause()
            exoPlayer?.volume = 1f
            stopProgressTicker()
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    sleepTimer = SleepTimerState()
                )
            }
            return
        }
        val currentQueue = current.queueState
        if (currentQueue.repeatMode == RepeatMode.ONE) {
            _playbackSessionToken.value += 1L
            _playbackPositionMs.value = 0L
            exoPlayer?.seekTo(0L)
            exoPlayer?.play()
            return
        }
        val track = current.currentTrack
        if (track != null && !track.isLocal) {
            stopProgressTicker()
            _uiState.update { it.copy(isPlaying = false) }
            return
        }
        val nextQueue = currentQueue.next(fromAutoComplete = true)
        if (nextQueue.orderPosition != currentQueue.orderPosition) {
            val nextTrack = nextQueue.currentTrack ?: return
            _playbackSessionToken.value += 1L
            _playbackPositionMs.value = 0L
            _uiState.update {
                it.copy(
                    queueState = nextQueue,
                    currentTrack = nextTrack,
                    positionMs = 0L,
                    durationMs = 0L,
                    videoWidth = 0,
                    videoHeight = 0,
                    isBuffering = true,
                    isFullscreenVideo = if (!nextTrack.isVideo) false else it.isFullscreenVideo,
                    errorMessage = null
                )
            }
            startLocalPlayback(nextTrack)
        } else {
            stopProgressTicker()
            _uiState.update { it.copy(isPlaying = false) }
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
        val existing = mediaControllerFuture
        if (existing != null) {
            if (!existing.isDone) return
            val controller = runCatching { existing.get() }.getOrNull()
            if (!existing.isCancelled && controller != null && controller.isConnected) {
                return
            }
            runCatching { MediaController.releaseFuture(existing) }
            mediaControllerFuture = null
        }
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

    private fun scheduleBackgroundCrossfadeIfNeeded() {
        crossfadeWakeJob?.cancel()
        crossfadeWakeJob = null
        val state = _uiState.value
        val cfSec = state.crossfadeSeconds
        val track = state.currentTrack
        val player = exoPlayer ?: return
        if (cfSec <= 0 || track == null || !track.isLocal || track.isVideo || !state.queueState.hasNext) return
        if (state.queueState.repeatMode == RepeatMode.ONE) return
        val dur = player.duration.takeIf { it > 0L } ?: state.durationMs
        if (dur <= (cfSec + 4) * 1_000L) return
        val pos = player.currentPosition.coerceAtLeast(0L)
        val wakeInMs = (dur - pos - cfSec * 1_000L - 300L).coerceAtLeast(0L)
        crossfadeWakeJob = mainScope.launch {
            if (wakeInMs > 0L) delay(wakeInMs)
            // Solo activa el bucle breve de los últimos segundos de la canción para el crossfade
            if (!uiVisible && exoPlayer?.isPlaying == true) {
                startProgressTicker()
            }
        }
    }

    private fun startProgressTicker() {
        if (progressJob?.isActive == true) return
        progressJob = mainScope.launch {
            while (isActive) {
                val player = exoPlayer ?: break
                val pos = player.currentPosition.coerceAtLeast(0L)
                val dur = player.duration.takeIf { it > 0L } ?: _uiState.value.durationMs
                val state = _uiState.value
                // Solo emitir al flujo aislado de posición para evitar recomponer YtDwRoot cada 500 ms
                _playbackPositionMs.value = pos
                if (dur != state.durationMs) {
                    _uiState.update { it.copy(durationMs = dur) }
                }

                // Transición suave (crossfade) entre pistas locales de audio cuando está configurada
                val cfSec = state.crossfadeSeconds
                val track = state.currentTrack
                if (cfSec > 0 &&
                    track != null &&
                    track.isLocal &&
                    !track.isVideo &&
                    dur > (cfSec + 4) * 1_000L &&
                    state.queueState.hasNext &&
                    state.queueState.repeatMode != RepeatMode.ONE &&
                    state.sleepTimer.mode != SleepTimerMode.END_OF_TRACK &&
                    !(state.sleepTimer.mode == SleepTimerMode.COUNTDOWN && currentSleepRemainingSeconds() <= 4L)
                ) {
                    val remainingMs = dur - pos
                    val cfWindowMs = cfSec * 1_000L
                    if (remainingMs in 1L..cfWindowMs) {
                        val ratio = (remainingMs.toFloat() / cfWindowMs.toFloat()).coerceIn(0.08f, 1f)
                        player.volume = ratio
                        if (remainingMs <= 350L && crossfadeTriggeredTrackId != track.id) {
                            crossfadeTriggeredTrackId = track.id
                            val nextQueue = state.queueState.next(fromAutoComplete = true)
                            val nextTrack = nextQueue.currentTrack
                            if (nextQueue.orderPosition != state.queueState.orderPosition && nextTrack != null) {
                                _playbackSessionToken.value += 1L
                                _playbackPositionMs.value = 0L
                                _uiState.update {
                                    it.copy(
                                        queueState = nextQueue,
                                        currentTrack = nextTrack,
                                        positionMs = 0L,
                                        durationMs = 0L,
                                        videoWidth = 0,
                                        videoHeight = 0,
                                        errorMessage = null
                                    )
                                }
                                if (!uiVisible) {
                                    stopProgressTicker()
                                }
                                startLocalPlayback(nextTrack, softFadeIn = true)
                                if (!uiVisible) break
                            }
                        }
                    }
                }
                delay(if (cfSec > 0 && dur > 0L && (dur - pos) <= (cfSec + 2) * 1_000L) 250L else 500L)
            }
        }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }

    companion object {
        internal fun shouldEnableAudioOffload(
            track: PlayableTrack?,
            eq: AudioEqualizerPreset,
            speed: Float,
            crossfadeSec: Int
        ): Boolean = track != null &&
            track.isLocal &&
            !track.isVideo &&
            eq == AudioEqualizerPreset.NORMAL &&
            kotlin.math.abs(speed - 1.0f) < 0.01f &&
            crossfadeSec == 0
    }
}
