package com.mediavault.app.ui

import android.app.Application
import android.os.Build
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mediavault.app.MediaVaultApp
import com.mediavault.app.data.ThemeMode
import com.mediavault.app.data.VaultFolderInfo
import com.mediavault.app.data.VaultMediaItem
import com.mediavault.app.engine.EngineState
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.model.MediaMode
import com.mediavault.core.queue.DownloadTask
import com.mediavault.core.repair.RepairSummary
import com.mediavault.core.update.UpdateResult
import com.mediavault.core.url.UrlExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class VaultTab(val label: String) {
    HOME("Inicio"),
    QUEUE("Cola"),
    VAULT("Bóveda"),
    SETTINGS("Ajustes")
}

data class VaultLibraryUiState(
    val audioFolders: List<VaultFolderInfo> = emptyList(),
    val videoFolders: List<VaultFolderInfo> = emptyList(),
    val items: List<VaultMediaItem> = emptyList(),
    val freeStorageGb: Double = 0.0,
    val isLoading: Boolean = false
)

class VaultViewModel(application: Application) : AndroidViewModel(application) {

    private val app: MediaVaultApp = application as MediaVaultApp

    val config: StateFlow<DownloadConfig> = app.configRepo.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DownloadConfig())

    val themeMode: StateFlow<ThemeMode> = app.configRepo.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.OLED_DARK)

    val engineState: StateFlow<EngineState> = app.engineBridge.state

    val tasks: StateFlow<List<DownloadTask>> = app.queueEngine.tasks

    private val _selectedTab = MutableStateFlow(VaultTab.HOME)
    val selectedTab: StateFlow<VaultTab> = _selectedTab.asStateFlow()

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    private val _hasStoragePermission = MutableStateFlow(checkStoragePermission())
    val hasStoragePermission: StateFlow<Boolean> = _hasStoragePermission.asStateFlow()

    private val _libraryState = MutableStateFlow(VaultLibraryUiState())
    val libraryState: StateFlow<VaultLibraryUiState> = _libraryState.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    val vaultRootPath: String get() = app.vaultPolicy.rootDir

    init {
        refreshLibrary()
    }

    fun selectTab(tab: VaultTab) {
        _selectedTab.value = tab
        if (tab == VaultTab.VAULT || tab == VaultTab.SETTINGS) {
            refreshLibrary()
        }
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
        app.enqueueDownloads(listOf(task.url), task.config)
        _feedbackMessage.value = "Reintentando descarga"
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
        _libraryState.value = VaultLibraryUiState(
            audioFolders = audioFolders,
            videoFolders = videoFolders,
            items = items,
            freeStorageGb = freeGb,
            isLoading = false
        )
    }

    fun createFolder(mode: MediaMode, name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val created = app.libraryRepo.createFolder(mode, name)
            if (created != null) {
                refreshLibraryInternal()
                _feedbackMessage.value = "Carpeta '${created.name}' lista en ${mode.name.lowercase()}"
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
                is UpdateResult.Updated -> _feedbackMessage.value = "yt-dlp actualizado a ${res.version}"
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
