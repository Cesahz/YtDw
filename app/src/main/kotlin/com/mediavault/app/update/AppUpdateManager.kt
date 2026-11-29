package com.mediavault.app.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.mediavault.core.update.AppReleaseInfo
import com.mediavault.core.update.AtomicEngineUpdater
import com.mediavault.core.update.GitHubReleaseParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

enum class AppUpdatePhase {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    DOWNLOADING,
    READY_TO_INSTALL,
    ERROR
}

data class AppUpdateState(
    val phase: AppUpdatePhase = AppUpdatePhase.IDLE,
    val currentVersion: String = "0.2.3-rc.2",
    val repoSlug: String = "",
    val release: AppReleaseInfo? = null,
    val downloadProgress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadedApkPath: String? = null,
    val message: String? = null
)

class AppUpdateManager(
    private val context: Context,
    private val currentVersion: String
) {

    private val _state = MutableStateFlow(AppUpdateState(currentVersion = currentVersion))
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    suspend fun checkForUpdate(
        repoSlug: String,
        includePrereleases: Boolean = false,
        silent: Boolean = false
    ): AppUpdateState = withContext(Dispatchers.IO) {
        val cleanSlug = repoSlug.trim()
        if (!GitHubReleaseParser.isValidRepoSlug(cleanSlug)) {
            val next = _state.value.copy(
                phase = if (silent) AppUpdatePhase.IDLE else AppUpdatePhase.ERROR,
                repoSlug = cleanSlug,
                message = if (silent) null else "Formato de repositorio inválido (usa usuario/repositorio)"
            )
            _state.value = next
            return@withContext next
        }

        if (!silent) {
            _state.value = _state.value.copy(
                phase = AppUpdatePhase.CHECKING,
                repoSlug = cleanSlug,
                message = "Buscando actualizaciones..."
            )
        }

        try {
            val release = fetchRelease(cleanSlug, includePrereleases)
            if (release == null) {
                val next = _state.value.copy(
                    phase = if (silent) AppUpdatePhase.IDLE else AppUpdatePhase.UP_TO_DATE,
                    repoSlug = cleanSlug,
                    release = null,
                    message = if (silent) null else "No hay lanzamientos publicados en $cleanSlug"
                )
                _state.value = next
                return@withContext next
            }

            if (GitHubReleaseParser.isUpdateAvailable(currentVersion, release)) {
                val next = _state.value.copy(
                    phase = AppUpdatePhase.UPDATE_AVAILABLE,
                    repoSlug = cleanSlug,
                    release = release,
                    downloadProgress = 0f,
                    downloadedBytes = 0L,
                    totalBytes = release.apkSizeBytes,
                    downloadedApkPath = null,
                    message = "Nueva versión ${release.tagName} disponible"
                )
                _state.value = next
                next
            } else {
                val next = _state.value.copy(
                    phase = if (silent) AppUpdatePhase.IDLE else AppUpdatePhase.UP_TO_DATE,
                    repoSlug = cleanSlug,
                    release = release,
                    message = if (silent) null else "Ya tienes la versión más reciente (v$currentVersion)"
                )
                _state.value = next
                next
            }
        } catch (ex: Exception) {
            val next = _state.value.copy(
                phase = if (silent) AppUpdatePhase.IDLE else AppUpdatePhase.ERROR,
                repoSlug = cleanSlug,
                message = if (silent) null else "No se pudo consultar GitHub: ${ex.message ?: "error de red"}"
            )
            _state.value = next
            next
        }
    }

    suspend fun downloadUpdate(release: AppReleaseInfo): File? = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Limpiar APKs antiguos en caché para no desperdiciar almacenamiento
        updatesDir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".apk") || file.name.endsWith(".tmp")) {
                file.delete()
            }
        }

        val tmpFile = File(updatesDir, "${release.apkFileName}.tmp")
        val finalFile = File(updatesDir, release.apkFileName)

        _state.value = _state.value.copy(
            phase = AppUpdatePhase.DOWNLOADING,
            release = release,
            downloadProgress = 0f,
            downloadedBytes = 0L,
            totalBytes = release.apkSizeBytes,
            downloadedApkPath = null,
            message = "Descargando ${release.tagName}..."
        )

        try {
            val conn = openGitHubConnection(release.apkDownloadUrl, acceptJson = false)
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("HTTP ${conn.responseCode}")
            }

            val contentLength = conn.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
            var downloaded = 0L
            val buffer = ByteArray(16 * 1024)

            conn.inputStream.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val pct = if (contentLength > 0L) {
                            ((downloaded * 100f) / contentLength).coerceIn(0f, 100f)
                        } else {
                            0f
                        }
                        _state.value = _state.value.copy(
                            downloadProgress = pct,
                            downloadedBytes = downloaded,
                            totalBytes = contentLength
                        )
                    }
                }
            }

            // Verificar SHA-256 si el release incluye SHA256SUMS.txt
            if (!release.checksumsUrl.isNullOrBlank()) {
                _state.value = _state.value.copy(message = "Verificando integridad SHA-256...")
                val sumsText = downloadText(release.checksumsUrl!!)
                val expectedHash = sumsText?.let {
                    AtomicEngineUpdater.parseExpectedSha256(it, release.apkFileName)
                }
                if (expectedHash != null) {
                    val actualHash = AtomicEngineUpdater.computeSha256(tmpFile)
                    if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                        tmpFile.delete()
                        throw IllegalStateException("La verificación SHA-256 no coincide")
                    }
                }
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tmpFile.renameTo(finalFile)) {
                tmpFile.copyTo(finalFile, overwrite = true)
                tmpFile.delete()
            }

            _state.value = _state.value.copy(
                phase = AppUpdatePhase.READY_TO_INSTALL,
                downloadProgress = 100f,
                downloadedApkPath = finalFile.absolutePath,
                message = "Actualización lista para instalar"
            )
            finalFile
        } catch (ex: Exception) {
            tmpFile.delete()
            _state.value = _state.value.copy(
                phase = AppUpdatePhase.ERROR,
                message = "Error al descargar: ${ex.message ?: "fallo de red"}"
            )
            null
        }
    }

    fun buildInstallIntent(apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Limpia APKs de actualización ya instalados o temporales residuales de cacheDir/updates/.
     */
    fun cleanupStaleApks(): Long {
        val updatesDir = File(context.cacheDir, "updates")
        if (!updatesDir.isDirectory) return 0L
        var freed = 0L
        updatesDir.listFiles()?.forEach { file ->
            if (file.isFile && (file.name.endsWith(".apk") || file.name.endsWith(".tmp"))) {
                val len = file.length()
                if (file.delete()) freed += len
            }
        }
        return freed
    }

    fun updatesCacheSizeBytes(): Long {
        val updatesDir = File(context.cacheDir, "updates")
        return com.mediavault.core.storage.TempStorageCleaner.calculateSizeBytes(updatesDir)
    }

    private val prefs by lazy {
        context.getSharedPreferences("ytdw_update_cache", Context.MODE_PRIVATE)
    }

    private fun fetchRelease(repoSlug: String, includePrereleases: Boolean): AppReleaseInfo? {
        val apiResult = runCatching { fetchFromGitHubApiWithEtag(repoSlug, includePrereleases) }
        val apiRelease = apiResult.getOrNull()
        if (apiRelease != null) return apiRelease

        // Si api.github.com devolvió HTTP 403/429 (límite 60/h por IP) o error temporal, usar feed Atom público
        val atomRelease = runCatching { fetchFromAtomFeed(repoSlug, includePrereleases) }.getOrNull()
        if (atomRelease != null) return atomRelease

        // Si ambos fallaron, propagar la causa original si existió
        apiResult.exceptionOrNull()?.let { throw it }
        return null
    }

    private fun fetchFromGitHubApiWithEtag(repoSlug: String, includePrereleases: Boolean): AppReleaseInfo? {
        if (!includePrereleases) {
            val latestBody = fetchApiJsonWithEtag(
                url = "https://api.github.com/repos/$repoSlug/releases/latest",
                cacheKey = "latest_$repoSlug"
            )
            if (latestBody != null) {
                val parsed = GitHubReleaseParser.parseSingleRelease(latestBody)
                if (parsed != null) return parsed
            }
        }

        val listBody = fetchApiJsonWithEtag(
            url = "https://api.github.com/repos/$repoSlug/releases?per_page=10",
            cacheKey = "list_$repoSlug"
        ) ?: return null
        return GitHubReleaseParser.parseReleaseList(listBody, includePrereleases)
    }

    private fun fetchApiJsonWithEtag(url: String, cacheKey: String): String? {
        val cachedEtag = prefs.getString("etag_$cacheKey", null)
        val cachedBody = prefs.getString("body_$cacheKey", null)
        val conn = openGitHubConnection(url, acceptJson = true).apply {
            if (!cachedEtag.isNullOrBlank() && !cachedBody.isNullOrBlank()) {
                setRequestProperty("If-None-Match", cachedEtag)
            }
        }
        return when (conn.responseCode) {
            HttpURLConnection.HTTP_NOT_MODIFIED -> cachedBody
            HttpURLConnection.HTTP_OK -> {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val newEtag = conn.getHeaderField("ETag")
                if (!newEtag.isNullOrBlank()) {
                    prefs.edit()
                        .putString("etag_$cacheKey", newEtag)
                        .putString("body_$cacheKey", body)
                        .apply()
                }
                body
            }
            HttpURLConnection.HTTP_NOT_FOUND -> null
            else -> throw IllegalStateException("HTTP ${conn.responseCode}")
        }
    }

    private fun fetchFromAtomFeed(repoSlug: String, includePrereleases: Boolean): AppReleaseInfo? {
        val conn = openGitHubConnection("https://github.com/$repoSlug/releases.atom", acceptJson = false)
        if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
        val xml = conn.inputStream.bufferedReader().use { it.readText() }
        val parsed = GitHubReleaseParser.parseAtomFeed(xml, repoSlug, includePrereleases) ?: return null
        val apkSize = probeContentLength(parsed.apkDownloadUrl)
        return parsed.copy(apkSizeBytes = apkSize)
    }

    private fun probeContentLength(url: String): Long = runCatching {
        val conn = openGitHubConnection(url, acceptJson = false).apply {
            requestMethod = "HEAD"
        }
        if (conn.responseCode in 200..399) conn.contentLengthLong.coerceAtLeast(0L) else 0L
    }.getOrDefault(0L)

    private fun downloadText(url: String): String? = runCatching {
        val conn = openGitHubConnection(url, acceptJson = false)
        if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
        conn.inputStream.bufferedReader().use { it.readText() }
    }.getOrNull()

    private fun openGitHubConnection(url: String, acceptJson: Boolean): HttpURLConnection {
        return (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "YtDw/$currentVersion")
            if (acceptJson) {
                setRequestProperty("Accept", "application/vnd.github+json")
            }
        }
    }
}
