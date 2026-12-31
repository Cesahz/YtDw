package com.mediavault.app.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import com.mediavault.app.data.DiagnosticLogger
import com.mediavault.core.update.AppReleaseInfo
import com.mediavault.core.update.AtomicEngineUpdater
import com.mediavault.core.update.DeltaApkPatcher
import com.mediavault.core.update.DeltaPatchResult
import com.mediavault.core.update.GitHubReleaseParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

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
    val currentVersion: String = "0.5.0",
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
    private val currentVersion: String,
    private val diagnosticLogger: DiagnosticLogger? = null
) {

    private val _state = MutableStateFlow(AppUpdateState(currentVersion = currentVersion))
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()
    private val checkMutex = Mutex()
    private val downloadMutex = Mutex()

    suspend fun checkForUpdate(
        repoSlug: String,
        includePrereleases: Boolean = false,
        silent: Boolean = false
    ): AppUpdateState = checkMutex.withLock { withContext(Dispatchers.IO) {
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
    } }

    suspend fun downloadUpdate(release: AppReleaseInfo): File? {
        if (!downloadMutex.tryLock()) return null
        return try {
            downloadUpdateLocked(release)
        } finally {
            downloadMutex.unlock()
        }
    }

    private suspend fun downloadUpdateLocked(release: AppReleaseInfo): File? = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Limpiar APKs y parches antiguos en caché para no desperdiciar almacenamiento
        updatesDir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".apk") || file.name.endsWith(".tmp") || file.name.endsWith(".ydelta")) {
                file.delete()
            }
        }

        val safeApkName = File(release.apkFileName).name
            .takeIf { it.isNotBlank() && it != "." && it != ".." }
            ?: run {
                _state.value = _state.value.copy(
                    phase = AppUpdatePhase.ERROR,
                    message = "Nombre de archivo APK inválido en el lanzamiento"
                )
                return@withContext null
            }
        val finalFile = File(updatesDir, safeApkName)
        if (finalFile.canonicalFile.parentFile != updatesDir.canonicalFile) {
            _state.value = _state.value.copy(
                phase = AppUpdatePhase.ERROR,
                message = "Ruta de actualización inválida"
            )
            return@withContext null
        }

        val expectedApkHash = release.checksumsUrl
            ?.takeIf { it.isNotBlank() }
            ?.let { downloadText(it) }
            ?.let { AtomicEngineUpdater.parseExpectedSha256(it, safeApkName) }

        if (expectedApkHash.isNullOrBlank()) {
            diagnosticLogger?.log(
                "UPDATE",
                "Actualización bloqueada para ${release.tagName}: falta checksum SHA-256 verificable"
            )
            _state.value = _state.value.copy(
                phase = AppUpdatePhase.ERROR,
                message = "No se encontró un checksum SHA-256 válido para verificar esta actualización"
            )
            return@withContext null
        }

        // Intentar actualización ligera por parche delta (~3–6 MB) si existe para la versión instalada
        val repoSlug = _state.value.repoSlug.trim()
        val delta = release.findDeltaForInstalledVersion(currentVersion)
            ?: if (release.deltaPatches.isEmpty() && GitHubReleaseParser.isValidRepoSlug(repoSlug)) {
                val fromTag = "v${currentVersion.trim().removePrefix("v").removePrefix("V")}"
                val deltaPrefix = if (com.mediavault.app.BuildConfig.IS_FOSS_FLAVOR) "YtDw-foss-delta" else "YtDw-delta"
                val fileName = "$deltaPrefix-from-$fromTag-to-${release.tagName}.ydelta"
                com.mediavault.core.update.DeltaPatchInfo(
                    fromTag = fromTag,
                    fileName = fileName,
                    downloadUrl = "https://github.com/$repoSlug/releases/download/${release.tagName}/$fileName",
                    sizeBytes = 0L
                )
            } else {
                null
            }
        val installedApk = runCatching { File(context.applicationInfo.sourceDir) }.getOrNull()
            ?.takeIf { it.isFile && it.canRead() }
        if (delta != null && installedApk != null) {
            val patched = tryDownloadAndApplyDelta(
                updatesDir = updatesDir,
                release = release,
                deltaUrl = delta.downloadUrl,
                deltaSize = delta.sizeBytes,
                installedApk = installedApk,
                finalApk = finalFile,
                expectedApkHash = expectedApkHash
            )
            if (patched != null) return@withContext patched
        }

        // Respaldo automático y universal: descarga del APK completo firmado
        val tmpFile = File(updatesDir, "$safeApkName.tmp")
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
            downloadFileWithProgress(release.apkDownloadUrl, release.apkSizeBytes, tmpFile)

            _state.value = _state.value.copy(message = "Verificando integridad SHA-256...")
            val actualHash = AtomicEngineUpdater.computeSha256(tmpFile)
            if (!actualHash.equals(expectedApkHash, ignoreCase = true)) {
                tmpFile.delete()
                throw IllegalStateException("La verificación SHA-256 no coincide")
            }

            if (!verifyApkSigningCertificate(tmpFile)) {
                tmpFile.delete()
                throw IllegalStateException("El certificado de firma del APK no coincide con la app instalada")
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
            diagnosticLogger?.log("UPDATE", "Error descargando actualización ${release.tagName}", ex)
            _state.value = _state.value.copy(
                phase = AppUpdatePhase.ERROR,
                message = "Error al descargar: ${ex.message ?: "fallo de red"}"
            )
            null
        }
    }

    private fun tryDownloadAndApplyDelta(
        updatesDir: File,
        release: AppReleaseInfo,
        deltaUrl: String,
        deltaSize: Long,
        installedApk: File,
        finalApk: File,
        expectedApkHash: String?
    ): File? {
        val patchFile = File(updatesDir, "update.ydelta")
        return try {
            val sizeTag = if (deltaSize > 0L) " (%.1f MB)".format(deltaSize / (1024.0 * 1024.0)) else ""
            _state.value = _state.value.copy(
                phase = AppUpdatePhase.DOWNLOADING,
                release = release,
                downloadProgress = 0f,
                downloadedBytes = 0L,
                totalBytes = deltaSize,
                downloadedApkPath = null,
                message = "Descargando parche ligero ${release.tagName}$sizeTag..."
            )
            downloadFileWithProgress(deltaUrl, deltaSize, patchFile)
            _state.value = _state.value.copy(message = "Aplicando parche delta y verificando SHA-256...")
            when (val res = DeltaApkPatcher.applyPatch(installedApk, patchFile, finalApk, expectedApkHash)) {
                is DeltaPatchResult.Success -> {
                    patchFile.delete()
                    if (!verifyApkSigningCertificate(res.outputFile)) {
                        res.outputFile.delete()
                        diagnosticLogger?.log("DELTA_UPDATE", "Fallback: certificado de firma no coincide tras parche delta")
                        return null
                    }
                    _state.value = _state.value.copy(
                        phase = AppUpdatePhase.READY_TO_INSTALL,
                        downloadProgress = 100f,
                        downloadedApkPath = res.outputFile.absolutePath,
                        message = "Actualización ligera lista para instalar"
                    )
                    res.outputFile
                }
                is DeltaPatchResult.Failed -> {
                    patchFile.delete()
                    diagnosticLogger?.log("DELTA_UPDATE", "Fallback a APK completo: ${res.reason}")
                    null
                }
            }
        } catch (ex: Exception) {
            patchFile.delete()
            diagnosticLogger?.log("DELTA_UPDATE", "Error en parche delta, usando APK completo", ex)
            null
        }
    }

    private fun downloadFileWithProgress(url: String, fallbackLength: Long, destFile: File) {
        val conn = openGitHubConnection(url, acceptJson = false)
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("HTTP ${conn.responseCode}")
            }
            val contentLength = conn.contentLengthLong.takeIf { it > 0L } ?: fallbackLength
            var downloaded = 0L
            val buffer = ByteArray(16 * 1024)
            conn.inputStream.use { input ->
                FileOutputStream(destFile).use { output ->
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
        } finally {
            runCatching { conn.errorStream?.close() }
            conn.disconnect()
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
                val parsed = GitHubReleaseParser.parseSingleRelease(
                    latestBody,
                    preferFoss = com.mediavault.app.BuildConfig.IS_FOSS_FLAVOR
                )
                if (parsed != null) return parsed
            }
        }

        val listBody = fetchApiJsonWithEtag(
            url = "https://api.github.com/repos/$repoSlug/releases?per_page=10",
            cacheKey = "list_$repoSlug"
        ) ?: return null
        return GitHubReleaseParser.parseReleaseList(
            listBody,
            includePrereleases,
            preferFoss = com.mediavault.app.BuildConfig.IS_FOSS_FLAVOR
        )
    }

    private fun fetchApiJsonWithEtag(url: String, cacheKey: String): String? {
        val cachedEtag = prefs.getString("etag_$cacheKey", null)
        val cachedBody = prefs.getString("body_$cacheKey", null)
        val conn = openGitHubConnection(url, acceptJson = true).apply {
            if (!cachedEtag.isNullOrBlank() && !cachedBody.isNullOrBlank()) {
                setRequestProperty("If-None-Match", cachedEtag)
            }
        }
        return try {
            when (conn.responseCode) {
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
        } finally {
            runCatching { conn.errorStream?.close() }
            conn.disconnect()
        }
    }

    private fun fetchFromAtomFeed(repoSlug: String, includePrereleases: Boolean): AppReleaseInfo? {
        val conn = openGitHubConnection("https://github.com/$repoSlug/releases.atom", acceptJson = false)
        val xml = try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            runCatching { conn.errorStream?.close() }
            conn.disconnect()
        }
        val parsed = GitHubReleaseParser.parseAtomFeed(
            xml,
            repoSlug,
            includePrereleases,
            preferFoss = com.mediavault.app.BuildConfig.IS_FOSS_FLAVOR
        ) ?: return null
        val apkSize = probeContentLength(parsed.apkDownloadUrl)
        return parsed.copy(apkSizeBytes = apkSize)
    }

    private fun probeContentLength(url: String): Long = runCatching {
        val conn = openGitHubConnection(url, acceptJson = false).apply {
            requestMethod = "HEAD"
        }
        try {
            if (conn.responseCode in 200..399) conn.contentLengthLong.coerceAtLeast(0L) else 0L
        } finally {
            runCatching { conn.errorStream?.close() }
            conn.disconnect()
        }
    }.getOrDefault(0L)

    private fun downloadText(url: String): String? = runCatching {
        val conn = openGitHubConnection(url, acceptJson = false)
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            runCatching { conn.errorStream?.close() }
            conn.disconnect()
        }
    }.getOrNull()

    private fun openGitHubConnection(url: String, acceptJson: Boolean): HttpURLConnection {
        val cleanUrl = url.trim()
        require(cleanUrl.startsWith("https://", ignoreCase = true)) {
            "Solo se permiten URLs HTTPS para actualizaciones"
        }
        return (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "YtDw/$currentVersion")
            if (acceptJson) {
                setRequestProperty("Accept", "application/vnd.github+json")
            }
        }
    }

    private fun verifyApkSigningCertificate(apkFile: File): Boolean {
        val installedSigners = readPackageSigningDigests(installedPackage = true, apkPath = null)
        // Fail closed: nunca permitir instalar si no se pudo verificar la firma instalada
        if (installedSigners.isEmpty()) return false
        val candidateSigners = readPackageSigningDigests(installedPackage = false, apkPath = apkFile.absolutePath)
        if (candidateSigners.isEmpty()) return false
        return candidateSigners.any { it in installedSigners }
    }

    @Suppress("DEPRECATION")
    private fun readPackageSigningDigests(installedPackage: Boolean, apkPath: String?): Set<String> {
        val pm = context.packageManager ?: return emptySet()
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val info: PackageInfo? = runCatching {
            if (installedPackage) {
                pm.getPackageInfo(context.packageName, flags)
            } else {
                apkPath?.let { pm.getPackageArchiveInfo(it, flags) }
            }
        }.getOrNull()
        val rawSignatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info?.signingInfo
            if (signingInfo == null) null
            else if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
            else signingInfo.signingCertificateHistory
        } else {
            info?.signatures
        } ?: return emptySet()
        val md = MessageDigest.getInstance("SHA-256")
        return rawSignatures.mapTo(HashSet()) { sig ->
            md.digest(sig.toByteArray()).joinToString("") { b -> "%02x".format(b) }
        }
    }
}
