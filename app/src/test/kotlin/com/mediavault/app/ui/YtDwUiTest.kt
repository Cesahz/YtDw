package com.mediavault.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import com.mediavault.app.data.ThemeMode
import com.mediavault.app.data.VaultFolderInfo
import com.mediavault.app.data.VaultMediaItem
import com.mediavault.app.engine.EnginePhase
import com.mediavault.app.engine.EngineState
import com.mediavault.app.ui.screens.HomeScreen
import com.mediavault.app.ui.screens.QueueScreen
import com.mediavault.app.ui.screens.SettingsScreen
import com.mediavault.app.ui.screens.VaultScreen
import com.mediavault.app.ui.theme.MediaVaultTheme
import com.mediavault.app.update.AppUpdatePhase
import com.mediavault.app.update.AppUpdateState
import com.mediavault.core.model.AudioFormat
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.model.MediaMode
import com.mediavault.core.queue.DownloadStatus
import com.mediavault.core.queue.DownloadTask
import com.mediavault.core.update.AppReleaseInfo
import com.mediavault.core.update.SemanticVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class YtDwUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun homeScreenRendersYtDwBrandAndOpensOptionsSheet() {
        var currentConfig by mutableStateOf(DownloadConfig(mode = MediaMode.AUDIO, audioFormat = AudioFormat.M4A))

        composeRule.setContent {
            MediaVaultTheme(themeMode = ThemeMode.OLED_DARK) {
                HomeScreen(
                    urlInput = "https://youtu.be/dQw4w9WgXcQ",
                    config = currentConfig,
                    engineState = EngineState(phase = EnginePhase.READY, ytdlpVersion = "2026.11.01", ffmpegReady = true),
                    appUpdateState = AppUpdateState(currentVersion = "0.1.0"),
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
        composeRule.onNodeWithText("Nueva descarga").assertIsDisplayed()
        composeRule.onNodeWithText("1 enlace válido detectado").assertIsDisplayed()
        composeRule.onNodeWithText("Calidad y carpeta").assertIsDisplayed()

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
                    engineState = EngineState(phase = EnginePhase.READY, ytdlpVersion = "2026.11.01"),
                    appUpdateState = AppUpdateState(
                        phase = AppUpdatePhase.UPDATE_AVAILABLE,
                        currentVersion = "1.0.0",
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
    fun settingsScreenNavigatesFromHubToUpdatesAndBack() {
        var currentSection by mutableStateOf(SettingsSection.HUB)
        var checkedUpdate = false

        composeRule.setContent {
            MediaVaultTheme {
                SettingsScreen(
                    section = currentSection,
                    config = DownloadConfig(),
                    themeMode = ThemeMode.OLED_DARK,
                    engineState = EngineState(phase = EnginePhase.READY, ytdlpVersion = "2026.11.01", ffmpegReady = true),
                    appUpdateState = AppUpdateState(currentVersion = "0.1.0"),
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
    fun vaultScreenOpensActionSheetForItem() {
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
                    onCreateFolder = { _, _ -> },
                    onMoveItem = { _, _ -> },
                    onDeleteItem = {},
                    onRebuildPlaylists = {}
                )
            }
        }

        composeRule.onNodeWithText("Bóveda").assertIsDisplayed()
        composeRule.onNodeWithText("Tema de prueba.m4a").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Más opciones").performClick()
        composeRule.onNodeWithText("Reproducir").assertIsDisplayed()
        composeRule.onNodeWithText("Mover a otra carpeta").assertIsDisplayed()
        composeRule.onNodeWithText("Compartir").assertIsDisplayed()
        composeRule.onNodeWithText("Detalles del archivo").assertIsDisplayed()
        composeRule.onNodeWithText("Eliminar").assertIsDisplayed()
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
        composeRule.onNodeWithText("Descargas activas en segundo plano").assertIsDisplayed()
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
                    appUpdateState = AppUpdateState(currentVersion = "0.1.2"),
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
}
