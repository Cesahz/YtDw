package com.mediavault.app.data

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.mediavault.core.library.MappedFolderNoiseFilter
import com.mediavault.core.model.MediaMode
import com.mediavault.core.storage.PlaylistM3u8Builder
import com.mediavault.core.storage.VaultPathPolicy
import java.io.File

data class VaultFolderInfo(
    val mode: MediaMode,
    val name: String,
    val path: String,
    val itemCount: Int,
    val totalBytes: Long,
    val hasPlaylistM3u8: Boolean,
    val latestModified: Long = 0L,
    val previewCoverPath: String? = null,
    val previewMediaPath: String? = null,
    val isMappedExternal: Boolean = false
)

data class VaultMediaItem(
    val mode: MediaMode,
    val folderName: String,
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val videoId: String? = null,
    val coverPath: String? = null,
    val isClip: Boolean = false,
    val durationMs: Long = 0L,
    val artist: String? = null,
    val album: String? = null,
    val cleanTitle: String? = null,
    val isMappedExternal: Boolean = false,
    val isFavorite: Boolean = false
) {
    val displayTitle: String
        get() = cleanTitle?.takeIf { it.isNotBlank() } ?: name.substringBeforeLast('.').ifBlank { name }
}

class VaultLibraryRepository(
    private val context: Context,
    private val policy: VaultPathPolicy
) {

    fun ensureBaseDirectories() {
        File(policy.mediaRoot(MediaMode.AUDIO)).mkdirs()
        File(policy.mediaRoot(MediaMode.VIDEO)).mkdirs()
        File(policy.clipsRoot(MediaMode.AUDIO)).mkdirs()
        File(policy.clipsRoot(MediaMode.VIDEO)).mkdirs()
        File(policy.metaDir()).mkdirs()
        File(policy.coversDir()).mkdirs()
        File(policy.tempDir()).mkdirs()
        File(policy.tempDir(), ".nomedia").runCatching { createNewFile() }
        File(policy.metaDir(), ".nomedia").runCatching { createNewFile() }
        File(policy.coversDir(), ".nomedia").runCatching { createNewFile() }
        migrateLegacySinglesFolder(MediaMode.AUDIO)
        migrateLegacySinglesFolder(MediaMode.VIDEO)
    }

    /**
     * Migra de forma segura y sin pérdida de datos la raíz heredada `Download/media/` hacia
     * `Download/YtDw/` si detecta la estructura propia de YtDw, actualizando las rutas en Room.
     */
    suspend fun migrateLegacyVaultRootIfNeeded(
        downloadsRoot: File,
        downloadedMediaDao: DownloadedMediaDao?
    ): Int {
        val legacyRoot = File(downloadsRoot, VaultPathPolicy.LEGACY_ROOT_FOLDER_NAME)
        val newRoot = File(policy.rootDir)
        if (!legacyRoot.isDirectory || legacyRoot.absolutePath == newRoot.absolutePath) return 0

        val hasSignature = File(legacyRoot, "audio").isDirectory ||
            File(legacyRoot, "video").isDirectory ||
            File(legacyRoot, ".meta").isDirectory
        if (!hasSignature) return 0

        ensureBaseDirectories()
        var movedFiles = 0
        val scannedPaths = mutableListOf<String>()

        fun moveTree(srcDir: File, destDir: File) {
            if (!srcDir.isDirectory) return
            destDir.mkdirs()
            srcDir.listFiles().orEmpty().forEach { child ->
                val target = File(destDir, child.name)
                if (child.isDirectory) {
                    moveTree(child, target)
                    if (child.listFiles().isNullOrEmpty()) child.delete()
                } else if (child.isFile) {
                    if (!target.exists()) {
                        val moved = child.renameTo(target) || runCatching {
                            child.copyTo(target, overwrite = false)
                            child.delete()
                        }.getOrDefault(false)
                        if (moved) {
                            movedFiles++
                            if (!target.name.startsWith(".")) scannedPaths += target.absolutePath
                        }
                    } else {
                        // Si ya existe en destino con mismo tamaño, limpiar duplicado heredado
                        if (child.length() == target.length()) child.delete()
                    }
                }
            }
        }

        moveTree(File(legacyRoot, "audio"), File(newRoot, "audio"))
        moveTree(File(legacyRoot, "video"), File(newRoot, "video"))
        moveTree(File(legacyRoot, "clips"), File(newRoot, "clips"))
        moveTree(File(legacyRoot, ".meta"), File(newRoot, ".meta"))
        // Limpiar .tmp y carpeta raíz heredada si quedaron vacías
        File(legacyRoot, ".tmp").deleteRecursively()
        if (legacyRoot.listFiles().isNullOrEmpty()) {
            legacyRoot.delete()
        }

        if (movedFiles > 0) {
            runCatching {
                downloadedMediaDao?.migrateRootPrefix(
                    oldPrefix = legacyRoot.absolutePath,
                    newPrefix = newRoot.absolutePath
                )
            }
            rebuildAllAudioPlaylists()
            scanFiles(scannedPaths)
        }
        return movedFiles
    }

    /**
     * Migra automáticamente la carpeta heredada `sueltos/` de versiones previas hacia `General/`
     * para mantener una biblioteca limpia y uniforme sin perder ningún archivo descargado.
     */
    private fun migrateLegacySinglesFolder(mode: MediaMode) {
        val root = File(policy.mediaRoot(mode))
        val legacyDir = File(root, "sueltos")
        if (!legacyDir.isDirectory) return

        val children = legacyDir.listFiles().orEmpty()
        val mediaFiles = children.filter { it.isFile && isMediaFile(it, mode) }
        if (mediaFiles.isEmpty()) {
            children.forEach { it.delete() }
            legacyDir.delete()
            return
        }

        val targetDir = File(root, policy.singlesFolderName)
        if (!targetDir.exists()) targetDir.mkdirs()

        val movedPaths = mutableListOf<String>()
        for (file in mediaFiles) {
            val dest = File(targetDir, file.name)
            val ok = file.renameTo(dest) || runCatching {
                file.copyTo(dest, overwrite = true)
                file.delete()
            }.getOrDefault(false)
            if (ok) movedPaths += dest.absolutePath
        }

        // Eliminar playlist vieja y carpeta legacy si ya quedó vacía
        File(legacyDir, "playlist.m3u8").delete()
        val remaining = legacyDir.listFiles()
        if (remaining == null || remaining.isEmpty()) {
            legacyDir.delete()
        }

        if (movedPaths.isNotEmpty()) {
            if (mode == MediaMode.AUDIO) rebuildM3u8(targetDir)
            scanFiles(movedPaths)
        }
    }

    fun listFolders(mode: MediaMode): List<VaultFolderInfo> {
        val root = File(policy.mediaRoot(mode))
        if (!root.isDirectory) return emptyList()

        return root.listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith(".") }
            ?.mapNotNull { dir ->
                val mediaFiles = dir.listFiles()?.filter { it.isFile && isMediaFile(it, mode) }.orEmpty()
                if (mediaFiles.isEmpty() && dir.name.equals("sueltos", ignoreCase = true)) {
                    return@mapNotNull null
                }
                val totalSize = mediaFiles.sumOf { it.length() }
                val newestFile = mediaFiles.maxByOrNull { it.lastModified() }
                VaultFolderInfo(
                    mode = mode,
                    name = dir.name,
                    path = dir.absolutePath,
                    itemCount = mediaFiles.size,
                    totalBytes = totalSize,
                    hasPlaylistM3u8 = File(dir, "playlist.m3u8").isFile,
                    latestModified = newestFile?.lastModified() ?: dir.lastModified(),
                    previewMediaPath = newestFile?.absolutePath
                )
            }
            ?.sortedWith(compareBy<VaultFolderInfo> { it.name != policy.singlesFolderName }.thenBy { it.name.lowercase() })
            ?: emptyList()
    }

    fun listItems(folderPath: String, mode: MediaMode): List<VaultMediaItem> {
        val dir = File(folderPath)
        if (!dir.isDirectory) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && isMediaFile(it, mode) }
            ?.sortedBy { it.name.lowercase() }
            ?.map {
                VaultMediaItem(
                    mode = mode,
                    folderName = dir.name,
                    name = it.name,
                    path = it.absolutePath,
                    sizeBytes = it.length(),
                    lastModified = it.lastModified()
                )
            }
            ?: emptyList()
    }

    fun listAllItems(modeFilter: MediaMode? = null): List<VaultMediaItem> {
        val modes = if (modeFilter != null) listOf(modeFilter) else listOf(MediaMode.AUDIO, MediaMode.VIDEO)
        val result = mutableListOf<VaultMediaItem>()
        for (mode in modes) {
            for (folder in listFolders(mode)) {
                result += listItems(folder.path, mode)
            }
            // Incluir clips recortados bajo `clips/audio/` y `clips/video/`
            val clipsDir = File(policy.clipsRoot(mode))
            if (clipsDir.isDirectory) {
                clipsDir.listFiles()
                    ?.filter { it.isFile && isMediaFile(it, mode) }
                    ?.map { f ->
                        VaultMediaItem(
                            mode = mode,
                            folderName = VaultPathPolicy.CLIPS_FOLDER_NAME,
                            name = f.name,
                            path = f.absolutePath,
                            sizeBytes = f.length(),
                            lastModified = f.lastModified(),
                            isClip = true
                        )
                    }
                    ?.let { result += it }
            }
        }
        return result.sortedByDescending { it.lastModified }
    }

    fun createFolder(mode: MediaMode, rawName: String): File? {
        val safe = VaultPathPolicy.sanitizeFolderName(rawName) ?: return null
        val dir = File(policy.mediaRoot(mode), safe)
        if (dir.exists() || dir.mkdirs()) return dir
        return null
    }

    fun moveItemToFolder(itemPath: String, mode: MediaMode, targetFolderName: String): Boolean =
        moveItemToFolderReturningFile(itemPath, mode, targetFolderName) != null

    fun moveItemToFolderReturningFile(itemPath: String, mode: MediaMode, targetFolderName: String): File? {
        val src = File(itemPath)
        if (!src.isFile) return null
        val targetDir = createFolder(mode, targetFolderName) ?: return null
        val dest = File(targetDir, src.name)
        if (src.absolutePath == dest.absolutePath) return dest

        val moved = src.renameTo(dest) || runCatching {
            src.copyTo(dest, overwrite = true)
            src.delete()
        }.getOrDefault(false)

        if (moved) {
            if (mode == MediaMode.AUDIO) {
                src.parentFile?.let { rebuildM3u8(it) }
                rebuildM3u8(targetDir)
            }
            scanFiles(listOf(dest.absolutePath))
            return dest
        }
        return null
    }

    fun copyItemToFolder(itemPath: String, mode: MediaMode, targetFolderName: String): File? {
        val src = File(itemPath)
        if (!src.isFile) return null
        val targetDir = createFolder(mode, targetFolderName) ?: return null
        val dest = File(targetDir, src.name)
        if (src.absolutePath == dest.absolutePath) return dest

        val copied = runCatching {
            src.copyTo(dest, overwrite = true)
            true
        }.getOrDefault(false)

        if (copied) {
            if (mode == MediaMode.AUDIO) {
                rebuildM3u8(targetDir)
            }
            scanFiles(listOf(dest.absolutePath))
            return dest
        }
        return null
    }

    fun findMostRecentFile(
        mode: MediaMode,
        folderName: String?,
        sinceMillis: Long,
        expectedTitle: String? = null
    ): File? {
        val root = File(policy.mediaRoot(mode))
        if (!root.isDirectory) return null
        val threshold = sinceMillis - 5_000L
        val dirsToCheck = if (folderName == VaultPathPolicy.CLIPS_FOLDER_NAME) {
            listOf(File(policy.clipsRoot(mode))).filter { it.isDirectory }
        } else if (!folderName.isNullOrBlank()) {
            val specific = File(root, folderName)
            if (specific.isDirectory) listOf(specific) else root.listFiles()?.filter { it.isDirectory }.orEmpty()
        } else {
            root.listFiles()?.filter { it.isDirectory }.orEmpty()
        }
        val candidates = dirsToCheck
            .asSequence()
            .flatMap { it.listFiles().orEmpty().asSequence() }
            .filter { it.isFile && isMediaFile(it, mode) && it.lastModified() >= threshold }
            .toList()
        if (candidates.isEmpty()) return null

        val expectedTokens = expectedTitle
            ?.lowercase()
            ?.split(Regex("[^a-z0-9]+"))
            ?.filter { it.length >= 3 }
            ?.toSet()
            .orEmpty()

        if (expectedTokens.isNotEmpty()) {
            val bestMatched = candidates
                .map { file ->
                    val nameTokens = file.nameWithoutExtension
                        .lowercase()
                        .split(Regex("[^a-z0-9]+"))
                        .filter { it.length >= 3 }
                        .toSet()
                    val overlap = expectedTokens.intersect(nameTokens).size
                    file to overlap
                }
                .filter { it.second > 0 }
                .maxWithOrNull(compareBy<Pair<File, Int>> { it.second }.thenBy { it.first.lastModified() })
            if (bestMatched != null) return bestMatched.first
        }
        return candidates.maxByOrNull { it.lastModified() }
    }

    fun deleteItem(item: VaultMediaItem): Boolean {
        val file = File(item.path)
        val parent = file.parentFile
        val deleted = file.delete()
        if (deleted) {
            if (item.mode == MediaMode.AUDIO && parent != null) {
                rebuildM3u8(parent)
            }
            item.videoId?.takeIf { it.isNotBlank() }?.let { vid ->
                removeVideoIdFromArchive(item.mode, vid)
            }
        }
        return deleted
    }

    /**
     * Limpia un ID del archivo `archive_*.txt` al eliminar un archivo en Bóveda para que pueda
     * volver a descargarse sin bloqueos silenciosos incluso dentro de playlists.
     */
    fun removeVideoIdFromArchive(mode: MediaMode, videoId: String) {
        val archiveFile = File(policy.archiveFile(mode))
        if (!archiveFile.isFile) return
        runCatching {
            val lines = archiveFile.readLines(Charsets.UTF_8)
            val filtered = lines.filterNot { line ->
                val trimmed = line.trim()
                trimmed.endsWith(" $videoId") || trimmed == videoId
            }
            if (filtered.size != lines.size) {
                archiveFile.writeText(
                    if (filtered.isEmpty()) "" else filtered.joinToString("\n") + "\n",
                    Charsets.UTF_8
                )
            }
        }
    }

    fun rebuildM3u8(audioFolder: File): File? {
        if (!audioFolder.isDirectory) return null
        val tracks = audioFolder.listFiles()
            ?.filter { it.isFile && isMediaFile(it, MediaMode.AUDIO) }
            ?.sortedBy { it.name.lowercase() }
            ?.map { it.name }
            .orEmpty()
        val m3u8File = File(audioFolder, "playlist.m3u8")
        if (tracks.isEmpty()) {
            m3u8File.delete()
            return null
        }
        m3u8File.writeText(PlaylistM3u8Builder.build(tracks), Charsets.UTF_8)
        scanFiles(listOf(m3u8File.absolutePath))
        return m3u8File
    }

    fun rebuildAllAudioPlaylists() {
        val audioRoot = File(policy.mediaRoot(MediaMode.AUDIO))
        audioRoot.listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith(".") }
            ?.forEach { rebuildM3u8(it) }
    }

    fun scanFolder(dir: File) {
        val paths = dir.listFiles()?.filter { it.isFile }?.map { it.absolutePath }.orEmpty()
        if (paths.isNotEmpty()) scanFiles(paths)
    }

    fun scanFiles(paths: List<String>) {
        if (paths.isEmpty()) return
        MediaScannerConnection.scanFile(context, paths.toTypedArray(), null, null)
    }

    fun freeStorageGb(): Double {
        val target = File(policy.rootDir).takeIf { it.exists() } ?: context.filesDir
        val stat = StatFs(target.absolutePath)
        return stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
    }

    /**
     * Escanea una carpeta externa mapeada del teléfono sin mover ni duplicar archivos.
     * Omite el propio directorio de Bóveda (`Download/YtDw/`) y las carpetas ruidosas si el escudo está activo.
     */
    fun scanMappedFolder(
        mapped: MappedFolderEntity,
        excludeNoisyFolders: Boolean
    ): List<VaultMediaItem> {
        val rootDir = File(mapped.dirPath)
        if (!rootDir.isDirectory) return emptyList()
        val vaultCanonical = runCatching { File(policy.rootDir).canonicalPath }.getOrDefault(policy.rootDir)
        val collected = mutableListOf<VaultMediaItem>()

        fun walk(dir: File, depth: Int) {
            if (depth > MAX_MAPPED_SCAN_DEPTH) return
            val canonical = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
            if (canonical == vaultCanonical || canonical.startsWith("$vaultCanonical${File.separator}")) return
            if (depth > 0 && MappedFolderNoiseFilter.isNoisyDirectory(dir.name, excludeNoisyFolders)) return
            if (depth > 0 && File(dir, ".nomedia").isFile) return

            dir.listFiles().orEmpty().forEach { child ->
                if (child.isDirectory) {
                    walk(child, depth + 1)
                } else if (child.isFile && !child.name.startsWith(".")) {
                    val isAudio = mapped.includeAudio && isMediaFile(child, MediaMode.AUDIO)
                    val isVideo = mapped.includeVideo && isMediaFile(child, MediaMode.VIDEO)
                    val detectedMode = when {
                        isAudio -> MediaMode.AUDIO
                        isVideo -> MediaMode.VIDEO
                        else -> null
                    }
                    if (detectedMode != null) {
                        collected += VaultMediaItem(
                            mode = detectedMode,
                            folderName = mapped.displayName,
                            name = child.name,
                            path = child.absolutePath,
                            sizeBytes = child.length(),
                            lastModified = child.lastModified(),
                            isMappedExternal = true
                        )
                    }
                }
            }
        }

        walk(rootDir, 0)
        return collected
    }

    /**
     * Descubre carpetas locales comunes existentes en el almacenamiento del dispositivo para vincularlas en 1 toque.
     */
    fun discoverSuggestedLocalFolders(): List<Pair<String, String>> {
        val extRoot = Environment.getExternalStorageDirectory() ?: return emptyList()
        val candidates = listOf(
            "Music" to File(extRoot, Environment.DIRECTORY_MUSIC),
            "Download" to File(extRoot, Environment.DIRECTORY_DOWNLOADS),
            "Movies" to File(extRoot, Environment.DIRECTORY_MOVIES),
            "Podcasts" to File(extRoot, Environment.DIRECTORY_PODCASTS),
            "Documents" to File(extRoot, Environment.DIRECTORY_DOCUMENTS)
        )
        return candidates
            .filter { (_, dir) -> dir.isDirectory }
            .map { (label, dir) -> label to dir.absolutePath }
    }

    /**
     * Resuelve un URI de selector de árbol de documentos (`ACTION_OPEN_DOCUMENT_TREE`) hacia
     * su ruta física local en `/storage/emulated/0/...` cuando está en almacenamiento primario.
     */
    fun resolveDocumentTreeUriToPath(treeUri: Uri): String? {
        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val parts = docId.split(':')
            if (parts.isEmpty()) return null
            val volume = parts[0]
            val relPath = parts.getOrNull(1).orEmpty().trim('/')
            val base = if (volume.equals("primary", ignoreCase = true)) {
                Environment.getExternalStorageDirectory().absolutePath
            } else {
                "/storage/$volume"
            }
            val full = if (relPath.isBlank()) base else "$base/$relPath"
            File(full).takeIf { it.isDirectory }?.absolutePath
        }.getOrNull()
    }

    /**
     * Importa archivos de audio o video seleccionados desde el dispositivo hacia una carpeta de la Bóveda.
     */
    fun importExternalUris(uris: List<Uri>, targetFolderName: String): Int {
        if (uris.isEmpty()) return 0
        ensureBaseDirectories()
        val resolver = context.contentResolver
        var imported = 0
        val importedPaths = mutableListOf<String>()
        val touchedAudioDirs = mutableSetOf<File>()

        for (uri in uris) {
            val metaName = queryDisplayName(uri) ?: "importado_${System.currentTimeMillis()}"
            val mime = resolver.getType(uri).orEmpty().lowercase()
            val ext = metaName.substringAfterLast('.', "").lowercase()
            val mode = when {
                mime.startsWith("video/") || ext in VIDEO_EXTS -> MediaMode.VIDEO
                mime.startsWith("audio/") || ext in AUDIO_EXTS -> MediaMode.AUDIO
                else -> MediaMode.AUDIO
            }
            val safeName = metaName.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank {
                "importado_${System.currentTimeMillis()}.${if (mode == MediaMode.VIDEO) "mp4" else "m4a"}"
            }
            val finalName = if (safeName.contains('.')) {
                safeName
            } else {
                "$safeName.${if (mode == MediaMode.VIDEO) "mp4" else "m4a"}"
            }
            val targetDir = createFolder(mode, targetFolderName) ?: File(policy.mediaRoot(mode), policy.singlesFolderName).apply { mkdirs() }
            var dest = File(targetDir, finalName)
            if (dest.exists()) {
                val base = finalName.substringBeforeLast('.')
                val suffixExt = finalName.substringAfterLast('.', "")
                dest = File(targetDir, "${base}_${System.currentTimeMillis() % 10_000}.$suffixExt")
            }
            val ok = runCatching {
                resolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                } != null && dest.isFile && dest.length() > 0L
            }.getOrDefault(false)
            if (ok) {
                imported++
                importedPaths += dest.absolutePath
                if (mode == MediaMode.AUDIO) touchedAudioDirs += targetDir
            } else {
                dest.delete()
            }
        }

        touchedAudioDirs.forEach { rebuildM3u8(it) }
        if (importedPaths.isNotEmpty()) scanFiles(importedPaths)
        return imported
    }

    /**
     * Importa archivos locales físicos (copiando o moviendo) directamente hacia una carpeta destino
     * de la Bóveda (`Download/YtDw/<audio|video>/<targetFolderName>/`), sin pasar por SAF externo.
     */
    fun importLocalFiles(
        sourcePaths: List<String>,
        targetFolderName: String,
        moveFiles: Boolean = false
    ): Int {
        if (sourcePaths.isEmpty()) return 0
        ensureBaseDirectories()
        var imported = 0
        val importedPaths = mutableListOf<String>()
        val touchedAudioDirs = mutableSetOf<File>()

        for (rawPath in sourcePaths.distinct()) {
            val src = File(rawPath)
            if (!src.isFile) continue
            val mode = when {
                isMediaFile(src, MediaMode.VIDEO) -> MediaMode.VIDEO
                isMediaFile(src, MediaMode.AUDIO) -> MediaMode.AUDIO
                else -> continue
            }
            val targetDir = createFolder(mode, targetFolderName)
                ?: File(policy.mediaRoot(mode), policy.singlesFolderName).apply { mkdirs() }
            if (src.parentFile?.absolutePath == targetDir.absolutePath) continue

            var dest = File(targetDir, src.name)
            if (dest.exists()) {
                val base = src.nameWithoutExtension
                val ext = src.extension
                dest = File(targetDir, "${base}_${System.currentTimeMillis() % 10_000}.$ext")
            }

            val ok = if (moveFiles) {
                src.renameTo(dest) || runCatching {
                    src.copyTo(dest, overwrite = false)
                    src.delete()
                }.getOrDefault(false)
            } else {
                runCatching {
                    src.copyTo(dest, overwrite = false)
                    dest.isFile && dest.length() > 0L
                }.getOrDefault(false)
            }

            if (ok) {
                imported++
                importedPaths += dest.absolutePath
                if (mode == MediaMode.AUDIO) {
                    touchedAudioDirs += targetDir
                    if (moveFiles) src.parentFile?.let { touchedAudioDirs += it }
                }
            } else if (!moveFiles) {
                dest.delete()
            }
        }

        touchedAudioDirs.forEach { rebuildM3u8(it) }
        if (importedPaths.isNotEmpty()) scanFiles(importedPaths)
        return imported
    }

    /**
     * Exporta una playlist virtual ordenada a un archivo `.m3u8` estándar en `Download/YtDw/audio/`.
     */
    fun exportVirtualPlaylistM3u8(playlistName: String, orderedPaths: List<String>): File? {
        if (orderedPaths.isEmpty()) return null
        val safeName = VaultPathPolicy.sanitizeFolderName(playlistName) ?: "Playlist"
        val audioRoot = File(policy.mediaRoot(MediaMode.AUDIO)).apply { mkdirs() }
        val outFile = File(audioRoot, "$safeName.m3u8")
        val entries = orderedPaths.mapNotNull { rawPath ->
            val file = File(rawPath)
            if (!file.isFile) return@mapNotNull null
            runCatching { file.relativeTo(audioRoot).path.replace('\\', '/') }
                .getOrDefault(file.absolutePath)
        }
        if (entries.isEmpty()) return null
        outFile.writeText(PlaylistM3u8Builder.build(entries), Charsets.UTF_8)
        scanFiles(listOf(outFile.absolutePath))
        return outFile
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun isMediaFile(file: File, mode: MediaMode): Boolean {
        val ext = file.extension.lowercase()
        return when (mode) {
            MediaMode.AUDIO -> ext in AUDIO_EXTS
            MediaMode.VIDEO -> ext in VIDEO_EXTS
        }
    }

    companion object {
        private const val MAX_MAPPED_SCAN_DEPTH = 4
        private val AUDIO_EXTS = setOf("m4a", "mp3", "opus", "ogg", "flac", "wav", "aac")
        private val VIDEO_EXTS = setOf("mp4", "mkv", "webm", "mov")
    }
}
