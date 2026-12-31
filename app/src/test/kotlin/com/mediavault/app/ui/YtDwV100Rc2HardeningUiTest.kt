package com.mediavault.app.ui

import android.app.Activity
import android.content.ContextWrapper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediavault.app.data.ConfigRepository
import com.mediavault.app.data.PlaylistEntryEntity
import com.mediavault.app.data.UserPlaylistEntity
import com.mediavault.app.data.VaultDatabase
import com.mediavault.app.data.VaultFolderInfo
import com.mediavault.app.data.VaultMediaItem
import com.mediavault.app.engine.EnginePhase
import com.mediavault.app.engine.EngineState
import com.mediavault.app.player.PlayerUiState
import com.mediavault.app.ui.components.ClipTrimmerBottomSheet
import com.mediavault.app.ui.screens.HomeScreen
import com.mediavault.app.ui.screens.PlayerOverlay
import com.mediavault.app.ui.screens.VaultScreen
import com.mediavault.app.ui.theme.MediaVaultTheme
import com.mediavault.app.ui.theme.findActivity
import com.mediavault.app.update.AppUpdateState
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.model.MediaMode
import com.mediavault.core.player.PlayableTrack
import com.mediavault.core.player.PlaybackQueueState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w411dp-h915dp-xxhdpi")
class YtDwV100Rc2HardeningUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun findActivityUnwrapsNestedContextWrappers() {
        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val wrapped = ContextWrapper(ContextWrapper(activity))
        assertEquals(activity, wrapped.findActivity())
    }

    @Test
    fun homeScreenDisplaysPreviewButtonForSingleDirectLink() {
        var previewedUrl: String? = null
        composeRule.setContent {
            MediaVaultTheme {
                HomeScreen(
                    urlInput = "https://youtu.be/dQw4w9WgXcQ",
                    config = DownloadConfig(mode = MediaMode.VIDEO),
                    engineState = EngineState(phase = EnginePhase.READY),
                    appUpdateState = AppUpdateState(currentVersion = "1.0.0-rc.2"),
                    tasks = emptyList(),
                    vaultItemCount = 0,
                    foldersForMode = emptyList(),
                    hasStoragePermission = true,
                    onUrlChange = {},
                    onUpdateConfig = {},
                    onCreateFolder = { _, _ -> },
                    onEnqueue = {},
                    onPreviewDirectUrl = { previewedUrl = it },
                    onRequestStoragePermission = {},
                    onOpenUpdates = {},
                    onOpenQueue = {},
                    onOpenVault = {}
                )
            }
        }

        composeRule.onNodeWithText("Preview before downloading").assertIsDisplayed().performClick()
        assertEquals("https://youtu.be/dQw4w9WgXcQ", previewedUrl)
    }

    @Test
    fun clipTrimmerPreservesShortDurationBelowThirtySeconds() {
        composeRule.setContent {
            MediaVaultTheme {
                ClipTrimmerBottomSheet(
                    sourceTitle = "Short Clip",
                    initialMode = MediaMode.VIDEO,
                    initialDurationSeconds = 12L,
                    allowModeSwitch = false,
                    onDismiss = {},
                    onConfirmClip = { _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithText("00:00 → 00:12").assertIsDisplayed()
    }

    @Test
    fun deleteNonFavoritesPlaylistProtectsFavoritesAndItsEntries() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = Room.inMemoryDatabaseBuilder(context, VaultDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(Runnable::run)
            .setTransactionExecutor(Runnable::run)
            .build()
        try {
            val dao = db.userPlaylistDao()
            val now = System.currentTimeMillis()
            val favId = dao.getOrCreateFavoritesPlaylist("Favoritas", now)
            dao.insertEntryIgnore(
                PlaylistEntryEntity(
                    playlistId = favId,
                    filePath = "/storage/emulated/0/Download/YtDw/audio/General/song.m4a",
                    position = 0,
                    addedAtMillis = now
                )
            )

            // Intentar eliminar Favoritas debe devolver false y conservar intactas todas sus entradas
            val deletedFav = dao.deleteNonFavoritesPlaylist(favId)
            assertFalse(deletedFav)
            assertNotNull(dao.getFavoritesPlaylistOnce())
            assertEquals(1, dao.getEntriesForPlaylistOnce(favId).size)

            // Una playlist normal sí se elimina junto con sus entradas
            val customId = dao.insertPlaylist(
                UserPlaylistEntity(
                    name = "Gym",
                    isFavorites = false,
                    sortMode = UserPlaylistEntity.SORT_CUSTOM,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            dao.insertEntryIgnore(
                PlaylistEntryEntity(
                    playlistId = customId,
                    filePath = "/storage/emulated/0/Download/YtDw/audio/General/song.m4a",
                    position = 0,
                    addedAtMillis = now
                )
            )
            val deletedCustom = dao.deleteNonFavoritesPlaylist(customId)
            assertTrue(deletedCustom)
            assertEquals(0, dao.getEntriesForPlaylistOnce(customId).size)
        } finally {
            db.close()
        }
    }

    @Test
    fun configRepositoryStoresVerifiedYtDlpVersion() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = ConfigRepository(context)
        repo.setLastVerifiedYtDlpVersion("2026.12.20")
        assertEquals("2026.12.20", repo.getLastVerifiedYtDlpVersion())
    }

    @Test
    fun playerOverlayFullscreenTogglesFitFillAndHidesTrimForEphemeralVideo() {
        val ephemeralTrack = PlayableTrack(
            id = "ephemeral-1",
            title = "Shared Video",
            subtitle = "External",
            sourceUri = "content://media/external/video/media/99",
            isLocal = true,
            isVideo = true,
            isEphemeral = true,
            folderName = "External"
        )
        var isFullscreen = true
        composeRule.setContent {
            MediaVaultTheme {
                PlayerOverlay(
                    playerState = PlayerUiState(
                        currentTrack = ephemeralTrack,
                        isExpanded = true,
                        isFullscreenVideo = isFullscreen,
                        isPlaying = false,
                        durationMs = 60_000L,
                        queueState = PlaybackQueueState(tracks = listOf(ephemeralTrack), playOrder = listOf(0), orderPosition = 0)
                    ),
                    exoPlayer = null,
                    onCollapse = {},
                    onClose = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onNext = {},
                    onPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleFullscreen = { isFullscreen = it },
                    onSwitchOnlineMode = {}
                )
            }
        }

        composeRule.onNodeWithText("Fit").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Fill").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Trim clip").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun vaultScreenRequiresTwoStepConfirmationForDestructiveFolderDelete() {
        val folderName = "Trips"
        val item = VaultMediaItem(
            name = "clip.mp4",
            path = "/storage/emulated/0/Download/YtDw/video/Trips/clip.mp4",
            folderName = folderName,
            mode = MediaMode.VIDEO,
            sizeBytes = 4_096L,
            lastModified = 1_700_000_000_000L,
            durationMs = 15_000L
        )
        val folderInfo = VaultFolderInfo(
            name = folderName,
            mode = MediaMode.VIDEO,
            path = "/storage/emulated/0/Download/YtDw/video/Trips",
            itemCount = 1,
            totalBytes = 4_096L,
            hasPlaylistM3u8 = false,
            latestModified = 1_700_000_000_000L
        )
        val deletedCalls = mutableListOf<Pair<String, Boolean>>()
        composeRule.setContent {
            MediaVaultTheme {
                VaultScreen(
                    libraryState = VaultLibraryUiState(
                        items = listOf(item),
                        videoFolders = listOf(folderInfo)
                    ),
                    onCreateFolder = { _, _ -> },
                    onDeleteFolder = { name, moveToGeneral ->
                        deletedCalls += name to moveToGeneral
                    },
                    onMoveItem = { _, _ -> },
                    onDeleteItem = {},
                    onRebuildPlaylists = {}
                )
            }
        }

        composeRule.onNodeWithContentDescription("Folder options for Trips").performClick()
        composeRule.onNode(hasText("Delete folder") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)

        composeRule.onNodeWithText("Delete folder and its 1 file(s)")
            .assertIsDisplayed()
            .performClick()
        assertTrue(deletedCalls.isEmpty())

        composeRule.onNodeWithText("Confirm permanent deletion of 1 file(s)")
            .assertIsDisplayed()
            .performClick()
        assertEquals(listOf(folderName to false), deletedCalls)
    }
}
