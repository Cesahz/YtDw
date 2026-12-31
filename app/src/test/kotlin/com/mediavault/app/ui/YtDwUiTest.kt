package com.mediavault.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import com.mediavault.app.data.AccentPalette
import com.mediavault.app.data.BackgroundStyle
import com.mediavault.app.data.ThemeMode
import com.mediavault.app.data.VaultFolderInfo
import com.mediavault.app.data.VaultMediaItem
import com.mediavault.app.data.VaultSortOrder
import com.mediavault.app.engine.EnginePhase
import com.mediavault.app.engine.EngineState
import com.mediavault.app.player.AudioEqualizerPreset
import com.mediavault.app.player.PlayerUiState
import com.mediavault.app.ui.components.ActiveTransferBar
import com.mediavault.app.ui.screens.DuplicateConflictDialog
import com.mediavault.app.ui.screens.HomeScreen
import com.mediavault.app.ui.screens.MiniPlayerBar
import com.mediavault.app.ui.screens.PlayerOverlay
import com.mediavault.app.ui.screens.QueueScreen
import com.mediavault.app.ui.screens.ReplaceTrackVersionSheet
import com.mediavault.app.ui.screens.SettingsScreen
import com.mediavault.app.ui.screens.VaultScreen
import com.mediavault.app.ui.theme.MediaVaultTheme
import com.mediavault.app.update.AppUpdatePhase
import com.mediavault.app.update.AppUpdateState
import com.mediavault.core.library.DuplicateFileGroup
import com.mediavault.core.library.FolderDuplicateReport
import com.mediavault.core.library.FolderFileCandidate
import com.mediavault.core.model.AudioFormat
import com.mediavault.core.model.ClipRange
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.model.MediaMode
import com.mediavault.core.player.PlayableTrack
import com.mediavault.core.player.PlaybackQueueState
import com.mediavault.core.queue.DownloadStatus
import com.mediavault.core.queue.DownloadTask
import com.mediavault.core.search.SearchResult
import com.mediavault.core.storage.DuplicateAction
import com.mediavault.core.storage.DuplicateConflict
import com.mediavault.core.storage.IndexedMediaRecord
import com.mediavault.core.storage.PendingDownloadCandidate
import com.mediavault.core.update.AppReleaseInfo
import com.mediavault.core.update.ChangelogEntry
import com.mediavault.core.update.ChangelogSection
import com.mediavault.core.update.SemanticVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-w411dp-h915dp-xxhdpi")
class YtDwUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun homeScreenRendersTwoCardsAndOpensOptionsSheet() {
        var currentConfig by mutableStateOf(DownloadConfig(mode = MediaMode.AUDIO, audioFormat = AudioFormat.M4A))

        composeRule.setContent {
            MediaVaultTheme(themeMode = ThemeMode.OLED_DARK) {
                HomeScreen(
                    urlInput = "https://youtu.be/dQw4w9WgXcQ",
                    config = currentConfig,
                    engineState = EngineState(phase = EnginePhase.READY, ytdlpVersion = "2026.11.23", ffmpegReady = true),
                    appUpdateState = AppUpdateState(currentVersion = "0.2.0"),
                    tasks = emptyList(),
                    vaultItemCount = 3,
                    foldersForMode = listOf(
                        VaultFolderInfo(
                            mode = MediaMode.AUDIO,
                            name = "Música",
                            path = "/Download/media/audio/Música",
                            itemCount = 3,
                            totalBytes = 12_000_000L,
                            hasPlaylistM3u8 = true
                        )
                    ),
                    hasStoragePermission = true,
                    onUrlChange = {},
                    onUpdateConfig = { transform -> currentConfig = transform(currentConfig) },
                    onEnqueue = {},
                    onCreateFolder = { _, _ -> },
                    onRequestStoragePermission = {},
                    onOpenUpdates = {},
                    onOpenQueue = {},
                    onOpenVault = {}
                )
            }
        }

        composeRule.onNodeWithText("YTDW").assertIsDisplayed()
        composeRule.onNodeWithText("Buscar en YouTube").assertIsDisplayed()
        composeRule.onNodeWithText("Enlace directo o playlist").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("YouTube detectado • 1 enlace válido").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Calidad y carpeta").performScrollTo().assertIsDisplayed()

        // Abrir hoja modal de opciones y seleccionar OPUS
        composeRule.onNodeWithText("Calidad y carpeta").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Opciones de descarga").assertIsDisplayed()
        composeRule.onNodeWithText("MP3").assertIsDisplayed()
        composeRule.onNode(hasText("OPUS") and hasClickAction())
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()

        assertEquals(AudioFormat.OPUS, currentConfig.audioFormat)
    }

    @Test
    fun homeScreenDisplaysSearchResultsAndPlaylistBadge() {
        var playedId: String? = null
        val sampleResult = SearchResult(
            videoId = "fregObNcHC8",
            title = "Nirvana - The Man Who Sold The World",
            channelName = "Nirvana",
            durationLabel = "4:21",
            thumbnailUrl = "https://i.ytimg.com/vi/fregObNcHC8/hqdefault.jpg"
        )

        composeRule.setContent {
            MediaVaultTheme {
                HomeScreen(
                    urlInput = "https://www.youtube.com/playlist?list=PL1234567890",
                    searchQuery = "Nirvana unplugged",
                    searchResults = listOf(sampleResult),
                    config = DownloadConfig(),
                    engineState = EngineState(phase = EnginePhase.READY, ytdlpVersion = "2026.11.23"),
                    appUpdateState = AppUpdateState(currentVersion = "0.2.0"),
                    tasks = emptyList(),
                    vaultItemCount = 2,
                    foldersForMode = emptyList(),
                    hasStoragePermission = true,
                    onUrlChange = {},
                    onPlaySearchResult = { playedId = it.videoId },
                    onUpdateConfig = {},
                    onEnqueue = {},
                    onCreateFolder = { _, _ -> },
                    onRequestStoragePermission = {},
                    onOpenUpdates = {},
                    onOpenQueue = {},
                    onOpenVault = {}
                )
            }
        }

        composeRule.onNodeWithText("Nirvana - The Man Who Sold The World").assertIsDisplayed()
        composeRule.onNodeWithText("4:21").assertIsDisplayed()
        composeRule.onNodeWithText("Nirvana - The Man Who Sold The World").performClick()
        assertEquals("fregObNcHC8", playedId)

        composeRule.onNodeWithText("Playlist detectada • Se organizará en su carpeta")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("DESCARGAR PLAYLIST")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun duplicateConflictDialogAppliesWindowsStyleActionToRemaining() {
        var chosenAction: DuplicateAction? = null
        var appliedAll = false

        val conflict = DuplicateConflict(
            candidate = PendingDownloadCandidate(
                url = "https://www.youtube.com/watch?v=fregObNcHC8",
                videoId = "fregObNcHC8",
                title = "Nirvana - Unplugged",
                mode = MediaMode.AUDIO,
                targetFolder = "Rock Acústico"
            ),
            existing = IndexedMediaRecord(
                videoId = "fregObNcHC8",
                mode = MediaMode.AUDIO,
                title = "Nirvana - The Man Who Sold The World",
                folderName = "General",
                filePath = "/Download/media/audio/General/Nirvana.m4a"
            ),
            sameFolder = false
        )

        composeRule.setContent {
            MediaVaultTheme {
                DuplicateConflictDialog(
                    conflict = conflict,
                    totalRemaining = 3,
                    onResolve = { action, all ->
                        chosenAction = action
                        appliedAll = all
                    },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithText("Archivo duplicado (3 pendientes)").assertIsDisplayed()
        composeRule.onNodeWithText("Ya existe en: General").assertIsDisplayed()
        composeRule.onNodeWithText("Carpeta destino: Rock Acústico").assertIsDisplayed()
        composeRule.onNodeWithText("Aplicar a los 2 duplicado(s) restantes").performClick()
        composeRule.onNodeWithText("Copiar aquí (sin descargar)").performClick()

        assertEquals(DuplicateAction.COPY_LOCAL, chosenAction)
        assertTrue(appliedAll)
    }

    @Test
    fun homeScreenDisplaysOtaUpdateBannerWhenAvailable() {
        var openedUpdates = false
        val fakeRelease = AppReleaseInfo(
            tagName = "v1.1.0",
            version = SemanticVersion(1, 1, 0),
            title = "YtDw v1.1.0",
            releaseNotes = "Mejoras de estabilidad",
            apkDownloadUrl = "https://example.com/YtDw-v1.1.0-arm64-v8a.apk",
            apkFileName = "YtDw-v1.1.0-arm64-v8a.apk",
            apkSizeBytes = 72_000_000L,
            checksumsUrl = null,
            htmlUrl = "https://github.com/Cesahz/YtDw/releases/tag/v1.1.0",
            isPrerelease = false
        )

        composeRule.setContent {
            MediaVaultTheme {
                HomeScreen(
                    urlInput = "",
                    config = DownloadConfig(),
                    engineState = EngineState(phase = EnginePhase.READY, ytdlpVersion = "2026.11.23"),
                    appUpdateState = AppUpdateState(
                        phase = AppUpdatePhase.UPDATE_AVAILABLE,
                        currentVersion = "0.2.0",
                        release = fakeRelease
                    ),
                    tasks = emptyList(),
                    vaultItemCount = 0,
                    foldersForMode = emptyList(),
                    hasStoragePermission = true,
                    onUrlChange = {},
                    onUpdateConfig = {},
                    onEnqueue = {},
                    onCreateFolder = { _, _ -> },
                    onRequestStoragePermission = {},
                    onOpenUpdates = { openedUpdates = true },
                    onOpenQueue = {},
                    onOpenVault = {}
                )
            }
        }

        composeRule.onNodeWithText("Nueva versión v1.1.0").assertIsDisplayed()
        composeRule.onNodeWithText("Ver").performClick()
        assertTrue(openedUpdates)
    }

    @Test
    fun settingsScreenNavigatesFromAboutToOfflineChangelogs() {
        var currentSection by mutableStateOf(SettingsSection.ABOUT)
        val entries = listOf(
            ChangelogEntry(
                versionTag = "v0.2.0",
                semVer = SemanticVersion(0, 2, 0),
                title = "YtDw v0.2.0",
                summary = "Buscador nativo y reproductor integrado.",
                sections = listOf(
                    ChangelogSection(
                        heading = "Nuevas funciones",
                        items = listOf("Buscador nativo de YouTube", "Reproductor Media3")
                    )
                )
            )
        )

        composeRule.setContent {
            MediaVaultTheme {
                SettingsScreen(
                    section = currentSection,
                    config = DownloadConfig(),
                    themeMode = ThemeMode.OLED_DARK,
                    engineState = EngineState(phase = EnginePhase.READY, ytdlpVersion = "2026.11.23", ffmpegReady = true),
                    appUpdateState = AppUpdateState(currentVersion = "0.2.0"),
                    changelogs = entries,
                    githubRepo = "Cesahz/YtDw",
                    includePrereleases = false,
                    vaultRootPath = "/storage/emulated/0/Download/media",
                    freeStorageGb = 42.5,
                    hasStoragePermission = true,
                    onSelectSection = { currentSection = it },
                    onUpdateConfig = {},
                    onThemeChange = {},
                    onCheckAppUpdate = {},
                    onDownloadAndInstallAppUpdate = {},
                    onInstallDownloadedApk = {},
                    onSaveGithubRepo = {},
                    onTogglePrereleases = {},
                    onUpdateYtDlp = {},
                    onRepairSplitVideos = {},
                    onRequestStoragePermission = {}
                )
            }
        }

        composeRule.onNodeWithText("Acerca de YtDw").assertIsDisplayed()
        composeRule.onNodeWithText("Historial de cambios").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(SettingsSection.CHANGELOGS, currentSection)
        composeRule.onNodeWithText("v0.2.0").assertIsDisplayed()
        composeRule.onNodeWithText("Buscador nativo y reproductor integrado.").assertIsDisplayed()
        composeRule.onNodeWithText("• Buscador nativo de YouTube").assertIsDisplayed()
    }

    @Test
    fun settingsScreenNavigatesFromHubToUpdatesAndBack() {
        var currentSection by mutableStateOf(SettingsSection.HUB)
        var checkedUpdate = false

        composeRule.setContent {
            MediaVaultTheme {
                SettingsScreen(
                    section = currentSection,
                    config = DownloadConfig(),
                    themeMode = ThemeMode.OLED_DARK,
                    engineState = EngineState(phase = EnginePhase.READY, ytdlpVersion = "2026.11.23", ffmpegReady = true),
                    appUpdateState = AppUpdateState(currentVersion = "0.2.0"),
                    githubRepo = "Cesahz/YtDw",
                    includePrereleases = false,
                    vaultRootPath = "/storage/emulated/0/Download/media",
                    freeStorageGb = 42.5,
                    hasStoragePermission = true,
                    onSelectSection = { currentSection = it },
                    onUpdateConfig = {},
                    onThemeChange = {},
                    onCheckAppUpdate = { checkedUpdate = true },
                    onDownloadAndInstallAppUpdate = {},
                    onInstallDownloadedApk = {},
                    onSaveGithubRepo = {},
                    onTogglePrereleases = {},
                    onUpdateYtDlp = {},
                    onRepairSplitVideos = {},
                    onRequestStoragePermission = {}
                )
            }
        }

        composeRule.onNodeWithText("Ajustes").assertIsDisplayed()
        composeRule.onNodeWithText("Descargas").assertIsDisplayed()
        composeRule.onNodeWithText("Almacenamiento").assertIsDisplayed()
        composeRule.onNodeWithText("Actualizaciones").assertIsDisplayed()
        composeRule.onNodeWithText("Apariencia").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Acerca de YtDw").performScrollTo().assertIsDisplayed()

        // Navegar a sub-ventana de Actualizaciones
        composeRule.onNodeWithText("Actualizaciones").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Aplicación YtDw").assertIsDisplayed()
        composeRule.onNodeWithText("Motor de descargas").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Buscar actualización").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(checkedUpdate)

        // Volver al hub
        composeRule.onNodeWithContentDescription("Volver").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(SettingsSection.HUB, currentSection)
        composeRule.onNodeWithText("Ajustes").assertIsDisplayed()
    }

    @Test
    fun vaultScreenPlaysNativelyAndOpensActionSheetForItem() {
        var playedPath: String? = null
        var shuffledCount = 0
        var pinnedToggled: String? = null
        val sampleItem = VaultMediaItem(
            name = "Tema de prueba.m4a",
            path = "/storage/emulated/0/Download/media/audio/General/Tema de prueba.m4a",
            folderName = "General",
            mode = MediaMode.AUDIO,
            sizeBytes = 4_500_000L,
            lastModified = 1_700_000_000_000L
        )

        composeRule.setContent {
            MediaVaultTheme {
                VaultScreen(
                    libraryState = VaultLibraryUiState(
                        audioFolders = listOf(
                            VaultFolderInfo(
                                mode = MediaMode.AUDIO,
                                name = "General",
                                path = "/Download/media/audio/General",
                                itemCount = 1,
                                totalBytes = 4_500_000L,
                                hasPlaylistM3u8 = false
                            )
                        ),
                        items = listOf(sampleItem),
                        freeStorageGb = 12.4
                    ),
                    onPlayItem = { item, _ -> playedPath = item.path },
                    onShufflePlay = { shuffledCount = it.size },
                    onTogglePinFolder = { pinnedToggled = it },
                    onCreateFolder = { _, _ -> },
                    onMoveItem = { _, _ -> },
                    onDeleteItem = {},
                    onRebuildPlaylists = {}
                )
            }
        }

        // Nivel 1: Tarjetas de carpetas
        composeRule.onNodeWithText("Bóveda").assertIsDisplayed()
        composeRule.onNodeWithText("General").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Fijar carpeta General").performClick()
        assertEquals("General", pinnedToggled)

        // Entrar a la carpeta (Nivel 2)
        composeRule.onNodeWithText("General").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Tema de prueba.m4a").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Reproducir en aleatorio").performClick()
        assertEquals(1, shuffledCount)

        composeRule.onNodeWithText("Tema de prueba.m4a").performClick()
        assertEquals(sampleItem.path, playedPath)

        composeRule.onNodeWithContentDescription("Más opciones").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Reproducir en YtDw").assertIsDisplayed()
        composeRule.onNodeWithText("Abrir con otra app").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Mover a otra carpeta").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Copiar a otra carpeta").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Compartir").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Detalles del archivo").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Eliminar").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun vaultScreenDisplaysPinnedBadgeAndChangesSortOrder() {
        var currentSort by mutableStateOf(VaultSortOrder.RECENT)
        val folders = listOf(
            VaultFolderInfo(
                mode = MediaMode.AUDIO,
                name = "Rock",
                path = "/Download/media/audio/Rock",
                itemCount = 4,
                totalBytes = 16_000_000L,
                hasPlaylistM3u8 = true,
                latestModified = 1_700_000_000_000L
            ),
            VaultFolderInfo(
                mode = MediaMode.AUDIO,
                name = "Favoritas",
                path = "/Download/media/audio/Favoritas",
                itemCount = 2,
                totalBytes = 8_000_000L,
                hasPlaylistM3u8 = true,
                latestModified = 1_600_000_000_000L
            )
        )

        composeRule.setContent {
            MediaVaultTheme {
                VaultScreen(
                    libraryState = VaultLibraryUiState(
                        audioFolders = folders,
                        items = emptyList(),
                        freeStorageGb = 50.0
                    ),
                    pinnedFolders = setOf("Favoritas"),
                    sortOrder = currentSort,
                    onChangeSortOrder = { currentSort = it },
                    onCreateFolder = { _, _ -> },
                    onMoveItem = { _, _ -> },
                    onDeleteItem = {},
                    onRebuildPlaylists = {}
                )
            }
        }

        composeRule.onNodeWithText("Favoritas").assertIsDisplayed()
        composeRule.onNodeWithText("Fijada").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Ordenar Bóveda").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ordenar Bóveda").assertIsDisplayed()
        composeRule.onNode(hasText("Nombre A–Z") and hasClickAction())
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(VaultSortOrder.NAME_AZ, currentSort)
    }

    @Test
    fun activeTransferBarStartsCollapsedAndExpandsToOpenQueue() {
        var openedQueue = false
        val task = DownloadTask(
            id = "dl-1",
            url = "https://youtu.be/abc12345678",
            config = DownloadConfig(mode = MediaMode.AUDIO),
            status = DownloadStatus.DOWNLOADING,
            title = "Canción de prueba",
            progressPercent = 45f,
            speedLabel = "2.5MiB/s"
        )

        composeRule.setContent {
            MediaVaultTheme {
                ActiveTransferBar(
                    activeTask = task,
                    activeCount = 3,
                    onClick = { openedQueue = true },
                    isVisible = true
                )
            }
        }

        composeRule.onNodeWithText("Descargando (3)").assertIsDisplayed()
        composeRule.onNodeWithText("45%").assertIsDisplayed()

        // Expandir indicador desplegable
        composeRule.onNodeWithContentDescription("Expandir descargas").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Canción de prueba").assertIsDisplayed()
        composeRule.onNodeWithText("+2 tarea(s) más en cola").assertIsDisplayed()
        composeRule.onNodeWithText("Ver cola").performClick()
        assertTrue(openedQueue)
    }

    @Test
    fun audioPlayerOverlayDisplaysSpotifyLayoutAndOpensQueueSheet() {
        var movedPair: Pair<Int, Int>? = null
        val t1 = PlayableTrack("a1", "Wildflower", "Playlist 2026", "/a1.m4a", isLocal = true, isVideo = false, folderName = "Playlist 2026")
        val t2 = PlayableTrack("a2", "Daylight", "Playlist 2026", "/a2.m4a", isLocal = true, isVideo = false, folderName = "Playlist 2026")
        val state = PlayerUiState(
            queueState = PlaybackQueueState.fromTracks(listOf(t1, t2), startIndex = 0),
            currentTrack = t1,
            isPlaying = true,
            durationMs = 210_000L,
            isExpanded = true
        )

        composeRule.setContent {
            MediaVaultTheme {
                PlayerOverlay(
                    playerState = state,
                    exoPlayer = null,
                    onCollapse = {},
                    onClose = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onNext = {},
                    onPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onMoveQueueItem = { from, to -> movedPair = from to to },
                    onToggleFullscreen = {},
                    onSwitchOnlineMode = {}
                )
            }
        }

        composeRule.onNodeWithText("REPRODUCIENDO DESDE BÓVEDA").assertIsDisplayed()
        composeRule.onNodeWithText("Wildflower").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Pausar").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Cola de reproducción").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Cola de reproducción (2)").assertIsDisplayed()
        composeRule.onNodeWithText("Daylight").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Subir en la cola")
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(1 to 0, movedPair)
    }

    @Test
    fun miniPlayerBarRendersActiveTrackAndTriggersControls() {
        var expanded = false
        var toggled = false
        var closed = false
        val track = PlayableTrack(
            id = "track-1",
            title = "Sesión Unplugged",
            subtitle = "General",
            sourceUri = "/Download/media/audio/General/track.m4a",
            isLocal = true,
            isVideo = false
        )
        val state = PlayerUiState(
            queueState = PlaybackQueueState.fromTracks(listOf(track)),
            currentTrack = track,
            isPlaying = true,
            positionMs = 45_000L,
            durationMs = 180_000L,
            isExpanded = false
        )

        composeRule.setContent {
            MediaVaultTheme {
                MiniPlayerBar(
                    playerState = state,
                    onExpand = { expanded = true },
                    onTogglePlayPause = { toggled = true },
                    onNext = {},
                    onClose = { closed = true }
                )
            }
        }

        composeRule.onNodeWithText("Sesión Unplugged").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Pausar").performClick()
        assertTrue(toggled)
        composeRule.onNodeWithContentDescription("Cerrar reproductor").performClick()
        assertTrue(closed)
        composeRule.onNodeWithText("Sesión Unplugged").performClick()
        assertTrue(expanded)
    }

    @Test
    fun queueScreenRendersActiveTaskCard() {
        val activeTask = DownloadTask(
            id = "t1",
            url = "https://youtu.be/abc12345678",
            config = DownloadConfig(mode = MediaMode.AUDIO, audioFormat = AudioFormat.M4A),
            status = DownloadStatus.DOWNLOADING,
            title = "Sesión acústica en vivo",
            progressPercent = 48f,
            speedLabel = "3.4MiB/s",
            etaSeconds = 25L
        )

        composeRule.setContent {
            MediaVaultTheme {
                QueueScreen(
                    tasks = listOf(activeTask),
                    onCancel = {},
                    onRetry = {},
                    onClearFinished = {}
                )
            }
        }

        composeRule.onNodeWithText("Cola de descargas").assertIsDisplayed()
        composeRule.onNodeWithText("1 activa(s)").assertIsDisplayed()
        composeRule.onNodeWithText("Sesión acústica en vivo").assertIsDisplayed()
        composeRule.onNodeWithText("Descargando").assertIsDisplayed()
    }

    @Test
    fun queueScreenExpandsScrollableErrorDetailsAndRetriesInPlace() {
        var retriedId: String? = null
        val failedTask = DownloadTask(
            id = "t-err",
            url = "https://youtu.be/fregObNcHC8",
            config = DownloadConfig(mode = MediaMode.AUDIO, audioFormat = AudioFormat.M4A),
            status = DownloadStatus.FAILED,
            title = "Tema Acústico Oficial",
            errorMessage = "Error de conexión temporal",
            fullErrorLog = "WARNING: outdated\nERROR: Error de conexión temporal",
            attemptCount = 2,
            errorHistory = listOf("Intento 1: Timeout", "Intento 2: Error de conexión temporal")
        )

        composeRule.setContent {
            MediaVaultTheme {
                QueueScreen(
                    tasks = listOf(failedTask),
                    onCancel = {},
                    onRetry = { retriedId = it.id },
                    onClearFinished = {}
                )
            }
        }

        composeRule.onNodeWithText("Tema Acústico Oficial").assertIsDisplayed()
        composeRule.onNodeWithText("Error de conexión temporal").assertIsDisplayed()
        composeRule.onNodeWithText("Ver detalles").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ocultar detalles").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Reintentar").performClick()
        assertEquals("t-err", retriedId)
    }

    @Test
    fun storageSubScreenExposesCacheCleanupControl() {
        var cleared = false

        composeRule.setContent {
            MediaVaultTheme {
                SettingsScreen(
                    section = SettingsSection.STORAGE,
                    config = DownloadConfig(),
                    themeMode = ThemeMode.OLED_DARK,
                    engineState = EngineState(phase = EnginePhase.READY, ytdlpVersion = "2026.11.23", ffmpegReady = true),
                    appUpdateState = AppUpdateState(currentVersion = "0.2.0"),
                    githubRepo = "Cesahz/YtDw",
                    includePrereleases = false,
                    vaultRootPath = "/storage/emulated/0/Download/media",
                    freeStorageGb = 128.0,
                    cacheSizeBytes = 12_582_912L,
                    hasStoragePermission = true,
                    onSelectSection = {},
                    onUpdateConfig = {},
                    onThemeChange = {},
                    onCheckAppUpdate = {},
                    onDownloadAndInstallAppUpdate = {},
                    onInstallDownloadedApk = {},
                    onSaveGithubRepo = {},
                    onTogglePrereleases = {},
                    onUpdateYtDlp = {},
                    onRepairSplitVideos = {},
                    onClearCache = { cleared = true },
                    onRequestStoragePermission = {}
                )
            }
        }

        composeRule.onNodeWithText("Caché y residuos").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Limpiar caché y temporales").performScrollTo().performClick()
        assertTrue(cleared)
    }

    @Test
    fun homeScreenDisplaysAutocompleteSuggestionsWhileTyping() {
        var chosenSuggestion: String? = null

        composeRule.setContent {
            MediaVaultTheme {
                HomeScreen(
                    urlInput = "",
                    searchQuery = "nirvana",
                    searchSuggestions = listOf("nirvana unplugged", "nirvana smells like teen spirit"),
                    config = DownloadConfig(),
                    engineState = EngineState(phase = EnginePhase.READY, ytdlpVersion = "2026.11.23"),
                    appUpdateState = AppUpdateState(currentVersion = "0.2.0"),
                    tasks = emptyList(),
                    vaultItemCount = 0,
                    foldersForMode = emptyList(),
                    hasStoragePermission = true,
                    onUrlChange = {},
                    onSelectSuggestion = { chosenSuggestion = it },
                    onUpdateConfig = {},
                    onEnqueue = {},
                    onCreateFolder = { _, _ -> },
                    onRequestStoragePermission = {},
                    onOpenUpdates = {},
                    onOpenQueue = {},
                    onOpenVault = {}
                )
            }
        }

        composeRule.onNodeWithText("nirvana unplugged").assertIsDisplayed()
        composeRule.onNodeWithText("nirvana smells like teen spirit").assertIsDisplayed()
        composeRule.onNodeWithText("nirvana unplugged").performClick()
        assertEquals("nirvana unplugged", chosenSuggestion)
    }

    @Test
    fun videoPlayerOverlayMatchesYouTubeLayoutWithoutShuffleAndOpensDownloadSheet() {
        var downloadedMode: MediaMode? = null
        val videoTrack = PlayableTrack(
            id = "online_fregObNcHC8_v",
            title = "Nirvana - The Man Who Sold The World",
            subtitle = "Nirvana • 3:38",
            sourceUri = "https://cdn.example/video720",
            isLocal = false,
            isVideo = true,
            originalUrl = "https://www.youtube.com/watch?v=fregObNcHC8",
            videoId = "fregObNcHC8"
        )
        val related = SearchResult(
            videoId = "jVBVZ_v61O8",
            title = "Pearl Jam - Black (MTV Unplugged)",
            channelName = "Pearl Jam",
            durationLabel = "5:30",
            thumbnailUrl = "https://i.ytimg.com/vi/jVBVZ_v61O8/hqdefault.jpg"
        )
        val state = PlayerUiState(
            queueState = PlaybackQueueState.fromTracks(listOf(videoTrack)),
            currentTrack = videoTrack,
            selectedVideoHeight = 720,
            availableVideoQualities = listOf(1080, 720, 480, 360),
            relatedVideos = listOf(related),
            isPlaying = false,
            durationMs = 218_000L,
            isExpanded = true
        )

        composeRule.setContent {
            MediaVaultTheme {
                PlayerOverlay(
                    playerState = state,
                    exoPlayer = null,
                    downloadConfig = DownloadConfig(mode = MediaMode.AUDIO),
                    onCollapse = {},
                    onClose = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onNext = {},
                    onPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleFullscreen = {},
                    onSwitchOnlineMode = {},
                    onDownloadOnlineWithConfig = { _, cfg -> downloadedMode = cfg.mode }
                )
            }
        }

        // Video suelto en línea NO muestra botón de modo aleatorio
        assertEquals(0, composeRule.onAllNodesWithContentDescription("Modo aleatorio").fetchSemanticsNodes().size)
        composeRule.onNodeWithContentDescription("Retroceder 10 segundos").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Adelantar 10 segundos").assertIsDisplayed()
        composeRule.onNodeWithText("Solo audio").assertIsDisplayed()
        composeRule.onNodeWithText("Calidad 720p").assertIsDisplayed()
        composeRule.onNodeWithText("A continuación").assertIsDisplayed()
        composeRule.onNodeWithText("Pearl Jam - Black (MTV Unplugged)").assertIsDisplayed()

        // Tocar Descargar discreto abre la hoja completa de opciones (calidad/formato/carpeta)
        composeRule.onNodeWithText("Descargar").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Guardar en Bóveda").assertIsDisplayed()
        composeRule.onNode(hasText("Descargar ahora") and hasClickAction())
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(MediaMode.AUDIO, downloadedMode)
    }

    @Test
    fun queueScreenAllowsOpeningCompletedTaskDirectly() {
        var openedId: String? = null
        val completed = DownloadTask(
            id = "done-1",
            url = "https://youtu.be/fregObNcHC8",
            config = DownloadConfig(mode = MediaMode.VIDEO),
            status = DownloadStatus.COMPLETED,
            title = "Nirvana - Unplugged"
        )

        composeRule.setContent {
            MediaVaultTheme {
                QueueScreen(
                    tasks = listOf(completed),
                    onCancel = {},
                    onRetry = {},
                    onOpenCompletedTask = { openedId = it.id },
                    onClearFinished = {}
                )
            }
        }

        composeRule.onNodeWithText("Toca para reproducir").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Reproducir descarga").performClick()
        assertEquals("done-1", openedId)
    }

    @Test
    fun downloadsSubScreenExposesGlobalQualityPreferences() {
        var currentConfig by mutableStateOf(DownloadConfig())

        composeRule.setContent {
            MediaVaultTheme {
                SettingsScreen(
                    section = SettingsSection.DOWNLOADS,
                    config = currentConfig,
                    themeMode = ThemeMode.OLED_DARK,
                    engineState = EngineState(phase = EnginePhase.READY, ytdlpVersion = "2026.11.23"),
                    appUpdateState = AppUpdateState(currentVersion = "0.2.0"),
                    githubRepo = "Cesahz/YtDw",
                    includePrereleases = false,
                    vaultRootPath = "/storage/emulated/0/Download/media",
                    freeStorageGb = 100.0,
                    hasStoragePermission = true,
                    onSelectSection = {},
                    onUpdateConfig = { currentConfig = it(currentConfig) },
                    onThemeChange = {},
                    onCheckAppUpdate = {},
                    onDownloadAndInstallAppUpdate = {},
                    onInstallDownloadedApk = {},
                    onSaveGithubRepo = {},
                    onTogglePrereleases = {},
                    onUpdateYtDlp = {},
                    onRepairSplitVideos = {},
                    onRequestStoragePermission = {}
                )
            }
        }

        composeRule.onNodeWithText("Calidad y formato predeterminados").assertIsDisplayed()
        composeRule.onNodeWithText("Resolución de video MP4").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("1080p").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1080, currentConfig.videoQuality.maxHeight)
    }

    @Test
    fun bovedaVideoPlayerDisplaysReorderableQueueAndTriggersMove() {
        var movedPair: Pair<Int, Int>? = null
        val t1 = PlayableTrack("p1", "Video Uno", "General", "/v1.mp4", isLocal = true, isVideo = true)
        val t2 = PlayableTrack("p2", "Video Dos", "General", "/v2.mp4", isLocal = true, isVideo = true)
        val state = PlayerUiState(
            queueState = PlaybackQueueState.fromTracks(listOf(t1, t2), startIndex = 0),
            currentTrack = t1,
            isPlaying = false,
            durationMs = 120_000L,
            isExpanded = true
        )

        composeRule.setContent {
            MediaVaultTheme {
                PlayerOverlay(
                    playerState = state,
                    exoPlayer = null,
                    onCollapse = {},
                    onClose = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onNext = {},
                    onPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onMoveQueueItem = { from, to -> movedPair = from to to },
                    onToggleFullscreen = {},
                    onSwitchOnlineMode = {}
                )
            }
        }

        composeRule.onNodeWithText("Cola de reproducción (2)").assertIsDisplayed()
        composeRule.onNodeWithText("Video Dos").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Subir en la cola").performClick()
        assertEquals(1 to 0, movedPair)
    }

    @Test
    fun vaultScreenSupportsLongPressMultiSelectAndBatchMove() {
        var movedCount = 0
        var movedTarget: String? = null
        val item1 = VaultMediaItem(
            mode = MediaMode.AUDIO,
            folderName = "General",
            name = "Pista Uno.m4a",
            path = "/Download/media/audio/General/Pista Uno.m4a",
            sizeBytes = 3_000_000L,
            lastModified = 1_700_000_000_000L
        )
        val item2 = VaultMediaItem(
            mode = MediaMode.AUDIO,
            folderName = "General",
            name = "Pista Dos.m4a",
            path = "/Download/media/audio/General/Pista Dos.m4a",
            sizeBytes = 4_000_000L,
            lastModified = 1_700_000_100_000L
        )

        composeRule.setContent {
            MediaVaultTheme {
                VaultScreen(
                    libraryState = VaultLibraryUiState(
                        audioFolders = listOf(
                            VaultFolderInfo(MediaMode.AUDIO, "General", "/audio/General", 2, 7_000_000L, true),
                            VaultFolderInfo(MediaMode.AUDIO, "Favoritas", "/audio/Favoritas", 0, 0L, false)
                        ),
                        items = listOf(item1, item2),
                        freeStorageGb = 80.0
                    ),
                    onMoveItems = { batch, target ->
                        movedCount = batch.size
                        movedTarget = target
                    },
                    onCreateFolder = { _, _ -> },
                    onMoveItem = { _, _ -> },
                    onDeleteItem = {},
                    onRebuildPlaylists = {}
                )
            }
        }

        // Abrir carpeta General y activar selección múltiple por pulsación larga
        composeRule.onNodeWithText("General").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Pista Uno.m4a").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1 seleccionado(s)").assertIsDisplayed()

        // Seleccionar todo y mover lote a Favoritas
        composeRule.onNodeWithContentDescription("Seleccionar todo").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("2 seleccionado(s)").assertIsDisplayed()
        composeRule.onNodeWithText("Mover").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Mover 2 archivo(s)").assertIsDisplayed()
        composeRule.onNodeWithText("Favoritas").performClick()
        composeRule.waitForIdle()

        assertEquals(2, movedCount)
        assertEquals("Favoritas", movedTarget)
    }

    @Test
    fun audioPlayerOpensSleepTimerSheetWithMultipleOptions() {
        var selectedMinutes = 0
        var endOfTrackSelected = false
        val track = PlayableTrack("a1", "Daylight", "Playlist", "/a1.m4a", isLocal = true, isVideo = false, folderName = "Playlist")
        val state = PlayerUiState(
            queueState = PlaybackQueueState.fromTracks(listOf(track), startIndex = 0),
            currentTrack = track,
            isPlaying = true,
            durationMs = 180_000L,
            isExpanded = true
        )

        composeRule.setContent {
            MediaVaultTheme {
                PlayerOverlay(
                    playerState = state,
                    exoPlayer = null,
                    onCollapse = {},
                    onClose = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onNext = {},
                    onPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleFullscreen = {},
                    onSwitchOnlineMode = {},
                    onSetSleepTimerMinutes = { selectedMinutes = it },
                    onSetSleepTimerEndOfTrack = { endOfTrackSelected = true }
                )
            }
        }

        composeRule.onNodeWithContentDescription("Temporizador de apagado").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Temporizador de apagado").assertIsDisplayed()
        composeRule.onNodeWithText("Al finalizar esta pista").assertIsDisplayed()
        composeRule.onNode(hasText("15 min") and hasClickAction())
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(15, selectedMinutes)

        // Abrir nuevamente y probar "Al finalizar esta pista"
        composeRule.onNodeWithContentDescription("Temporizador de apagado").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Al finalizar esta pista") and hasClickAction())
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertTrue(endOfTrackSelected)
    }

    @Test
    fun audioPlayerOpensAudioToolsSheetAndChangesSpeedEqAndCrossfade() {
        var chosenSpeed = 1.0f
        var chosenEq = AudioEqualizerPreset.NORMAL
        var chosenCrossfade = 0
        val track = PlayableTrack("a1", "Daylight", "Playlist", "/a1.m4a", isLocal = true, isVideo = false, folderName = "Playlist")
        val state = PlayerUiState(
            queueState = PlaybackQueueState.fromTracks(listOf(track), startIndex = 0),
            currentTrack = track,
            isPlaying = true,
            durationMs = 180_000L,
            isExpanded = true
        )

        composeRule.setContent {
            MediaVaultTheme {
                PlayerOverlay(
                    playerState = state,
                    exoPlayer = null,
                    onCollapse = {},
                    onClose = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onNext = {},
                    onPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleFullscreen = {},
                    onSwitchOnlineMode = {},
                    onSetPlaybackSpeed = { chosenSpeed = it },
                    onSetEqualizerPreset = { chosenEq = it },
                    onSetCrossfadeSeconds = { chosenCrossfade = it }
                )
            }
        }

        composeRule.onNodeWithContentDescription("Ecualizador y velocidad").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Audio y ecualizador").assertIsDisplayed()
        composeRule.onNode(hasText("1.5x") and hasClickAction())
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNode(hasText("4 s") and hasClickAction())
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNode(hasText("Graves profundos") and hasClickAction())
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()

        assertEquals(1.5f, chosenSpeed)
        assertEquals(4, chosenCrossfade)
        assertEquals(AudioEqualizerPreset.BASS_BOOST, chosenEq)
    }

    @Test
    fun vaultScreenExposesPlayNextAndEnqueueActions() {
        var playNextCount = 0
        var enqueuedCount = 0
        val sampleItem = VaultMediaItem(
            mode = MediaMode.AUDIO,
            folderName = "General",
            name = "Tema Acústico.m4a",
            path = "/Download/media/audio/General/Tema Acústico.m4a",
            sizeBytes = 3_800_000L,
            lastModified = 1_700_000_000_000L
        )

        composeRule.setContent {
            MediaVaultTheme {
                VaultScreen(
                    libraryState = VaultLibraryUiState(
                        audioFolders = listOf(
                            VaultFolderInfo(MediaMode.AUDIO, "General", "/audio/General", 1, 3_800_000L, true)
                        ),
                        items = listOf(sampleItem),
                        freeStorageGb = 50.0
                    ),
                    onPlayNextItems = { playNextCount = it.size },
                    onEnqueueItems = { enqueuedCount = it.size },
                    onCreateFolder = { _, _ -> },
                    onMoveItem = { _, _ -> },
                    onDeleteItem = {},
                    onRebuildPlaylists = {}
                )
            }
        }

        composeRule.onNodeWithText("General").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Más opciones").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Reproducir a continuación").assertIsDisplayed()
        composeRule.onNodeWithText("Añadir a la cola").assertIsDisplayed()
        composeRule.onNode(hasText("Reproducir a continuación") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(1, playNextCount)

        composeRule.onNodeWithContentDescription("Más opciones").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Añadir a la cola") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(1, enqueuedCount)
    }

    @Test
    fun aboutSubScreenShowsMadeByCesahzGplV3AndExportsDiagnostics() {
        var exported = false

        composeRule.setContent {
            MediaVaultTheme {
                SettingsScreen(
                    section = SettingsSection.ABOUT,
                    config = DownloadConfig(),
                    themeMode = ThemeMode.OLED_DARK,
                    engineState = EngineState(phase = EnginePhase.READY, ytdlpVersion = "2026.11.29"),
                    appUpdateState = AppUpdateState(currentVersion = "0.3.0-rc.1"),
                    githubRepo = "Cesahz/YtDw",
                    includePrereleases = false,
                    vaultRootPath = "/storage/emulated/0/Download/YtDw",
                    freeStorageGb = 95.0,
                    hasStoragePermission = true,
                    onSelectSection = {},
                    onUpdateConfig = {},
                    onThemeChange = {},
                    onCheckAppUpdate = {},
                    onDownloadAndInstallAppUpdate = {},
                    onInstallDownloadedApk = {},
                    onSaveGithubRepo = {},
                    onTogglePrereleases = {},
                    onUpdateYtDlp = {},
                    onRepairSplitVideos = {},
                    onRequestStoragePermission = {},
                    onExportDiagnostics = { exported = true }
                )
            }
        }

        composeRule.onNodeWithText("Made by Cesahz").assertIsDisplayed()
        composeRule.onNodeWithText("Licencia: GNU GPLv3 (código abierto)").assertIsDisplayed()
        composeRule.onNodeWithText("Exportar reporte de diagnóstico").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(exported)
    }

    @Test
    fun videoPlayerOverlayOpensClipTrimmerAndSubmitsOnlineClip() {
        var submittedClip: ClipRange? = null
        var submittedMode: MediaMode? = null
        val videoTrack = PlayableTrack(
            id = "online_vod_1",
            title = "Directo Twitch - Mejor Momento",
            subtitle = "Twitch • 2:10:00",
            sourceUri = "https://cdn.example/vod.m3u8",
            isLocal = false,
            isVideo = true,
            originalUrl = "https://www.twitch.tv/videos/123456789"
        )
        val state = PlayerUiState(
            queueState = PlaybackQueueState.fromTracks(listOf(videoTrack)),
            currentTrack = videoTrack,
            isPlaying = false,
            durationMs = 180_000L,
            isExpanded = true
        )

        composeRule.setContent {
            MediaVaultTheme {
                PlayerOverlay(
                    playerState = state,
                    exoPlayer = null,
                    onCollapse = {},
                    onClose = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onNext = {},
                    onPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleFullscreen = {},
                    onSwitchOnlineMode = {},
                    onDownloadOnlineClip = { _, mode, range ->
                        submittedMode = mode
                        submittedClip = range
                    }
                )
            }
        }

        composeRule.onNodeWithText("Recortar clip").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Probar corte en bucle").assertIsDisplayed()
        composeRule.onNode(hasText("Descargar clip") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()

        assertEquals(MediaMode.VIDEO, submittedMode)
        assertTrue((submittedClip?.durationSeconds ?: 0L) > 0L)
    }

    @Test
    fun vaultScreenClipsFilterAndLocalTrimActionSheetWork() {
        var trimmedItemName: String? = null
        var trimmedKeepOriginal: Boolean? = null
        val fullSong = VaultMediaItem(
            mode = MediaMode.AUDIO,
            folderName = "General",
            name = "Cancion Completa.m4a",
            path = "/Download/YtDw/audio/General/Cancion Completa.m4a",
            sizeBytes = 5_000_000L,
            lastModified = 1_700_000_000_000L,
            isClip = false
        )
        val savedClip = VaultMediaItem(
            mode = MediaMode.VIDEO,
            folderName = "Clips",
            name = "Momento Epico.mp4",
            path = "/Download/YtDw/clips/video/Momento Epico.mp4",
            sizeBytes = 2_200_000L,
            lastModified = 1_700_000_200_000L,
            isClip = true
        )

        composeRule.setContent {
            MediaVaultTheme {
                VaultScreen(
                    libraryState = VaultLibraryUiState(
                        audioFolders = listOf(
                            VaultFolderInfo(MediaMode.AUDIO, "General", "/Download/YtDw/audio/General", 1, 5_000_000L, true)
                        ),
                        videoFolders = listOf(
                            VaultFolderInfo(MediaMode.VIDEO, "Clips", "/Download/YtDw/clips/video", 1, 2_200_000L, false)
                        ),
                        items = listOf(fullSong, savedClip),
                        freeStorageGb = 75.0
                    ),
                    onTrimLocalItem = { item, _, keepOriginal ->
                        trimmedItemName = item.name
                        trimmedKeepOriginal = keepOriginal
                    },
                    onCreateFolder = { _, _ -> },
                    onMoveItem = { _, _ -> },
                    onDeleteItem = {},
                    onRebuildPlaylists = {}
                )
            }
        }

        // Filtro Clips muestra directamente los clips guardados sin capa intermedia de carpetas
        composeRule.onAllNodesWithText("Clips")[0].performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Momento Epico.mp4").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Cancion Completa.m4a").fetchSemanticsNodes().size)

        // Abrir opciones ⋮ y lanzar Recortar clip en modo local
        composeRule.onNodeWithContentDescription("Más opciones").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Recortar clip") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Conservar archivo original").assertIsDisplayed()
        composeRule.onNode(hasText("Crear clip en Bóveda") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()

        assertEquals("Momento Epico.mp4", trimmedItemName)
        assertEquals(true, trimmedKeepOriginal)
    }

    @Test
    fun queueScreenDisplaysPreparingPhaseMegabytesAndCopyLogButton() {
        val preparingTask = DownloadTask(
            id = "prep-1",
            url = "https://www.twitch.tv/videos/123456",
            config = DownloadConfig(mode = MediaMode.VIDEO),
            status = DownloadStatus.DOWNLOADING,
            title = "Directo Twitch",
            progressPercent = 0f,
            hasStartedTransfer = false,
            stageLabel = "Conectando con el servidor..."
        )
        val activeMbTask = DownloadTask(
            id = "dl-2",
            url = "https://youtu.be/abc123",
            config = DownloadConfig(mode = MediaMode.AUDIO),
            status = DownloadStatus.DOWNLOADING,
            title = "Sesión Acústica",
            progressPercent = 36f,
            speedLabel = "4.2MiB/s",
            etaSeconds = 8L,
            downloadedBytes = 18L * 1024L * 1024L,
            totalBytes = 50L * 1024L * 1024L,
            hasStartedTransfer = true,
            stageLabel = "Descargando"
        )
        val failedTask = DownloadTask(
            id = "err-3",
            url = "https://www.twitch.tv/videos/999",
            config = DownloadConfig(mode = MediaMode.VIDEO),
            status = DownloadStatus.FAILED,
            title = "Stream Caído",
            errorMessage = "Sin conexión con el servidor",
            fullErrorLog = "ERROR: Unable to download webpage"
        )

        composeRule.setContent {
            MediaVaultTheme {
                QueueScreen(
                    tasks = listOf(preparingTask, activeMbTask, failedTask),
                    onCancel = {},
                    onRetry = {},
                    onClearFinished = {}
                )
            }
        }

        // Fase inicial animada sin 0% congelado
        composeRule.onNodeWithText("Conectando con el servidor...").assertIsDisplayed()
        composeRule.onNodeWithText("Preparando...").assertIsDisplayed()
        // Tamaño en MB reales durante descarga activa
        val expectedMb = "${"%.1f".format(18.0)} / ${"%.1f".format(50.0)} MB"
        composeRule.onNodeWithText("36% • $expectedMb • 4.2MiB/s • Restante: 00:08").assertIsDisplayed()
        // Detalle de error con botón Copiar registro
        composeRule.onNodeWithText("Ver detalles").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Copiar registro").assertIsDisplayed()
    }

    @Test
    fun appearanceSubScreenSwitchesAccentColorWheelAndBackgroundStyle() {
        var chosenAccent = AccentPalette.DEFAULT_ACCENT_ARGB
        var chosenStyle = BackgroundStyle.RIBBONS

        composeRule.setContent {
            MediaVaultTheme {
                SettingsScreen(
                    section = SettingsSection.APPEARANCE,
                    config = DownloadConfig(),
                    themeMode = ThemeMode.OLED_DARK,
                    accentColorArgb = chosenAccent,
                    backgroundStyle = chosenStyle,
                    reduceAnimations = true,
                    engineState = EngineState(phase = EnginePhase.READY, ytdlpVersion = "2026.11.29"),
                    appUpdateState = AppUpdateState(currentVersion = "0.3.0-rc.4"),
                    githubRepo = "Cesahz/YtDw",
                    includePrereleases = false,
                    vaultRootPath = "/storage/emulated/0/Download/YtDw",
                    freeStorageGb = 90.0,
                    hasStoragePermission = true,
                    onSelectSection = {},
                    onUpdateConfig = {},
                    onThemeChange = {},
                    onAccentColorChange = { chosenAccent = it },
                    onBackgroundStyleChange = { chosenStyle = it },
                    onCheckAppUpdate = {},
                    onDownloadAndInstallAppUpdate = {},
                    onInstallDownloadedApk = {},
                    onSaveGithubRepo = {},
                    onTogglePrereleases = {},
                    onUpdateYtDlp = {},
                    onRepairSplitVideos = {},
                    onRequestStoragePermission = {}
                )
            }
        }

        composeRule.onNodeWithText("Púrpura").performClick()
        composeRule.waitForIdle()
        assertEquals(0xFFA855F7.toInt(), chosenAccent)

        composeRule.onNodeWithText("Personalizar con esfera de color").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ocultar esfera de color").assertIsDisplayed()

        composeRule.onNodeWithText("Burbujas").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(BackgroundStyle.BUBBLES, chosenStyle)
    }

    @Test
    fun playerDownloadSheetExposesInlineNewFolderButton() {
        val videoTrack = PlayableTrack(
            id = "online_vid_folder",
            title = "Directo Twitch",
            subtitle = "Twitch • 1:00:00",
            sourceUri = "https://cdn.example/vod.m3u8",
            isLocal = false,
            isVideo = true,
            originalUrl = "https://www.twitch.tv/videos/123456"
        )
        val state = PlayerUiState(
            queueState = PlaybackQueueState.fromTracks(listOf(videoTrack)),
            currentTrack = videoTrack,
            isPlaying = false,
            durationMs = 3_600_000L,
            isExpanded = true
        )

        composeRule.setContent {
            MediaVaultTheme {
                PlayerOverlay(
                    playerState = state,
                    exoPlayer = null,
                    reduceAnimations = true,
                    downloadConfig = DownloadConfig(mode = MediaMode.VIDEO),
                    onCollapse = {},
                    onClose = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onNext = {},
                    onPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleFullscreen = {},
                    onSwitchOnlineMode = {}
                )
            }
        }

        composeRule.onNodeWithText("Descargar").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Nueva") and hasClickAction())
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Nombre de la nueva carpeta").assertIsDisplayed()
        composeRule.onNodeWithText("Crear").assertIsDisplayed()
    }

    @Test
    fun offlineAudioPlayerMenuExposesActionsDetailsMoveAndClipStudio() {
        var movedToFolder: String? = null
        var trimmedTrackId: String? = null
        val localTrack = PlayableTrack(
            id = "local_song_1",
            title = "Tema Acústico Local",
            subtitle = "General • 3:20",
            sourceUri = "/storage/emulated/0/Download/YtDw/audio/General/Tema Acústico Local.m4a",
            isLocal = true,
            isVideo = false,
            folderName = "General"
        )
        val state = PlayerUiState(
            queueState = PlaybackQueueState.fromTracks(listOf(localTrack)),
            currentTrack = localTrack,
            isPlaying = false,
            durationMs = 200_000L,
            isExpanded = true
        )

        composeRule.setContent {
            MediaVaultTheme {
                PlayerOverlay(
                    playerState = state,
                    exoPlayer = null,
                    reduceAnimations = true,
                    audioFolders = listOf(
                        VaultFolderInfo(MediaMode.AUDIO, "General", "/audio/General", 1, 3_000_000L, true),
                        VaultFolderInfo(MediaMode.AUDIO, "Favoritas", "/audio/Favoritas", 0, 0L, false)
                    ),
                    onCollapse = {},
                    onClose = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onNext = {},
                    onPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleFullscreen = {},
                    onSwitchOnlineMode = {},
                    onTrimLocalTrack = { track, _, _ -> trimmedTrackId = track.id },
                    onMoveLocalTrack = { _, target -> movedToFolder = target }
                )
            }
        }

        // Abrir menú ⋮ en reproductor offline
        composeRule.onNodeWithContentDescription("Más opciones de pista").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Recortar clip").assertIsDisplayed()
        composeRule.onNodeWithText("Compartir archivo").assertIsDisplayed()
        composeRule.onNodeWithText("Mover a otra carpeta").assertIsDisplayed()
        composeRule.onNodeWithText("Detalles del archivo").assertIsDisplayed()

        // Desplegar detalles inline (sin AlertDialog apilado)
        composeRule.onNode(hasText("Detalles del archivo") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Carpeta: General").performScrollTo().assertIsDisplayed()

        // Desplegar selector de carpeta y mover a Favoritas
        composeRule.onNode(hasText("Mover a otra carpeta") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Favoritas") and hasClickAction())
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals("Favoritas", movedToFolder)

        // Reabrir menú ⋮ y lanzar Clip Studio en pantalla completa para pista local
        composeRule.onNodeWithContentDescription("Más opciones de pista").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Recortar clip") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Crear clip en Bóveda") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals("local_song_1", trimmedTrackId)
    }

    @Test
    fun offlineVerticalVideoPlayerDisplaysOfflineOptionsAndClipAction() {
        val shortTrack = PlayableTrack(
            id = "local_short_1",
            title = "Clip TikTok Vertical",
            subtitle = "General • 0:45",
            sourceUri = "/storage/emulated/0/Download/YtDw/video/General/Clip TikTok Vertical.mp4",
            isLocal = true,
            isVideo = true,
            folderName = "General"
        )
        val state = PlayerUiState(
            queueState = PlaybackQueueState.fromTracks(listOf(shortTrack)),
            currentTrack = shortTrack,
            isPlaying = false,
            durationMs = 45_000L,
            videoWidth = 1080,
            videoHeight = 1920,
            isExpanded = true
        )

        assertTrue(state.isVerticalVideo)

        composeRule.setContent {
            MediaVaultTheme {
                PlayerOverlay(
                    playerState = state,
                    exoPlayer = null,
                    reduceAnimations = true,
                    onCollapse = {},
                    onClose = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onNext = {},
                    onPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleFullscreen = {},
                    onSwitchOnlineMode = {}
                )
            }
        }

        composeRule.onNodeWithContentDescription("Más opciones de pista").assertIsDisplayed()
        composeRule.onNodeWithText("Recortar clip").assertIsDisplayed()
    }

    @Test
    fun unifiedVideoStageSwitchesSmoothlyBetweenFullscreenAndNormalMode() {
        val videoTrack = PlayableTrack(
            id = "local_fs_1",
            title = "Video Vertical TikTok",
            subtitle = "General • 0:30",
            sourceUri = "/storage/emulated/0/Download/YtDw/video/General/Video Vertical TikTok.mp4",
            isLocal = true,
            isVideo = true,
            folderName = "General"
        )
        var fullscreen by mutableStateOf(true)

        composeRule.setContent {
            MediaVaultTheme {
                PlayerOverlay(
                    playerState = PlayerUiState(
                        queueState = PlaybackQueueState.fromTracks(listOf(videoTrack)),
                        currentTrack = videoTrack,
                        isPlaying = false,
                        durationMs = 30_000L,
                        videoWidth = 1080,
                        videoHeight = 1920,
                        isExpanded = true,
                        isFullscreenVideo = fullscreen
                    ),
                    exoPlayer = null,
                    reduceAnimations = true,
                    onCollapse = {},
                    onClose = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onNext = {},
                    onPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleFullscreen = { fullscreen = it },
                    onSwitchOnlineMode = {}
                )
            }
        }

        // En pantalla completa se muestra el botón para salir y no el panel inferior
        composeRule.onNodeWithContentDescription("Salir de pantalla completa").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Cola de reproducción (1)").fetchSemanticsNodes().size)

        // Salir de pantalla completa restaura el modo normal sobre el mismo stage unificado
        composeRule.onNodeWithContentDescription("Salir de pantalla completa").performClick()
        composeRule.waitForIdle()
        assertEquals(false, fullscreen)
        composeRule.onNodeWithText("Cola de reproducción (1)").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Más opciones de pista").assertIsDisplayed()
    }

    @Test
    fun homeScreenSegmentedModeSwitchTogglesBetweenSoloAudioAndVideoMp4() {
        var config by mutableStateOf(DownloadConfig(mode = MediaMode.AUDIO))

        composeRule.setContent {
            MediaVaultTheme {
                HomeScreen(
                    urlInput = "https://youtu.be/dQw4w9WgXcQ",
                    searchQuery = "",
                    searchResults = emptyList(),
                    recentSearches = emptyList(),
                    isSearching = false,
                    searchError = null,
                    isResolvingLinks = false,
                    config = config,
                    engineState = EngineState(phase = EnginePhase.READY, ytdlpVersion = "2026.12.01"),
                    appUpdateState = AppUpdateState(currentVersion = "0.3.0"),
                    tasks = emptyList(),
                    vaultItemCount = 3,
                    foldersForMode = emptyList(),
                    hasStoragePermission = true,
                    onUrlChange = {},
                    onSearchQueryChange = {},
                    onSubmitSearch = {},
                    onClearSearch = {},
                    onClearRecentSearches = {},
                    onPlaySearchResult = {},
                    onDownloadSearchResult = { _, _ -> },
                    onUpdateConfig = { config = it(config) },
                    onEnqueue = {},
                    onCreateFolder = { _, _ -> },
                    onRequestStoragePermission = {},
                    onOpenUpdates = {},
                    onOpenQueue = {},
                    onOpenVault = {}
                )
            }
        }

        // Cambiar mediante el interruptor segmentado de alto contraste a Video MP4 y volver a Solo Audio
        composeRule.onNodeWithText("Video MP4").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(MediaMode.VIDEO, config.mode)

        composeRule.onNodeWithText("Solo audio").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(MediaMode.AUDIO, config.mode)
    }

    @Test
    fun vaultScreenSubTabsDurationFilterAndMetadataEditorWork() {
        var savedTitle: String? = null
        var savedArtist: String? = null
        val shortSong = VaultMediaItem(
            mode = MediaMode.AUDIO,
            folderName = "General",
            name = "Tema Corto.m4a",
            path = "/Download/YtDw/audio/General/Tema Corto.m4a",
            sizeBytes = 3_000_000L,
            lastModified = 1_700_000_000_000L,
            durationMs = 195_000L,
            artist = "Nirvana"
        )
        val longMix = VaultMediaItem(
            mode = MediaMode.AUDIO,
            folderName = "General",
            name = "Session Mix 1h.m4a",
            path = "/Download/YtDw/audio/General/Session Mix 1h.m4a",
            sizeBytes = 45_000_000L,
            lastModified = 1_700_000_500_000L,
            durationMs = 3_600_000L,
            artist = "DJ Mix"
        )

        composeRule.setContent {
            MediaVaultTheme {
                VaultScreen(
                    libraryState = VaultLibraryUiState(
                        audioFolders = listOf(
                            VaultFolderInfo(MediaMode.AUDIO, "General", "/audio/General", 2, 48_000_000L, true)
                        ),
                        videoFolders = listOf(
                            VaultFolderInfo(MediaMode.VIDEO, "ClipsHD", "/video/ClipsHD", 1, 15_000_000L, false)
                        ),
                        items = listOf(shortSong, longMix),
                        freeStorageGb = 80.0
                    ),
                    onCreateFolder = { _, _ -> },
                    onMoveItem = { _, _ -> },
                    onDeleteItem = {},
                    onRebuildPlaylists = {},
                    onUpdateTrackMetadata = { _, t, a ->
                        savedTitle = t
                        savedArtist = a
                    }
                )
            }
        }

        // Verificar énfasis claro entre carpetas de Audio y Video y ausencia de segunda barra saturada
        composeRule.onNodeWithText("Audio").assertIsDisplayed()
        composeRule.onNodeWithText("Video").assertIsDisplayed()
        composeRule.onNodeWithText("2 canción(es)", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("1 video(s)", substring = true).assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("> 20 min").fetchSemanticsNodes().size)

        // Cambiar a pestaña Canciones y aplicar filtro de duración desde la hoja limpia de Filtros y Orden
        composeRule.onNodeWithText("Canciones").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Tema Corto.m4a").assertIsDisplayed()
        composeRule.onNodeWithText("Session Mix 1h.m4a").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Ordenar Bóveda").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText("> 20 min") and hasClickAction())
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNode(hasText("< 5 min") and hasClickAction())
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        // Cerrar hoja seleccionando el orden activo
        composeRule.onNode(hasText("Más recientes") and hasClickAction())
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Filtro: < 5 min").assertIsDisplayed()
        composeRule.onNodeWithText("Tema Corto.m4a").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Session Mix 1h.m4a").fetchSemanticsNodes().size)

        // Abrir menú ⋮ y probar editor rápido inline de metadatos
        composeRule.onNodeWithContentDescription("Más opciones").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Editar información") and hasClickAction())
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Guardar cambios") and hasClickAction())
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()

        assertEquals("Tema Corto", savedTitle)
        assertEquals("Nirvana", savedArtist)
    }

    @Test
    fun vaultScreenVirtualPlaylistsSupportReorderingAndOrderedPlayback() {
        var reorderedPair: Pair<Int, Int>? = null
        var playedPlaylistName: String? = null
        var exportedPlaylistName: String? = null
        val t1 = VaultMediaItem(
            mode = MediaMode.AUDIO,
            folderName = "General",
            name = "Primera.m4a",
            path = "/a/Primera.m4a",
            sizeBytes = 2_000_000L,
            lastModified = 1_700_000_000_000L,
            durationMs = 180_000L
        )
        val t2 = VaultMediaItem(
            mode = MediaMode.AUDIO,
            folderName = "General",
            name = "Segunda.m4a",
            path = "/a/Segunda.m4a",
            sizeBytes = 2_500_000L,
            lastModified = 1_700_000_100_000L,
            durationMs = 200_000L
        )
        val fav = UserPlaylistUi(id = 1L, name = "Favoritas", isFavorites = true, trackPaths = listOf(t1.path))
        val gym = UserPlaylistUi(id = 2L, name = "Gym", isFavorites = false, trackPaths = listOf(t1.path, t2.path))

        composeRule.setContent {
            MediaVaultTheme {
                VaultScreen(
                    libraryState = VaultLibraryUiState(
                        items = listOf(t1, t2),
                        playlists = listOf(fav, gym),
                        freeStorageGb = 90.0
                    ),
                    onCreateFolder = { _, _ -> },
                    onMoveItem = { _, _ -> },
                    onDeleteItem = {},
                    onRebuildPlaylists = {},
                    onReorderPlaylistTrack = { _, from, to -> reorderedPair = from to to },
                    onPlayVirtualPlaylist = { pl, _, _ -> playedPlaylistName = pl.name },
                    onExportVirtualPlaylistM3u8 = { pl -> exportedPlaylistName = pl.name }
                )
            }
        }

        composeRule.onNodeWithText("Playlists").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Favoritas").assertIsDisplayed()
        composeRule.onNodeWithText("Gym").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Primera.m4a").assertIsDisplayed()
        composeRule.onNodeWithText("Segunda.m4a").assertIsDisplayed()
        composeRule.onNodeWithText("Añadir").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Subir en la playlist").performClick()
        assertEquals(1 to 0, reorderedPair)

        composeRule.onNodeWithText("Reproducir").performClick()
        assertEquals("Gym", playedPlaylistName)

        // Verificar menú ⋮ de playlist con descripción explicativa para exportar .m3u8
        composeRule.onNodeWithContentDescription("Opciones de playlist").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Exportar lista compatible (.m3u8)").assertIsDisplayed()
        composeRule.onNodeWithText("Guarda un archivo .m3u8 para abrir este mismo orden en otros reproductores").assertIsDisplayed()
        composeRule.onNode(hasText("Exportar lista compatible (.m3u8)") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals("Gym", exportedPlaylistName)
    }

    @Test
    fun vaultScreenFolderDeleteExplicitCopyAndDuplicateFilterCleanupWork() {
        var movedTargetFolder: String? = null
        var movedItemsCount = 0
        var copiedTargetFolder: String? = null
        var deletedFolderPair: Pair<String, Boolean>? = null
        var cleanedDupFolder: String? = null

        val original = VaultMediaItem(
            mode = MediaMode.AUDIO,
            folderName = "randoms",
            name = "Here Without You.mp3",
            path = "/Download/YtDw/audio/randoms/Here Without You.mp3",
            sizeBytes = 3_400_000L,
            lastModified = 1_700_000_000_000L
        )
        val duplicateCopy = VaultMediaItem(
            mode = MediaMode.AUDIO,
            folderName = "randoms",
            name = "Here Without You_4821.mp3",
            path = "/Download/YtDw/audio/randoms/Here Without You_4821.mp3",
            sizeBytes = 3_400_000L,
            lastModified = 1_700_000_100_000L
        )
        val uniqueTrack = VaultMediaItem(
            mode = MediaMode.AUDIO,
            folderName = "randoms",
            name = "Unica.mp3",
            path = "/Download/YtDw/audio/randoms/Unica.mp3",
            sizeBytes = 2_200_000L,
            lastModified = 1_700_000_200_000L
        )
        val mappedSong = VaultMediaItem(
            mode = MediaMode.AUDIO,
            folderName = "Download",
            name = "Externo.mp3",
            path = "/storage/emulated/0/Download/Externo.mp3",
            sizeBytes = 4_100_000L,
            lastModified = 1_700_000_000_000L,
            isMappedExternal = true
        )
        val randomsDupReport = FolderDuplicateReport(
            groups = listOf(
                DuplicateFileGroup(
                    contentSignature = "3400000:abc",
                    sizeBytes = 3_400_000L,
                    keeper = FolderFileCandidate(original.path, original.name, "randoms", original.sizeBytes, original.lastModified),
                    redundantCopies = listOf(
                        FolderFileCandidate(duplicateCopy.path, duplicateCopy.name, "randoms", duplicateCopy.sizeBytes, duplicateCopy.lastModified)
                    )
                )
            )
        )

        composeRule.setContent {
            MediaVaultTheme {
                VaultScreen(
                    libraryState = VaultLibraryUiState(
                        audioFolders = listOf(
                            VaultFolderInfo(MediaMode.AUDIO, "randoms", "/audio/randoms", 3, 9_000_000L, false),
                            VaultFolderInfo(MediaMode.AUDIO, "Download", "/storage/emulated/0/Download", 1, 4_100_000L, false, isMappedExternal = true)
                        ),
                        items = listOf(original, duplicateCopy, uniqueTrack, mappedSong),
                        duplicateReportByFolder = mapOf("randoms" to randomsDupReport),
                        globalDuplicateReport = randomsDupReport,
                        freeStorageGb = 70.0
                    ),
                    onCreateFolder = { _, _ -> },
                    onDeleteFolder = { name, moveToGeneral -> deletedFolderPair = name to moveToGeneral },
                    onMoveItem = { _, _ -> },
                    onMoveItems = { batch, folder ->
                        movedItemsCount = batch.size
                        movedTargetFolder = folder
                    },
                    onCopyItems = { _, folder -> copiedTargetFolder = folder },
                    onDeleteItem = {},
                    onCleanDuplicatesInFolder = { cleanedDupFolder = it },
                    onRebuildPlaylists = {}
                )
            }
        }

        // 1. Insignia de duplicados en carpeta + menú ⋮ para eliminar carpeta con opción segura
        composeRule.onNodeWithText("1 dup.").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Opciones de carpeta randoms").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Eliminar carpeta") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Mover contenido a General y eliminar").performClick()
        composeRule.waitForIdle()
        assertEquals("randoms" to true, deletedFolderPair)

        // 2. Entrar a 'randoms' -> filtro nativo de duplicados + limpieza segura sin riesgo
        composeRule.onNodeWithText("randoms").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ver duplicados").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Original (protegido)").assertIsDisplayed()
        composeRule.onNodeWithText("Copia duplicada").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Unica.mp3").fetchSemanticsNodes().size)

        composeRule.onNodeWithText("Limpiar sin riesgo").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Limpiar duplicados en randoms").assertIsDisplayed()
        composeRule.onAllNodesWithText("Limpiar sin riesgo")[1].performClick()
        composeRule.waitForIdle()
        assertEquals("randoms", cleanedDupFolder)

        composeRule.onNodeWithContentDescription("Volver").performClick()
        composeRule.waitForIdle()

        // 3. En 'Download' (carpeta vinculada): probar Mover real y Copiar explícito separados
        composeRule.onNodeWithText("Download").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Externo.mp3").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Mover").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("randoms").performClick()
        composeRule.waitForIdle()
        assertEquals(1, movedItemsCount)
        assertEquals("randoms", movedTargetFolder)

        composeRule.onNodeWithText("Externo.mp3").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Copiar").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("General").performClick()
        composeRule.waitForIdle()
        assertEquals("General", copiedTargetFolder)
    }

    @Test
    fun storageSubScreenPermanentNoiseShieldAndGlobalDuplicateCleanupWork() {
        var chosenMinSec = 30
        var cleanedGlobal = false

        composeRule.setContent {
            MediaVaultTheme {
                SettingsScreen(
                    section = SettingsSection.STORAGE,
                    config = DownloadConfig(),
                    themeMode = ThemeMode.OLED_DARK,
                    engineState = EngineState(phase = EnginePhase.READY, ytdlpVersion = "2026.11.23", ffmpegReady = true),
                    appUpdateState = AppUpdateState(currentVersion = "0.3.1-rc.3"),
                    githubRepo = "Cesahz/YtDw",
                    includePrereleases = true,
                    vaultRootPath = "/storage/emulated/0/Download/YtDw",
                    freeStorageGb = 120.0,
                    cacheSizeBytes = 2_000_000L,
                    hasStoragePermission = true,
                    minMappedAudioDurationSec = 30,
                    excludeNoisyFolders = true,
                    hiddenByNoiseShieldCount = 7,
                    globalDuplicateCount = 4,
                    globalDuplicateBytes = 16_000_000L,
                    onSelectSection = {},
                    onUpdateConfig = {},
                    onThemeChange = {},
                    onCheckAppUpdate = {},
                    onDownloadAndInstallAppUpdate = {},
                    onInstallDownloadedApk = {},
                    onSaveGithubRepo = {},
                    onTogglePrereleases = {},
                    onUpdateYtDlp = {},
                    onRepairSplitVideos = {},
                    onSetMinMappedAudioDurationSec = { chosenMinSec = it },
                    onCleanGlobalDuplicates = { cleanedGlobal = true },
                    onRequestStoragePermission = {}
                )
            }
        }

        composeRule.onNodeWithText("Filtro permanente de carpetas locales").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("7 audio(s) corto(s) filtrado(s) actualmente en tus carpetas vinculadas.")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNode(hasText("≥ 60s") and hasClickAction())
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(60, chosenMinSec)

        composeRule.onNodeWithText("Limpiar 4 duplicado(s) sin riesgo").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Limpiar ahora").performClick()
        composeRule.waitForIdle()
        assertTrue(cleanedGlobal)
    }

    @Test
    fun audioPlayerOverlayTogglesFavoriteAndAddsTrackToVirtualPlaylist() {
        var toggledFavPath: String? = null
        var addedPlaylistId: Long? = null
        val track = PlayableTrack(
            id = "local_fav_1",
            title = "Tema Favorito",
            subtitle = "Artista",
            sourceUri = "/Download/YtDw/audio/General/Tema Favorito.m4a",
            isLocal = true,
            isVideo = false,
            folderName = "General"
        )
        val playlist = UserPlaylistUi(id = 7L, name = "Viaje", isFavorites = false)

        composeRule.setContent {
            MediaVaultTheme {
                PlayerOverlay(
                    playerState = PlayerUiState(
                        queueState = PlaybackQueueState.fromTracks(listOf(track)),
                        currentTrack = track,
                        isPlaying = false,
                        durationMs = 210_000L,
                        isExpanded = true
                    ),
                    exoPlayer = null,
                    reduceAnimations = true,
                    playlists = listOf(playlist),
                    onCollapse = {},
                    onClose = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onNext = {},
                    onPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleFullscreen = {},
                    onSwitchOnlineMode = {},
                    onToggleFavorite = { toggledFavPath = it },
                    onAddTrackToPlaylist = { id, _ -> addedPlaylistId = id }
                )
            }
        }

        // Botón ♥ directo en el reproductor de audio
        composeRule.onNodeWithContentDescription("Añadir a Favoritas").performClick()
        assertEquals(track.sourceUri, toggledFavPath)

        // Menú ⋮ -> Añadir a playlist virtual sin duplicar archivo
        composeRule.onNodeWithContentDescription("Más opciones de pista").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Añadir a playlist") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Viaje") and hasClickAction())
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(7L, addedPlaylistId)
    }

    @Test
    fun ephemeralTrackHidesVaultOnlyActionsAndExposesSaveToVault() {
        var savedTrackId: String? = null
        val ephemeralTrack = PlayableTrack(
            id = "ephemeral_1",
            title = "Audio WhatsApp",
            subtitle = "Archivo externo • Sin guardar en Bóveda",
            sourceUri = "content://com.whatsapp.provider/audio/123",
            isLocal = true,
            isVideo = false,
            isEphemeral = true
        )

        composeRule.setContent {
            MediaVaultTheme {
                PlayerOverlay(
                    playerState = PlayerUiState(
                        queueState = PlaybackQueueState.fromTracks(listOf(ephemeralTrack)),
                        currentTrack = ephemeralTrack,
                        isPlaying = false,
                        durationMs = 45_000L,
                        isExpanded = true
                    ),
                    exoPlayer = null,
                    reduceAnimations = true,
                    onCollapse = {},
                    onClose = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onNext = {},
                    onPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleFullscreen = {},
                    onSwitchOnlineMode = {},
                    onSaveEphemeralToVault = { savedTrackId = it.id }
                )
            }
        }

        composeRule.onNodeWithContentDescription("Añadir a Favoritas").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Más opciones de pista").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Guardar en Bóveda").assertIsDisplayed()
        composeRule.onNodeWithText("Compartir archivo").assertIsDisplayed()
        composeRule.onNodeWithText("Detalles del archivo").assertIsDisplayed()
        composeRule.onNodeWithText("Recortar clip").assertDoesNotExist()
        composeRule.onNodeWithText("Mover a otra carpeta").assertDoesNotExist()
        composeRule.onNodeWithText("Añadir a playlist").assertDoesNotExist()

        composeRule.onNode(hasText("Guardar en Bóveda") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals("ephemeral_1", savedTrackId)
    }

    @Test
    fun storageSettingsDisplaysDriveErrorAndSha1SetupHelper() {
        var syncTriggered = false
        val fakeSha1 = "A9:53:00:EC:CA:42:33:68:26:9A:72:E4:D1:4C:82:AD:72:C8:41:58"
        val errorText = "Cliente OAuth no reconocido por Google (código 10)."

        composeRule.setContent {
            MediaVaultTheme {
                SettingsScreen(
                    section = SettingsSection.STORAGE,
                    config = DownloadConfig(),
                    themeMode = ThemeMode.OLED_DARK,
                    engineState = EngineState(phase = EnginePhase.READY),
                    appUpdateState = AppUpdateState(),
                    githubRepo = "Cesahz/YtDw",
                    includePrereleases = true,
                    vaultRootPath = "/storage/emulated/0/Download/YtDw",
                    freeStorageGb = 25.0,
                    hasStoragePermission = true,
                    cloudSyncEnabled = false,
                    cloudSyncLastError = errorText,
                    installedSigningSha1 = fakeSha1,
                    onSyncGoogleDrive = { syncTriggered = true },
                    onSelectSection = {},
                    onUpdateConfig = {},
                    onThemeChange = {},
                    onCheckAppUpdate = {},
                    onDownloadAndInstallAppUpdate = {},
                    onInstallDownloadedApk = {},
                    onSaveGithubRepo = {},
                    onTogglePrereleases = {},
                    onUpdateYtDlp = {},
                    onRepairSplitVideos = {},
                    onRequestStoragePermission = {}
                )
            }
        }

        composeRule.onNodeWithText("Nube privada (Google Drive)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(errorText).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Copiar SHA-1 instalado").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Conectar y sincronizar").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(syncTriggered)
    }

    @Test
    fun virtualPlaylistExposesFullSongActionsSheetAndRemoveOption() {
        var removedFromPlaylist: Pair<Long, String>? = null
        val t1 = VaultMediaItem(MediaMode.AUDIO, "Rock", "Song One.m4a", "/vault/a/s1.m4a", 3_000_000L, 1_000L, artist = "Band A")
        val t2 = VaultMediaItem(MediaMode.AUDIO, "Rock", "Song Two.m4a", "/vault/a/s2.m4a", 3_100_000L, 2_000L, artist = "Band B")
        val gym = UserPlaylistUi(
            id = 7L,
            name = "Gym Mix",
            isFavorites = false,
            trackPaths = listOf(t1.path, t2.path),
            coverPath = null
        )

        composeRule.setContent {
            MediaVaultTheme {
                VaultScreen(
                    libraryState = VaultLibraryUiState(
                        audioFolders = listOf(VaultFolderInfo(MediaMode.AUDIO, "Rock", "/vault/a", 2, 6_100_000L, true, 2_000L)),
                        items = listOf(t1, t2),
                        playlists = listOf(gym),
                        freeStorageGb = 50.0
                    ),
                    onCreateFolder = { _, _ -> },
                    onMoveItem = { _, _ -> },
                    onDeleteItem = {},
                    onRebuildPlaylists = {},
                    onRemoveTrackFromPlaylist = { pid, path -> removedFromPlaylist = pid to path }
                )
            }
        }

        composeRule.onNodeWithText("Playlists").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Gym Mix").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription("Más opciones de canción")[0].performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Quitar de «Gym Mix»").assertIsDisplayed()
        composeRule.onNodeWithText("Editar información").assertIsDisplayed()
        composeRule.onNode(hasText("Quitar de «Gym Mix»") and hasClickAction())
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(7L to t1.path, removedFromPlaylist)
    }

    @Test
    fun virtualPlaylistShowsNowPlayingIndicatorAndFiltersPreservingOriginalIndex() {
        var playedIndex: Int? = null
        val t1 = VaultMediaItem(MediaMode.AUDIO, "Rock", "Alpha Song.m4a", "/vault/a/s1.m4a", 3_000_000L, 1_000L, artist = "Band A")
        val t2 = VaultMediaItem(MediaMode.AUDIO, "Rock", "Beta Song.m4a", "/vault/a/s2.m4a", 3_100_000L, 2_000L, artist = "Band B")
        val t3 = VaultMediaItem(MediaMode.AUDIO, "Rock", "Gamma Song.m4a", "/vault/a/s3.m4a", 3_200_000L, 3_000L, artist = "Artist C")
        val mix = UserPlaylistUi(
            id = 9L,
            name = "Night Drive",
            isFavorites = false,
            trackPaths = listOf(t1.path, t2.path, t3.path),
            coverPath = null
        )

        composeRule.setContent {
            MediaVaultTheme {
                VaultScreen(
                    libraryState = VaultLibraryUiState(
                        audioFolders = listOf(VaultFolderInfo(MediaMode.AUDIO, "Rock", "/vault/a", 3, 9_300_000L, true, 3_000L)),
                        items = listOf(t1, t2, t3),
                        playlists = listOf(mix),
                        freeStorageGb = 50.0
                    ),
                    activePlayingPath = t2.path,
                    isPlayerPlaying = true,
                    onCreateFolder = { _, _ -> },
                    onMoveItem = { _, _ -> },
                    onDeleteItem = {},
                    onRebuildPlaylists = {},
                    onPlayVirtualPlaylist = { _, idx, _ -> playedIndex = idx }
                )
            }
        }

        composeRule.onNodeWithText("Playlists").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Night Drive").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Sonando #2").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Buscar en playlist").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Buscar canción o artista en esta playlist...").performTextInput("Gamma")
        composeRule.waitForIdle()

        composeRule.onNodeWithText("1 de 3 pista(s)").assertIsDisplayed()
        composeRule.onNodeWithText("Gamma Song.m4a").assertIsDisplayed()
        composeRule.onNodeWithText("Alpha Song.m4a").assertDoesNotExist()
        composeRule.onNodeWithText("Gamma Song.m4a").performClick()
        composeRule.waitForIdle()
        assertEquals(2, playedIndex)
    }

    @Test
    fun playerLyricsTimingPanelAdjustsOffsetAndPersistsShiftedLyrics() {
        var savedOffsetMs: Long? = null
        val track = PlayableTrack(
            id = "local_lrc_1",
            title = "Heart to Heart",
            subtitle = "Mac DeMarco",
            sourceUri = "/vault/Audio/Heart to Heart.m4a",
            isLocal = true,
            isVideo = false,
            folderName = "Indie"
        )
        val rawLrc = "[00:05.00]First lyric line\n[00:10.00]Second lyric line"
        val parsed = com.mediavault.core.library.LyricsParser.parse(rawLrc)
        val lyricsState = TrackLyricsUiState(
            trackId = track.id,
            loaded = com.mediavault.app.data.LoadedLyrics(
                cacheKey = "mac demarco::heart to heart",
                rawText = rawLrc,
                parsed = parsed,
                sourceLabel = "LRCLIB"
            )
        )
        val state = PlayerUiState(
            queueState = PlaybackQueueState.fromTracks(listOf(track)),
            currentTrack = track,
            isPlaying = true,
            positionMs = 6_000L,
            durationMs = 180_000L,
            isExpanded = true
        )

        composeRule.setContent {
            MediaVaultTheme {
                PlayerOverlay(
                    playerState = state,
                    exoPlayer = null,
                    lyricsState = lyricsState,
                    onSaveShiftedLyrics = { _, offset -> savedOffsetMs = offset },
                    onCollapse = {},
                    onClose = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onNext = {},
                    onPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleFullscreen = {},
                    onSwitchOnlineMode = {}
                )
            }
        }

        composeRule.onNodeWithContentDescription("Ver letras").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Sincronizar tiempo de letra").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("+0,5s").performClick()
        composeRule.onNodeWithText("+0,5s").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Guardar").performClick()
        composeRule.waitForIdle()
        assertEquals(1_000L, savedOffsetMs)
    }

    @Test
    fun virtualPlaylistSongSheetExposesChangeVersionOptionForAudio() {
        var swapTargetPath: String? = null
        val t1 = VaultMediaItem(MediaMode.AUDIO, "Rock", "Song One.m4a", "/vault/a/s1.m4a", 3_000_000L, 1_000L, artist = "Band A")
        val mix = UserPlaylistUi(
            id = 11L,
            name = "Rock Mix",
            isFavorites = false,
            trackPaths = listOf(t1.path),
            coverPath = null
        )

        composeRule.setContent {
            MediaVaultTheme {
                VaultScreen(
                    libraryState = VaultLibraryUiState(
                        audioFolders = listOf(VaultFolderInfo(MediaMode.AUDIO, "Rock", "/vault/a", 1, 3_000_000L, true, 1_000L)),
                        items = listOf(t1),
                        playlists = listOf(mix),
                        freeStorageGb = 50.0
                    ),
                    onCreateFolder = { _, _ -> },
                    onMoveItem = { _, _ -> },
                    onDeleteItem = {},
                    onRebuildPlaylists = {},
                    onChangeTrackVersion = { swapTargetPath = it.path }
                )
            }
        }

        composeRule.onNodeWithText("Playlists").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Rock Mix").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription("Más opciones de canción")[0].performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Cambiar versión") and hasClickAction())
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(t1.path, swapTargetPath)
    }

    @Test
    fun replaceTrackVersionSheetDisplaysCurrentBadgePreviewsSwitchesModeAndConfirms() {
        var searchedMode: com.mediavault.core.importer.VersionIteratorMode? = null
        var previewedUrl: String? = null
        var selectedVideoId: String? = null
        var confirmed = false
        val target = VaultMediaItem(
            mode = MediaMode.AUDIO,
            folderName = "Indie",
            name = "Heart to Heart.m4a",
            path = "/vault/audio/Indie/Heart to Heart.m4a",
            sizeBytes = 3_200_000L,
            lastModified = 1_000L,
            videoId = "oldVid00001",
            durationMs = 211_000L,
            artist = "Mac DeMarco",
            cleanTitle = "Heart to Heart"
        )
        val candCurrent = SearchResult(
            videoId = "oldVid00001",
            title = "Heart to Heart (Live Bootleg)",
            channelName = "Fan Channel",
            durationLabel = "3:31",
            thumbnailUrl = "https://i.ytimg.com/vi/oldVid00001/hqdefault.jpg"
        )
        val candStudio = SearchResult(
            videoId = "newVid00002",
            title = "Mac DeMarco - Heart to Heart (Official Audio)",
            channelName = "Mac DeMarco - Topic",
            durationLabel = "3:31",
            thumbnailUrl = "https://i.ytimg.com/vi/newVid00002/hqdefault.jpg"
        )

        composeRule.setContent {
            MediaVaultTheme {
                ReplaceTrackVersionSheet(
                    state = TrackVersionSwapUiState(
                        isOpen = true,
                        targetItem = target,
                        customQuery = "Mac DeMarco Heart to Heart",
                        selectedMode = com.mediavault.core.importer.VersionIteratorMode.OFFICIAL,
                        keepOriginalMetadata = true,
                        candidates = listOf(
                            com.mediavault.core.importer.RankedImportCandidate(candCurrent, 60, "Duración exacta"),
                            com.mediavault.core.importer.RankedImportCandidate(candStudio, 88, "Audio oficial")
                        ),
                        selectedCandidate = candStudio
                    ),
                    onDismiss = {},
                    onSearch = { _, mode, _ -> searchedMode = mode },
                    onSelectCandidate = { selectedVideoId = it.videoId },
                    onTogglePreview = { _, url -> previewedUrl = url },
                    onToggleKeepMetadata = {},
                    onConfirmReplace = { confirmed = true }
                )
            }
        }

        composeRule.onNodeWithText("Cambiar versión").assertIsDisplayed()
        composeRule.onNodeWithText("Actual").assertIsDisplayed()
        composeRule.onNodeWithText("Mac DeMarco - Heart to Heart (Official Audio)").assertIsDisplayed()

        composeRule.onNode(hasText("Covers") and hasClickAction())
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(com.mediavault.core.importer.VersionIteratorMode.COVER, searchedMode)

        composeRule.onAllNodesWithContentDescription("Preescuchar versión")[1]
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(candStudio.url, previewedUrl)

        composeRule.onNode(hasText("Heart to Heart (Live Bootleg)") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals("oldVid00001", selectedVideoId)

        composeRule.onNode(hasText("Reemplazar audio con esta versión") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertTrue(confirmed)
    }

    @Test
    @Config(
        sdk = [34],
        qualifiers = "es-w411dp-h915dp-xxhdpi",
        application = com.mediavault.app.MediaVaultApp::class
    )
    fun vaultViewModelConstructsCleanlyOnMainThreadWithAllFlowsInitialized() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val store = androidx.lifecycle.ViewModelStore()
        try {
            val vm = androidx.lifecycle.ViewModelProvider(
                store,
                androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.getInstance(app)
            )[VaultViewModel::class.java]
            assertEquals(false, vm.trackVersionSwapState.value.isOpen)
            assertEquals(false, vm.spotifyImportState.value.isOpen)
            assertEquals(com.mediavault.core.stats.StatsTimeWindow.ALL_TIME, vm.statsWindow.value)
            assertEquals(null, vm.quickShareDownloadUrl.value)
            assertEquals("", vm.lyricsState.value.trackId)
        } finally {
            store.clear()
            val mediaApp = app as com.mediavault.app.MediaVaultApp
            kotlinx.coroutines.runBlocking {
                val job = mediaApp.appScope.coroutineContext[kotlinx.coroutines.Job]
                job?.cancel()
                job?.join()
            }
            runCatching { mediaApp.database.close() }
        }
    }
}
