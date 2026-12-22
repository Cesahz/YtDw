package com.mediavault.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import com.mediavault.app.R
import com.mediavault.app.data.ThemeMode
import com.mediavault.app.engine.EnginePhase
import com.mediavault.app.engine.EngineState
import com.mediavault.app.ui.screens.SettingsScreen
import com.mediavault.app.ui.theme.AppLanguage
import com.mediavault.app.ui.theme.MediaVaultTheme
import com.mediavault.app.ui.theme.ProvideAppLanguage
import com.mediavault.app.update.AppUpdateState
import com.mediavault.core.model.DownloadConfig
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w411dp-h915dp-xxhdpi")
class YtDwV100LocalizationAndFossTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun englishLocaleRendersSettingsLanguageSwitcherAndHidesDriveOnFossBuild() {
        var section by mutableStateOf(SettingsSection.APPEARANCE)
        var cloudSyncSupported by mutableStateOf(false)

        composeRule.setContent {
            MediaVaultTheme(themeMode = ThemeMode.OLED_DARK) {
                SettingsScreen(
                    section = section,
                    config = DownloadConfig(),
                    themeMode = ThemeMode.OLED_DARK,
                    appLanguage = AppLanguage.SYSTEM,
                    onAppLanguageChange = {},
                    isCloudSyncSupported = cloudSyncSupported,
                    engineState = EngineState(phase = EnginePhase.READY, ytdlpVersion = "2026.11.23", ffmpegReady = true),
                    appUpdateState = AppUpdateState(currentVersion = "1.0.0-rc.1"),
                    githubRepo = "Cesahz/YtDw",
                    includePrereleases = true,
                    vaultRootPath = "/storage/emulated/0/Download/YtDw",
                    freeStorageGb = 32.0,
                    hasStoragePermission = true,
                    onSelectSection = { section = it },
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

        composeRule.onNodeWithText("Appearance").assertIsDisplayed()
        composeRule.onNodeWithText("Language").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("System default").performScrollTo().assertIsDisplayed()

        composeRule.runOnIdle {
            section = SettingsSection.STORAGE
            cloudSyncSupported = false
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(".ytdw-backup", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Google Drive", substring = true).assertDoesNotExist()

        composeRule.runOnIdle {
            cloudSyncSupported = true
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Private cloud (Google Drive)").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun provideAppLanguageSwitchesBetweenSpanishAndEnglishWithoutRecreation() {
        var language by mutableStateOf(AppLanguage.ES)

        composeRule.setContent {
            ProvideAppLanguage(language = language) {
                Column {
                    Text(text = stringResource(R.string.common_tab_vault))
                    Text(text = stringResource(R.string.common_lang_section_title))
                    Text(text = stringResource(R.string.common_mode_audio_only))
                    Text(text = stringResource(R.string.common_version_official))
                }
            }
        }

        composeRule.onNodeWithText("Bóveda").assertIsDisplayed()
        composeRule.onNodeWithText("Idioma").assertIsDisplayed()
        composeRule.onNodeWithText("Solo audio").assertIsDisplayed()
        composeRule.onNodeWithText("Original / Oficial").assertIsDisplayed()

        composeRule.runOnIdle {
            language = AppLanguage.EN
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Vault").assertIsDisplayed()
        composeRule.onNodeWithText("Language").assertIsDisplayed()
        composeRule.onNodeWithText("Audio only").assertIsDisplayed()
        composeRule.onNodeWithText("Original / Official").assertIsDisplayed()
    }
}
