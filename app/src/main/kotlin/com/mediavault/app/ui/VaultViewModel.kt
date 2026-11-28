package com.mediavault.app.ui

import android.app.Application
import android.os.Build
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mediavault.app.BuildConfig
import com.mediavault.app.MediaVaultApp
import com.mediavault.app.data.ThemeMode
import com.mediavault.app.data.VaultFolderInfo
import com.mediavault.app.data.VaultMediaItem
import com.mediavault.app.engine.EngineState
import com.mediavault.app.update.AppUpdateState
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.model.MediaMode
import com.mediavault.core.queue.DownloadTask
import com.mediavault.core.repair.RepairSummary
import com.mediavault.core.update.GitHubReleaseParser
import com.mediavault.core.update.UpdateResult
import com.mediavault.core.url.UrlExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class VaultTab(val label: String) {
    HOME("Inicio"),
    QUEUE("Cola"),
    VAULT("Bóveda"),
    SETTINGS("Ajustes")
}

enum class SettingsSection(val title: String) {
    HUB("Ajustes"),
    DOWNLOADS("Descargas"),
    STORAGE("Almacenamiento"),
    UPDATES("Actualizaciones"),
    APPEARANCE("Apariencia"),
    ABOUT("Acerca de YtDw")
}

data class VaultLibraryUiState(
    val audioFolders: List<VaultFolderInfo> = emptyList(),
    val videoFolders: List<VaultFolderInfo> = emptyList(),
    val items: List<VaultMediaItem> = emptyList(),
    val freeStorageGb: Double = 0.0,
    val cacheSizeBytes: Long = 0L,
    val isLoading: Boolean = false
)

class VaultViewModel(application: Application) : AndroidViewModel(application) {

    private val app: MediaVaultApp = application as MediaVaultApp

    val config: StateFlow<DownloadConfig> = app.configRepo.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DownloadConfig())

    val themeMode: StateFlow<ThemeMode> = app.configRepo.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.OLED_DARK)

    val githubRepo: StateFlow<String> = app.configRepo.githubRepoFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BuildConfig.GITHUB_REPO)

    val includePrereleases: StateFlow<Boolean> = app.configRepo.includePrereleasesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val reactiveBackground: StateFlow<Boolean> = app.configRepo.reactiveBackgroundFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val engineState: StateFlow<EngineState> = app.engineBridge.state

    val appUpdateState: StateFlow<AppUpdateState> = app.appUpdateManager.state

    val tasks: StateFlow<List<DownloadTask>> = app.queueEngine.tasks

    private val _selectedTab = MutableStateFlow(VaultTab.HOME)
    val selectedTab: StateFlow<VaultTab> = _selectedTab.asStateFlow()

    private val _settingsSection = MutableStateFlow(SettingsSection.HUB)
    val settingsSection: StateFlow<SettingsSection> = _settingsSection.asStateFlow()

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    private val _hasStoragePermission = MutableStateFlow(checkStoragePermission())
    val hasStoragePermission: StateFlow<Boolean> = _hasStoragePermission.asStateFlow()

    private val _libraryState = MutableStateFlow(VaultLibraryUiState())
    val libraryState: StateFlow<VaultLibraryUiState> = _libraryState.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _pendingInstallApkPath = MutableStateFlow<String?>(null)
    val pendingInstallApkPath: StateFlow<String?> = _pendingInstallApkPath.asStateFlow()

    val vaultRootPath: String get() = app.vaultPolicy.rootDir

    init {
        refreshLibrary()
        checkAppUpdate(silent = true)
    }

    fun selectTab(tab: VaultTab) {
        if (tab == VaultTab.SETTINGS && _selectedTab.value == VaultTab.SETTINGS) {
            _settingsSection.value = SettingsSection.HUB
        }
        _selectedTab.value = tab
        if (tab == VaultTab.VAULT || tab == VaultTab.SETTINGS) {
            refreshLibrary()
        }
    }

    fun openSettingsSection(section: SettingsSection) {
        _settingsSection.value = section
        _selectedTab.value = VaultTab.SETTINGS
        refreshLibrary()
    }

    fun setSettingsSection(section: SettingsSection) {
        _settingsSection.value = section
    }

    fun updateUrlInput(value: String) {
        _urlInput.value = value
    }

    fun receiveSharedText(sharedText: String) {
        val extracted = UrlExtractor.extract(sharedText)
        if (extracted.isNotEmpty()) {
            _urlInput.value = extracted.joinToString("\n")
            _selectedTab.value = VaultTab.HOME
            _feedbackMessage.value = "${extracted.size} enlace(s) capturado(s) desde Compartir"
        }
    }

    fun refreshStoragePermission() {
        _hasStoragePermission.value = checkStoragePermission()
        if (_hasStoragePermission.value) {
            viewModelScope.launch(Dispatchers.IO) {
                app.libraryRepo.ensureBaseDirectories()
                refreshLibraryInternal()
            }
        }
    }

    fun updateConfig(transform: (DownloadConfig) -> DownloadConfig) {
        val next = transform(config.value)
        viewModelScope.launch {
            app.configRepo.save(next)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            app.configRepo.saveThemeMode(mode)
        }
    }

    fun saveGithubRepo(repoSlug: String) {
        val trimmed = repoSlug.trim()
        if (!GitHubReleaseParser.isValidRepoSlug(trimmed)) {
            _feedbackMessage.value = "Formato inválido. Usa usuario/repositorio"
            return
        }
        viewModelScope.launch {
            app.configRepo.saveGithubRepo(trimmed)
            _feedbackMessage.value = "Repositorio actualizado a $trimmed"
        }
    }

    fun setIncludePrereleases(enabled: Boolean) {
        viewModelScope.launch {
            app.configRepo.saveIncludePrereleases(enabled)
        }
    }

    fun setReactiveBackground(enabled: Boolean) {
        viewModelScope.launch {
            app.configRepo.saveReactiveBackground(enabled)
        }
    }

    fun clearCacheAndTemp() {
        viewModelScope.launch(Dispatchers.IO) {
            val summary = app.clearCacheAndTemp()
            refreshLibraryInternal()
            val mb = summary.freedBytes / (1024.0 * 1024.0)
            _feedbackMessage.value = if (summary.freedBytes > 0L) {
                "Caché liberada: %.1f MB".format(mb)
            } else {
                "Sin residuos temporales que limpiar"
            }
        }
    }

    fun checkAppUpdate(silent: Boolean = false) {
        viewModelScope.launch {
            val repo = app.configRepo.githubRepoFlow.first()
            val pre = app.configRepo.includePrereleasesFlow.first()
            val result = app.appUpdateManager.checkForUpdate(
                repoSlug = repo,
                includePrereleases = pre,
                silent = silent
            )
            if (!silent && !result.message.isNullOrBlank()) {
                _feedbackMessage.value = result.message
            }
        }
    }

    fun downloadAndInstallAppUpdate() {
        val release = appUpdateState.value.release ?: return
        viewModelScope.launch {
            val apk = app.appUpdateManager.downloadUpdate(release)
            if (apk != null) {
                _pendingInstallApkPath.value = apk.absolutePath
            } else {
                _feedbackMessage.value = appUpdateState.value.message ?: "No se pudo descargar la actualización"
            }
        }
    }

    fun triggerInstallDownloadedApk() {
        val path = appUpdateState.value.downloadedApkPath ?: return
        _pendingInstallApkPath.value = path
    }

    fun consumePendingInstall() {
        _pendingInstallApkPath.value = null
    }

    fun enqueueFromInput() {
        val urls = UrlExtractor.extract(_urlInput.value)
        if (urls.isEmpty()) {
            _feedbackMessage.value = "No se detectaron enlaces http/https válidos"
            return
        }
        val activeConfig = config.value
        app.enqueueDownloads(urls, activeConfig)
        _urlInput.value = ""
        _feedbackMessage.value = "${urls.size} tarea(s) enviada(s) a la cola"
        _selectedTab.value = VaultTab.QUEUE
    }

    fun retryTask(task: DownloadTask) {
        app.retryDownload(task.id)
        _feedbackMessage.value = "Reintentando en la misma tarea"
    }

    fun cancelTask(taskId: String) {
        app.queueEngine.cancel(taskId)
    }

    fun clearFinishedTasks() {
        app.queueEngine.clearFinished()
    }

    fun refreshLibrary() {
        viewModelScope.launch(Dispatchers.IO) {
            _libraryState.value = _libraryState.value.copy(isLoading = true)
            refreshLibraryInternal()
        }
    }

    private fun refreshLibraryInternal() {
        app.libraryRepo.ensureBaseDirectories()
        val audioFolders = app.libraryRepo.listFolders(MediaMode.AUDIO)
        val videoFolders = app.libraryRepo.listFolders(MediaMode.VIDEO)
        val items = app.libraryRepo.listAllItems(null)
        val freeGb = app.libraryRepo.freeStorageGb()
        val cacheBytes = app.calculateCacheAndTempBytes()
        _libraryState.value = VaultLibraryUiState(
            audioFolders = audioFolders,
            videoFolders = videoFolders,
            items = items,
            freeStorageGb = freeGb,
            cacheSizeBytes = cacheBytes,
            isLoading = false
        )
    }

    fun createFolder(mode: MediaMode, name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val created = app.libraryRepo.createFolder(mode, name)
            if (created != null) {
                refreshLibraryInternal()
                _feedbackMessage.value = "Carpeta '${created.name}' lista"
            } else {
                _feedbackMessage.value = "Nombre de carpeta inválido"
            }
        }
    }

    fun moveItem(item: VaultMediaItem, targetFolder: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = app.libraryRepo.moveItemToFolder(item.path, item.mode, targetFolder)
            refreshLibraryInternal()
            _feedbackMessage.value = if (ok) "Movido a $targetFolder" else "No se pudo mover el archivo"
        }
    }

    fun deleteItem(item: VaultMediaItem) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = app.libraryRepo.deleteItem(item)
            refreshLibraryInternal()
            _feedbackMessage.value = if (ok) "Archivo eliminado" else "No se pudo eliminar"
        }
    }

    fun rebuildPlaylists() {
        viewModelScope.launch(Dispatchers.IO) {
            app.libraryRepo.rebuildAllAudioPlaylists()
            refreshLibraryInternal()
            _feedbackMessage.value = "Playlists .m3u8 actualizadas"
        }
    }

    fun updateYtDlp(nightly: Boolean = false) {
        viewModelScope.launch {
            when (val res = app.engineBridge.updateYtDlp(nightly)) {
                is UpdateResult.Updated -> _feedbackMessage.value = "Motor actualizado a ${res.version}"
                is UpdateResult.Failed -> _feedbackMessage.value = "Error al actualizar: ${res.reason}"
            }
        }
    }

    fun repairSplitVideos() {
        viewModelScope.launch {
            val summary: RepairSummary = app.engineBridge.repairSplitVideos()
            refreshLibrary()
            _feedbackMessage.value =
                "Reparación: ${summary.mergedCount} unidos, ${summary.errorCount} errores"
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    private fun checkStoragePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }
}
