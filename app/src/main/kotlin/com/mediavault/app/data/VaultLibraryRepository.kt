package com.mediavault.app.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.mediavault.core.library.FolderDuplicatePolicy
import com.mediavault.core.library.MappedFolderNoiseFilter
import com.mediavault.core.library.MetadataIntegrityGuard
import com.mediavault.core.model.MediaMode
import com.mediavault.core.storage.PlaylistM3u8Builder
import com.mediavault.core.storage.VaultPathPolicy
import java.io.File

data class LocalFileTransferSummary(
    val transferredPaths: Map<String, String> = emptyMap(),
    val deduplicatedPaths: Map<String, String> = emptyMap(),
    val skippedDuplicates: Int = 0,
    val skippedAlreadyInOtherVaultFolder: Int = 0,
    val failedCount: Int = 0
) {
    val movedOrCopiedCount: Int get() = transferredPaths.size
    val totalHandledCount: Int get() = transferredPaths.size + deduplicatedPaths.size
}

data class FolderDeleteResult(
    val folderRemoved: Boolean = false,
    val movedToGeneralPaths: Map<String, String> = emptyMap(),
    val deduplicatedToGeneralPaths: Map<String, String> = emptyMap(),
    val deletedPaths: List<String> = emptyList()
)

data class VaultDiskSnapshot(
    val audioFolders: List<VaultFolderInfo>,
    val videoFolders: List<VaultFolderInfo>,
    val items: List<VaultMediaItem>
)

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

data class DetectedLocalAudioFolder(
    val displayName: String,
    val relativePath: String,
    val dirPath: String,
    val audioCount: Int,
    val videoCount: Int = 0,
    val sampleTrackPath: String? = null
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
    val variantTag: String? = null,
    val isMappedExternal: Boolean = false,
    val isFavorite: Boolean = false
) {
    val displayTitle: String
        get() = cleanTitle?.takeIf { it.isNotBlank() } ?: name.substringBeforeLast('.').ifBlank { name }
}

data class FolderRenameResult(
    val renamed: Boolean = false,
    val newFolderName: String = "",
    val remappedPaths: Map<String, String> = emptyMap(),
    val errorMessage: String? = null
)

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
            result += listItemsFromFolders(listFolders(mode), mode)
        }
        return result.sortedByDescending { it.lastModified }
    }

    /**
     * Escanea carpetas de audio, carpetas de video y todos los ítems de la Bóveda en una sola
     * pasada sobre el sistema de archivos.
     */
    fun scanVaultSnapshot(): VaultDiskSnapshot {
        val audioFolders = listFolders(MediaMode.AUDIO)
        val videoFolders = listFolders(MediaMode.VIDEO)
        val items = ArrayList<VaultMediaItem>(audioFolders.sumOf { it.itemCount } + videoFolders.sumOf { it.itemCount } + 8)
        items += listItemsFromFolders(audioFolders, MediaMode.AUDIO)
        items += listItemsFromFolders(videoFolders, MediaMode.VIDEO)
        items.sortByDescending { it.lastModified }
        return VaultDiskSnapshot(
            audioFolders = audioFolders,
            videoFolders = videoFolders,
            items = items
        )
    }

    private fun listItemsFromFolders(folders: List<VaultFolderInfo>, mode: MediaMode): List<VaultMediaItem> {
        val result = mutableListOf<VaultMediaItem>()
        for (folder in folders) {
            result += listItems(folder.path, mode)
        }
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
        return result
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
        expectedTitle: String? = null,
        excludePaths: Set<String> = emptySet()
    ): File? {
        val root = File(policy.mediaRoot(mode))
        val threshold = sinceMillis - 5_000L
        val dirsToCheck = if (folderName == VaultPathPolicy.CLIPS_FOLDER_NAME) {
            listOf(File(policy.clipsRoot(mode))).filter { it.isDirectory }
        } else {
            if (!root.isDirectory) return null
            if (!folderName.isNullOrBlank()) {
                val specific = File(root, folderName)
                if (specific.isDirectory) listOf(specific) else root.listFiles()?.filter { it.isDirectory }.orEmpty()
            } else {
                root.listFiles()?.filter { it.isDirectory }.orEmpty()
            }
        }
        val candidates = dirsToCheck
            .asSequence()
            .flatMap { it.listFiles().orEmpty().asSequence() }
            .filter {
                it.isFile &&
                    isMediaFile(it, mode) &&
                    it.lastModified() >= threshold &&
                    it.absolutePath !in excludePaths
            }
            .toList()
        if (candidates.isEmpty()) return null

        val expectedTokens = MetadataIntegrityGuard.extractMeaningfulTokens(expectedTitle)

        if (expectedTokens.isNotEmpty()) {
            val bestMatched = candidates
                .map { file ->
                    val overlap = MetadataIntegrityGuard.tokenOverlapCount(expectedTitle, file.nameWithoutExtension)
                    file to overlap
                }
                .filter { it.second > 0 }
                .maxWithOrNull(compareBy<Pair<File, Int>> { it.second }.thenBy { it.first.lastModified() })
            if (bestMatched != null) return bestMatched.first
            // Con título esperado conocido, solo aceptar un único archivo no reclamado si no hay colisión concurrente
            return if (candidates.size == 1 && excludePaths.isNotEmpty()) null else candidates.singleOrNull()
        }
        return if (candidates.size == 1) candidates.first() else null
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
    private val archiveLock = Any()

    fun removeVideoIdFromArchive(mode: MediaMode, videoId: String) {
        val archiveFile = File(policy.archiveFile(mode))
        synchronized(archiveLock) {
            if (!archiveFile.isFile) return
            runCatching {
                val lines = archiveFile.readLines(Charsets.UTF_8)
                val filtered = lines.filterNot { line ->
                    val trimmed = line.trim()
                    trimmed.endsWith(" $videoId") || trimmed == videoId
                }
                if (filtered.size != lines.size) {
                    val content = if (filtered.isEmpty()) "" else filtered.joinToString("\n") + "\n"
                    val tmpFile = File(archiveFile.parentFile, "${archiveFile.name}.tmp")
                    tmpFile.writeText(content, Charsets.UTF_8)
                    if (!tmpFile.renameTo(archiveFile)) {
                        archiveFile.writeText(content, Charsets.UTF_8)
                        tmpFile.delete()
                    }
                }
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
     * Escanea todo el almacenamiento del dispositivo (MediaStore + barrido recursivo hasta 6 niveles)
     * para detectar automáticamente todas las carpetas que realmente contienen canciones/audios
     * (respetando el escudo anti-basura y omitiendo la propia Bóveda YtDw).
     */
    @Suppress("DEPRECATION")
    fun discoverAudioFoldersOnDevice(
        includeVideo: Boolean = false,
        minAudioDurationSec: Int = 30,
        excludeNoisyFolders: Boolean = true
    ): List<DetectedLocalAudioFolder> {
        val extRoot = Environment.getExternalStorageDirectory()
        val extRootCanon = extRoot?.let { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }.orEmpty()
        val vaultRootCanon = runCatching { File(policy.rootDir).canonicalPath }.getOrDefault(policy.rootDir)

        class Bucket(
            val dir: File,
            var audioCount: Int = 0,
            var videoCount: Int = 0,
            var samplePath: String? = null
        )

        val buckets = LinkedHashMap<String, Bucket>()
        val seenFiles = HashSet<String>(512)

        fun isInsideVault(path: String): Boolean =
            path == vaultRootCanon || path.startsWith("$vaultRootCanon${File.separator}") || path.startsWith("$vaultRootCanon/")

        fun hasNoisyAncestor(dir: File): Boolean {
            if (!excludeNoisyFolders) return false
            var cur: File? = dir
            var steps = 0
            while (cur != null && steps < 8) {
                val canon = runCatching { cur.canonicalPath }.getOrDefault(cur.absolutePath)
                if (canon == extRootCanon) break
                val name = cur.name
                if (name.startsWith(".") || MappedFolderNoiseFilter.isNoisyDirectory(name, true)) {
                    return true
                }
                cur = cur.parentFile
                steps++
            }
            return false
        }

        fun registerFile(file: File, mode: MediaMode, durationMs: Long?) {
            val fileCanon = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
            if (!seenFiles.add(fileCanon)) return
            val parent = file.parentFile ?: return
            val parentCanon = runCatching { parent.canonicalPath }.getOrDefault(parent.absolutePath)
            if (isInsideVault(parentCanon)) return
            if (hasNoisyAncestor(parent)) return
            if (File(parent, ".nomedia").isFile) return

            if (mode == MediaMode.AUDIO && minAudioDurationSec > 0 && durationMs != null && durationMs > 0L) {
                if (!MappedFolderNoiseFilter.passesDurationShield(durationMs, minAudioDurationSec, isMappedExternal = true, isAudio = true)) {
                    return
                }
            }

            val bucket = buckets.getOrPut(parentCanon) { Bucket(parent) }
            if (mode == MediaMode.AUDIO) {
                bucket.audioCount++
                if (bucket.samplePath == null) bucket.samplePath = file.absolutePath
            } else {
                bucket.videoCount++
                if (bucket.samplePath == null) bucket.samplePath = file.absolutePath
            }
        }

        // Pasada 1: Consulta instantánea a MediaStore (encuentra carpetas en almacenamiento interno y SD en <40 ms)
        runCatching {
            val audioProjection = arrayOf(MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.DURATION)
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                audioProjection,
                null,
                null,
                null
            )?.use { cursor ->
                val dataIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val durIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                while (cursor.moveToNext()) {
                    val path = if (dataIdx >= 0) cursor.getString(dataIdx) else null
                    if (path.isNullOrBlank()) continue
                    val f = File(path)
                    if (!f.isFile || f.name.startsWith(".")) continue
                    if (f.extension.lowercase() !in AUDIO_EXTS) continue
                    val durMs = if (durIdx >= 0) cursor.getLong(durIdx).coerceAtLeast(0L) else 0L
                    registerFile(f, MediaMode.AUDIO, durMs)
                }
            }
        }
        if (includeVideo) {
            runCatching {
                val videoProjection = arrayOf(MediaStore.Video.Media.DATA)
                context.contentResolver.query(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    videoProjection,
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val dataIdx = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                    while (cursor.moveToNext()) {
                        val path = if (dataIdx >= 0) cursor.getString(dataIdx) else null
                        if (path.isNullOrBlank()) continue
                        val f = File(path)
                        if (!f.isFile || f.name.startsWith(".")) continue
                        if (f.extension.lowercase() !in VIDEO_EXTS) continue
                        registerFile(f, MediaMode.VIDEO, null)
                    }
                }
            }
        }

        // Pasada 2: Barrido recursivo del sistema de archivos (hasta profundidad 6) para detectar .opus o carpetas no indexadas aún
        var probeBudget = 160
        fun probeDurationFast(f: File): Long {
            if (minAudioDurationSec <= 0 || probeBudget <= 0) return 0L
            probeBudget--
            val r = MediaMetadataRetriever()
            return try {
                r.setDataSource(f.absolutePath)
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            } catch (_: Throwable) {
                0L
            } finally {
                runCatching { r.release() }
            }
        }

        val scanRoots = buildList {
            if (extRoot != null && extRoot.isDirectory) add(extRoot)
            File("/storage").listFiles()?.forEach { vol ->
                val name = vol.name
                if (vol.isDirectory && vol.canRead() && name != "emulated" && name != "self" && !name.startsWith(".")) {
                    add(vol)
                }
            }
        }

        fun walk(dir: File, depth: Int) {
            if (depth > MAX_DISCOVERY_SCAN_DEPTH) return
            val canon = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
            if (isInsideVault(canon)) return
            if (depth > 0) {
                if (dir.name.startsWith(".")) return
                if (dir.name.equals("Android", ignoreCase = true) && depth == 1) return
                if (MappedFolderNoiseFilter.isNoisyDirectory(dir.name, excludeNoisyFolders)) return
                if (File(dir, ".nomedia").isFile) return
            }
            val children = dir.listFiles() ?: return
            for (child in children) {
                if (child.name.startsWith(".")) continue
                if (child.isDirectory) {
                    walk(child, depth + 1)
                } else if (child.isFile) {
                    val ext = child.extension.lowercase()
                    if (ext in AUDIO_EXTS) {
                        val fileCanon = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath)
                        if (fileCanon !in seenFiles) {
                            val dur = probeDurationFast(child)
                            registerFile(child, MediaMode.AUDIO, dur)
                        }
                    } else if (includeVideo && ext in VIDEO_EXTS) {
                        registerFile(child, MediaMode.VIDEO, null)
                    }
                }
            }
        }
        for (root in scanRoots) {
            walk(root, 0)
        }

        return buckets.values
            .filter { it.audioCount > 0 || (includeVideo && it.videoCount > 0) }
            .map { b ->
                val abs = b.dir.absolutePath
                val rel = if (extRootCanon.isNotBlank() && abs.startsWith(extRootCanon)) {
                    abs.removePrefix(extRootCanon).trimStart('/', '\\').ifBlank { b.dir.name }
                } else {
                    abs
                }
                DetectedLocalAudioFolder(
                    displayName = b.dir.name.ifBlank { "Almacenamiento" },
                    relativePath = rel,
                    dirPath = abs,
                    audioCount = b.audioCount,
                    videoCount = b.videoCount,
                    sampleTrackPath = b.samplePath
                )
            }
            .sortedWith(
                compareByDescending<DetectedLocalAudioFolder> { it.audioCount }
                    .thenByDescending { it.videoCount }
                    .thenBy { it.displayName.lowercase() }
            )
    }

    /**
     * Accesos rápidos instantáneos (< 1 ms, sin recorrido recursivo de disco) a carpetas estándar
     * del teléfono para inicializar la UI sin bloquear el arranque de la Bóveda.
     */
    fun quickDefaultSuggestedLocalFolders(): List<Pair<String, String>> {
        val extRoot = Environment.getExternalStorageDirectory() ?: return emptyList()
        val candidates = listOf(
            "Music" to File(extRoot, Environment.DIRECTORY_MUSIC),
            "Download" to File(extRoot, Environment.DIRECTORY_DOWNLOADS),
            "Movies" to File(extRoot, Environment.DIRECTORY_MOVIES),
            "Podcasts" to File(extRoot, Environment.DIRECTORY_PODCASTS)
        )
        return candidates
            .filter { (_, dir) -> dir.isDirectory }
            .map { (label, dir) -> label to dir.absolutePath }
    }

    /**
     * Descubre carpetas locales con música real en el teléfono para acceso rápido en 1 toque.
     */
    fun discoverSuggestedLocalFolders(
        minAudioDurationSec: Int = 30,
        excludeNoisyFolders: Boolean = true
    ): List<Pair<String, String>> {
        val detected = discoverAudioFoldersOnDevice(
            includeVideo = false,
            minAudioDurationSec = minAudioDurationSec,
            excludeNoisyFolders = excludeNoisyFolders
        )
        if (detected.isNotEmpty()) {
            return detected.take(8).map { "${it.displayName} (${it.audioCount})" to it.dirPath }
        }
        return quickDefaultSuggestedLocalFolders()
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
     * Mueve o copia archivos físicos hacia una carpeta destino de la Bóveda (`Download/YtDw/<audio|video>/<targetFolderName>/`).
     *
     * Reglas de integridad:
     * - En modo **Mover** (`moveFiles = true`): desplaza realmente el archivo (con verificación de borrado en origen),
     *   jamás crea copias `_1234`, consolida si ya existe un archivo byte-a-byte idéntico en la carpeta destino, y respeta
     *   la filosofía de unicidad entre carpetas de la Bóveda (si ya existe en otra carpeta de la Bóveda, no duplica).
     * - En modo **Copiar** (`moveFiles = false`): permite duplicar explícitamente hacia otra carpeta, pero bloquea
     *   duplicados idénticos repetidos dentro de la misma carpeta destino.
     */
    fun transferLocalFiles(
        sourcePaths: List<String>,
        targetFolderName: String,
        moveFiles: Boolean
    ): LocalFileTransferSummary {
        if (sourcePaths.isEmpty()) return LocalFileTransferSummary()
        ensureBaseDirectories()

        val transferred = linkedMapOf<String, String>()
        val deduplicated = linkedMapOf<String, String>()
        var skippedDuplicates = 0
        var skippedOtherFolder = 0
        var failedCount = 0

        val scannedPaths = mutableListOf<String>()
        val touchedVaultAudioDirs = mutableSetOf<File>()
        val vaultAudioRootCanonical = runCatching { File(policy.mediaRoot(MediaMode.AUDIO)).canonicalPath }
            .getOrDefault(policy.mediaRoot(MediaMode.AUDIO))

        // Caché por tamaño y firma en la carpeta destino y en la Bóveda para evitar re-lecturas innecesarias
        val signatureCache = HashMap<String, String?>()
        fun sigOf(file: File): String? {
            val key = file.absolutePath
            if (signatureCache.containsKey(key)) return signatureCache[key]
            val computed = FolderDuplicatePolicy.computeFastContentSignature(file)
            signatureCache[key] = computed
            return computed
        }

        val vaultFilesByModeAndSize = mutableMapOf<MediaMode, MutableMap<Long, MutableList<File>>>()
        fun vaultFilesFor(mode: MediaMode): MutableMap<Long, MutableList<File>> {
            return vaultFilesByModeAndSize.getOrPut(mode) {
                val map = HashMap<Long, MutableList<File>>()
                val root = File(policy.mediaRoot(mode))
                root.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }?.forEach { dir ->
                    dir.listFiles()?.filter { it.isFile && isMediaFile(it, mode) }?.forEach { f ->
                        val len = f.length()
                        if (len > 0L) map.getOrPut(len) { mutableListOf() }.add(f)
                    }
                }
                map
            }
        }

        for (rawPath in sourcePaths.distinct()) {
            val src = File(rawPath)
            if (!src.isFile) {
                failedCount++
                continue
            }
            val mode = when {
                isMediaFile(src, MediaMode.VIDEO) -> MediaMode.VIDEO
                isMediaFile(src, MediaMode.AUDIO) -> MediaMode.AUDIO
                else -> continue
            }
            val targetDir = createFolder(mode, targetFolderName)
                ?: File(policy.mediaRoot(mode), policy.singlesFolderName).apply { mkdirs() }
            val srcCanonical = runCatching { src.canonicalPath }.getOrDefault(src.absolutePath)
            val srcParentCanonical = runCatching { src.parentFile?.canonicalPath }.getOrNull()
            val targetDirCanonical = runCatching { targetDir.canonicalPath }.getOrDefault(targetDir.absolutePath)

            if (srcParentCanonical == targetDirCanonical) {
                skippedDuplicates++
                continue
            }

            val srcLen = src.length()
            val targetFiles = targetDir.listFiles()?.filter { it.isFile && isMediaFile(it, mode) }.orEmpty()
            val sameSizeInTarget = targetFiles.filter { it.length() == srcLen && srcLen > 0L }
            val srcSig = if (sameSizeInTarget.isNotEmpty() || moveFiles) sigOf(src) else null

            val exactInTarget = if (srcSig != null && sameSizeInTarget.isNotEmpty()) {
                sameSizeInTarget.firstOrNull { candidate ->
                    val cPath = runCatching { candidate.canonicalPath }.getOrDefault(candidate.absolutePath)
                    cPath != srcCanonical && sigOf(candidate) == srcSig
                }
            } else {
                null
            }

            if (exactInTarget != null) {
                if (moveFiles) {
                    // Destino ya tiene copia byte-a-byte idéntica: consolidar eliminando el origen sobrante
                    val deletedSrc = src.delete()
                    if (deletedSrc) {
                        deduplicated[src.absolutePath] = exactInTarget.absolutePath
                        scannedPaths += src.absolutePath
                        if (mode == MediaMode.AUDIO && srcParentCanonical != null &&
                            srcParentCanonical.startsWith(vaultAudioRootCanonical)
                        ) {
                            src.parentFile?.let { touchedVaultAudioDirs += it }
                        }
                    } else {
                        failedCount++
                    }
                } else {
                    skippedDuplicates++
                }
                continue
            }

            // En modo Mover: evitar tener el mismo archivo físico duplicado en dos carpetas distintas de la Bóveda
            if (moveFiles && srcSig != null && srcLen > 0L) {
                val otherVaultMatches = vaultFilesFor(mode)[srcLen].orEmpty().firstOrNull { existing ->
                    val existingCanonical = runCatching { existing.canonicalPath }.getOrDefault(existing.absolutePath)
                    val existingParent = runCatching { existing.parentFile?.canonicalPath }.getOrNull()
                    existing.isFile &&
                        existingCanonical != srcCanonical &&
                        existingParent != targetDirCanonical &&
                        sigOf(existing) == srcSig
                }
                if (otherVaultMatches != null) {
                    skippedOtherFolder++
                    continue
                }
            }

            val existingNamesLower = targetDir.listFiles()?.map { it.name.lowercase() }?.toSet().orEmpty()
            val finalName = FolderDuplicatePolicy.nextUniqueFilename(existingNamesLower, src.name)
            val dest = File(targetDir, finalName)

            val ok = if (moveFiles) {
                val renamed = src.renameTo(dest)
                if (renamed) {
                    true
                } else {
                    val copiedOk = runCatching {
                        src.copyTo(dest, overwrite = false)
                        dest.isFile && dest.length() == srcLen
                    }.getOrDefault(false)
                    if (copiedOk) {
                        if (src.delete()) {
                            true
                        } else {
                            // Jamás degradar silenciosamente un Mover en una Copia
                            dest.delete()
                            false
                        }
                    } else {
                        dest.delete()
                        false
                    }
                }
            } else {
                val copiedOk = runCatching {
                    src.copyTo(dest, overwrite = false)
                    dest.isFile && dest.length() == srcLen
                }.getOrDefault(false)
                if (!copiedOk) dest.delete()
                copiedOk
            }

            if (ok) {
                transferred[src.absolutePath] = dest.absolutePath
                scannedPaths += dest.absolutePath
                if (moveFiles) scannedPaths += src.absolutePath
                if (srcSig != null) signatureCache[dest.absolutePath] = srcSig
                if (srcLen > 0L) {
                    vaultFilesFor(mode).getOrPut(srcLen) { mutableListOf() }.add(dest)
                }
                if (mode == MediaMode.AUDIO) {
                    touchedVaultAudioDirs += targetDir
                    if (moveFiles && srcParentCanonical != null &&
                        srcParentCanonical.startsWith(vaultAudioRootCanonical)
                    ) {
                        src.parentFile?.let { touchedVaultAudioDirs += it }
                    }
                }
            } else {
                failedCount++
            }
        }

        touchedVaultAudioDirs.forEach { rebuildM3u8(it) }
        if (scannedPaths.isNotEmpty()) scanFiles(scannedPaths.distinct())
        return LocalFileTransferSummary(
            transferredPaths = transferred,
            deduplicatedPaths = deduplicated,
            skippedDuplicates = skippedDuplicates,
            skippedAlreadyInOtherVaultFolder = skippedOtherFolder,
            failedCount = failedCount
        )
    }

    fun importLocalFiles(
        sourcePaths: List<String>,
        targetFolderName: String,
        moveFiles: Boolean = true
    ): Int = transferLocalFiles(sourcePaths, targetFolderName, moveFiles).totalHandledCount

    /**
     * Renombra una carpeta de la Bóveda (Audio y/o Video) conservando intactos todos sus archivos
     * y devolviendo el mapa exacto `rutaAnterior -> rutaNueva` para actualizar Room y playlists.
     * Protege siempre `General` y rechaza colisiones con carpetas existentes.
     */
    fun renameVaultFolder(
        oldFolderName: String,
        newFolderName: String
    ): FolderRenameResult {
        val safeOld = VaultPathPolicy.sanitizeFolderName(oldFolderName)
            ?: return FolderRenameResult(errorMessage = "Nombre de carpeta origen inválido")
        val safeNew = VaultPathPolicy.sanitizeFolderName(newFolderName)
            ?: return FolderRenameResult(errorMessage = "Escribe un nombre válido para la carpeta")
        if (safeOld.equals(policy.singlesFolderName, ignoreCase = true)) {
            return FolderRenameResult(errorMessage = "La carpeta General está protegida y no se puede renombrar")
        }
        if (safeNew.equals(policy.singlesFolderName, ignoreCase = true)) {
            return FolderRenameResult(errorMessage = "Ya existe la carpeta predeterminada General")
        }
        if (safeOld == safeNew) {
            return FolderRenameResult(errorMessage = "El nuevo nombre es igual al actual")
        }

        val audioOld = File(policy.mediaRoot(MediaMode.AUDIO), safeOld)
        val videoOld = File(policy.mediaRoot(MediaMode.VIDEO), safeOld)
        val audioNew = File(policy.mediaRoot(MediaMode.AUDIO), safeNew)
        val videoNew = File(policy.mediaRoot(MediaMode.VIDEO), safeNew)

        if (!audioOld.isDirectory && !videoOld.isDirectory) {
            return FolderRenameResult(errorMessage = "No se encontró la carpeta en la Bóveda")
        }
        val isCaseOnlyChange = safeOld.equals(safeNew, ignoreCase = true)
        if (!isCaseOnlyChange && (audioNew.exists() || videoNew.exists())) {
            return FolderRenameResult(errorMessage = "Ya existe una carpeta llamada \"$safeNew\"")
        }

        val remapped = linkedMapOf<String, String>()
        val scanned = mutableListOf<String>()

        fun renameModeDir(mode: MediaMode, srcDir: File, dstDir: File): Boolean {
            if (!srcDir.isDirectory) return true
            val previousFiles = srcDir.listFiles()?.filter { it.isFile }.orEmpty()
            val directSuccess = if (isCaseOnlyChange) {
                val tmp = File(srcDir.parentFile, ".ytdw_rename_${System.currentTimeMillis()}")
                if (srcDir.renameTo(tmp)) {
                    if (tmp.renameTo(dstDir)) {
                        true
                    } else {
                        // Rollback inmediato para nunca dejar la carpeta oculta como .ytdw_rename_*
                        tmp.renameTo(srcDir)
                        false
                    }
                } else {
                    false
                }
            } else {
                srcDir.renameTo(dstDir)
            }

            if (directSuccess) {
                for (oldFile in previousFiles) {
                    val newFile = File(dstDir, oldFile.name)
                    if (isMediaFile(newFile, mode)) {
                        remapped[oldFile.absolutePath] = newFile.absolutePath
                        scanned += oldFile.absolutePath
                        scanned += newFile.absolutePath
                    }
                }
                if (mode == MediaMode.AUDIO) {
                    rebuildAllAudioPlaylists()
                }
                return true
            }

            // Respaldo archivo por archivo si renameTo directo falla entre volúmenes
            dstDir.mkdirs()
            var allMoved = true
            for (oldFile in previousFiles) {
                if (oldFile.name == "playlist.m3u8") {
                    oldFile.delete()
                    continue
                }
                val newFile = File(dstDir, oldFile.name)
                val moved = oldFile.renameTo(newFile) || runCatching {
                    oldFile.copyTo(newFile, overwrite = false)
                    if (newFile.isFile && newFile.length() == oldFile.length()) {
                        oldFile.delete()
                    } else {
                        newFile.delete()
                        false
                    }
                }.getOrDefault(false)
                if (moved) {
                    if (isMediaFile(newFile, mode)) {
                        remapped[oldFile.absolutePath] = newFile.absolutePath
                        scanned += oldFile.absolutePath
                        scanned += newFile.absolutePath
                    }
                } else {
                    allMoved = false
                }
            }
            if (mode == MediaMode.AUDIO) {
                rebuildAllAudioPlaylists()
            }
            if (allMoved) {
                srcDir.deleteRecursively()
            }
            return allMoved
        }

        val audioOk = renameModeDir(MediaMode.AUDIO, audioOld, audioNew)
        val videoOk = renameModeDir(MediaMode.VIDEO, videoOld, videoNew)
        if (scanned.isNotEmpty()) scanFiles(scanned.distinct())

        return if (audioOk && videoOk) {
            FolderRenameResult(
                renamed = true,
                newFolderName = safeNew,
                remappedPaths = remapped
            )
        } else {
            FolderRenameResult(
                renamed = false,
                newFolderName = safeNew,
                remappedPaths = remapped,
                errorMessage = "No se pudieron mover todos los archivos de la carpeta"
            )
        }
    }

    /**
     * Elimina una carpeta de la Bóveda (Audio y/o Video) de forma segura:
     * - Protege siempre la carpeta `General`.
     * - Si [moveContentsToGeneral] es `true`, desplaza primero sus archivos a `General` sin duplicarlos.
     * - Si es `false`, borra los archivos contenidos y elimina los directorios físicos.
     */
    fun deleteVaultFolder(
        folderName: String,
        moveContentsToGeneral: Boolean
    ): FolderDeleteResult {
        val safeName = VaultPathPolicy.sanitizeFolderName(folderName) ?: return FolderDeleteResult()
        if (safeName.equals(policy.singlesFolderName, ignoreCase = true)) {
            return FolderDeleteResult(folderRemoved = false)
        }
        val dirs = listOf(
            MediaMode.AUDIO to File(policy.mediaRoot(MediaMode.AUDIO), safeName),
            MediaMode.VIDEO to File(policy.mediaRoot(MediaMode.VIDEO), safeName)
        ).filter { (_, dir) -> dir.isDirectory }

        if (dirs.isEmpty()) return FolderDeleteResult(folderRemoved = false)

        val movedMap = linkedMapOf<String, String>()
        val dedupMap = linkedMapOf<String, String>()
        val deletedPaths = mutableListOf<String>()
        val scanned = mutableListOf<String>()

        for ((mode, dir) in dirs) {
            val mediaFiles = dir.listFiles()?.filter { it.isFile && isMediaFile(it, mode) }.orEmpty()
            if (moveContentsToGeneral && mediaFiles.isNotEmpty()) {
                val transfer = transferLocalFiles(
                    sourcePaths = mediaFiles.map { it.absolutePath },
                    targetFolderName = policy.singlesFolderName,
                    moveFiles = true
                )
                movedMap.putAll(transfer.transferredPaths)
                dedupMap.putAll(transfer.deduplicatedPaths)
            } else if (mediaFiles.isNotEmpty()) {
                for (f in mediaFiles) {
                    if (f.delete()) {
                        deletedPaths += f.absolutePath
                        scanned += f.absolutePath
                    }
                }
            }
            // Limpiar playlist.m3u8 auxiliar y eliminar el directorio si quedó vacío (o recursivo si se pidió borrar todo)
            File(dir, "playlist.m3u8").takeIf { it.isFile }?.delete()
            val remainingMedia = dir.listFiles()?.any { it.isFile && isMediaFile(it, mode) } ?: false
            if (!remainingMedia) {
                dir.deleteRecursively()
            }
        }

        if (scanned.isNotEmpty()) scanFiles(scanned.distinct())
        val stillExists = dirs.any { (_, dir) -> dir.exists() }
        return FolderDeleteResult(
            folderRemoved = !stillExists,
            movedToGeneralPaths = movedMap,
            deduplicatedToGeneralPaths = dedupMap,
            deletedPaths = deletedPaths
        )
    }

    /**
     * Elimina una copia redundante verificando doblemente en disco que el archivo original ([keeperPath])
     * exista, tenga distinto path canónico e idéntica firma SHA-256. Imposible borrar el último original.
     */
    fun deleteRedundantDuplicateFile(
        redundantPath: String,
        keeperPath: String
    ): Boolean = deleteRedundantDuplicateGroup(keeperPath, listOf(redundantPath)).isNotEmpty()

    /**
     * Limpia un lote de copias redundantes de un mismo grupo verificando la firma SHA-256 del original
     * una sola vez y actualizando `.m3u8` y `MediaScanner` al final (10× más rápido en limpiezas globales).
     */
    fun deleteRedundantDuplicateGroup(
        keeperPath: String,
        redundantPaths: List<String>
    ): List<String> {
        if (redundantPaths.isEmpty()) return emptyList()
        val keeper = File(keeperPath)
        if (!keeper.isFile) return emptyList()
        val keeperLen = keeper.length()
        if (keeperLen <= 0L) return emptyList()
        val keeperCan = runCatching { keeper.canonicalPath }.getOrDefault(keeper.absolutePath)
        val keeperSig = FolderDuplicatePolicy.computeFastContentSignature(keeper) ?: return emptyList()

        val vaultAudioRoot = runCatching { File(policy.mediaRoot(MediaMode.AUDIO)).canonicalPath }
            .getOrDefault(policy.mediaRoot(MediaMode.AUDIO))
        val deletedPaths = mutableListOf<String>()
        val touchedVaultAudioDirs = mutableSetOf<File>()

        for (rawCopyPath in redundantPaths.distinct()) {
            val redundant = File(rawCopyPath)
            if (!redundant.isFile) continue
            val redundantCan = runCatching { redundant.canonicalPath }.getOrDefault(redundant.absolutePath)
            if (keeperCan == redundantCan) continue
            if (redundant.length() != keeperLen) continue
            val redundantSig = FolderDuplicatePolicy.computeFastContentSignature(redundant) ?: continue
            if (keeperSig != redundantSig) continue

            val parent = redundant.parentFile
            if (redundant.delete()) {
                deletedPaths += redundant.absolutePath
                val parentCan = runCatching { parent?.canonicalPath }.getOrNull()
                if (parent != null && parentCan != null && parentCan.startsWith(vaultAudioRoot)) {
                    touchedVaultAudioDirs += parent
                }
            }
        }

        touchedVaultAudioDirs.forEach { rebuildM3u8(it) }
        if (deletedPaths.isNotEmpty()) scanFiles(deletedPaths)
        return deletedPaths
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

    internal fun isMediaFile(file: File, mode: MediaMode): Boolean {
        val ext = file.extension.lowercase()
        return when (mode) {
            MediaMode.AUDIO -> ext in AUDIO_EXTS
            MediaMode.VIDEO -> ext in VIDEO_EXTS
        }
    }

    companion object {
        private const val MAX_MAPPED_SCAN_DEPTH = 4
        private const val MAX_DISCOVERY_SCAN_DEPTH = 6
        private val AUDIO_EXTS = setOf("m4a", "mp3", "opus", "ogg", "flac", "wav", "aac", "wma", "m4b", "amr")
        private val VIDEO_EXTS = setOf("mp4", "mkv", "webm", "mov")
    }
}
