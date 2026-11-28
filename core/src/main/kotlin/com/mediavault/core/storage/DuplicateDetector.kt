package com.mediavault.core.storage

import com.mediavault.core.model.MediaMode

enum class DuplicateAction {
    SKIP,
    COPY_LOCAL,
    MOVE_LOCAL,
    REDOWNLOAD
}

data class IndexedMediaRecord(
    val videoId: String,
    val mode: MediaMode,
    val isClip: Boolean = false,
    val title: String,
    val folderName: String,
    val filePath: String
)

data class PendingDownloadCandidate(
    val url: String,
    val videoId: String?,
    val title: String,
    val mode: MediaMode,
    val targetFolder: String,
    val isClip: Boolean = false
)

data class DuplicateConflict(
    val candidate: PendingDownloadCandidate,
    val existing: IndexedMediaRecord,
    val sameFolder: Boolean
)

/**
 * Detecta duplicados exactos por (videoId, mode) excluyendo clips recortados (`isClip = true`)
 * para evitar descargas redundantes y ofrecer acciones tipo Windows (omitir, copiar, mover, reemplazar).
 */
object DuplicateDetector {

    fun findConflicts(
        candidates: List<PendingDownloadCandidate>,
        existingIndex: List<IndexedMediaRecord>,
        fileExists: (String) -> Boolean
    ): List<DuplicateConflict> {
        if (candidates.isEmpty() || existingIndex.isEmpty()) return emptyList()

        val activeByKey = existingIndex
            .filter { !it.isClip && fileExists(it.filePath) }
            .associateBy { it.videoId to it.mode }

        val conflicts = mutableListOf<DuplicateConflict>()
        for (c in candidates) {
            if (c.isClip) continue
            val vid = c.videoId ?: continue
            val hit = activeByKey[vid to c.mode] ?: continue
            conflicts += DuplicateConflict(
                candidate = c,
                existing = hit,
                sameFolder = hit.folderName.equals(c.targetFolder, ignoreCase = true)
            )
        }
        return conflicts
    }
}
