package com.mediavault.app.data

import android.content.Context
import android.media.MediaScannerConnection
import android.os.StatFs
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
    val previewMediaPath: String? = null
)

data class VaultMediaItem(
    val mode: MediaMode,
    val folderName: String,
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val videoId: String? = null,
    val coverPath: String? = null
)

class VaultLibraryRepository(
    private val context: Context,
    private val policy: VaultPathPolicy
) {

    fun ensureBaseDirectories() {
        File(policy.mediaRoot(MediaMode.AUDIO)).mkdirs()
        File(policy.mediaRoot(MediaMode.VIDEO)).mkdirs()
        File(policy.metaDir()).mkdirs()
        File(policy.tempDir()).mkdirs()
        File(policy.tempDir(), ".nomedia").runCatching { createNewFile() }
        File(policy.metaDir(), ".nomedia").runCatching { createNewFile() }
        migrateLegacySinglesFolder(MediaMode.AUDIO)
        migrateLegacySinglesFolder(MediaMode.VIDEO)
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
        val dirsToCheck = if (!folderName.isNullOrBlank()) {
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
        if (deleted && item.mode == MediaMode.AUDIO && parent != null) {
            rebuildM3u8(parent)
        }
        return deleted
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

    private fun isMediaFile(file: File, mode: MediaMode): Boolean {
        val ext = file.extension.lowercase()
        return when (mode) {
            MediaMode.AUDIO -> ext in AUDIO_EXTS
            MediaMode.VIDEO -> ext in VIDEO_EXTS
        }
    }

    companion object {
        private val AUDIO_EXTS = setOf("m4a", "mp3", "opus", "ogg", "flac", "wav", "aac")
        private val VIDEO_EXTS = setOf("mp4", "mkv", "webm", "mov")
    }
}
