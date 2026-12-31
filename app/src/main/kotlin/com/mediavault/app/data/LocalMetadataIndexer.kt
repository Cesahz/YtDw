package com.mediavault.app.data

import android.media.MediaMetadataRetriever
import com.mediavault.core.library.MetadataCleaner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.File

/**
 * Indexador incremental de baja prioridad (1 hilo dedicado en `Dispatchers.IO`):
 * lee `MediaMetadataRetriever` únicamente para archivos nuevos o modificados (tamaño o fecha)
 * y preserva siempre las ediciones manuales del usuario (`cleanTitle`, `artist`, `customCoverPath`, `variantTag`).
 */
class LocalMetadataIndexer(
    private val metadataDao: LocalMediaMetadataDao
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    private val singleThreadDispatcher = Dispatchers.IO.limitedParallelism(1)

    /**
     * Indexa únicamente los elementos faltantes o desactualizados en caché Room.
     * Devuelve el número de archivos recién indexados (0 si todo estaba en caché).
     */
    suspend fun indexMissingOrChanged(items: List<VaultMediaItem>): Int = withContext(singleThreadDispatcher) {
        if (items.isEmpty()) return@withContext 0
        val existingByPath = runCatching { metadataDao.getAllOnce() }
            .getOrDefault(emptyList())
            .associateBy { it.filePath }

        val toIndex = items.filter { item ->
            val cached = existingByPath[item.path]
            cached == null ||
                cached.fileSizeBytes != item.sizeBytes ||
                cached.lastModifiedMillis != item.lastModified
        }
        if (toIndex.isEmpty()) return@withContext 0

        val batch = ArrayList<LocalMediaMetadataEntity>(16)
        var indexedCount = 0

        for (item in toIndex) {
            currentCoroutineContext().ensureActive()
            val file = File(item.path)
            if (!file.isFile) continue
            // Re-leer la fila actual justo antes de construir el upsert para no pisar ediciones manuales
            val existing = runCatching { metadataDao.getByPath(item.path) }.getOrNull() ?: existingByPath[item.path]
            val extracted = extractFileMetadata(file)
            val cleaned = MetadataCleaner.clean(
                rawFileName = file.name,
                embeddedTitle = extracted.embeddedTitle,
                embeddedArtist = extracted.artist,
                existingVariantTag = existing?.variantTag
            )
            val now = System.currentTimeMillis()
            val entity = LocalMediaMetadataEntity(
                filePath = item.path,
                fileSizeBytes = item.sizeBytes,
                lastModifiedMillis = item.lastModified,
                durationMs = extracted.durationMs.takeIf { it > 0L } ?: (existing?.durationMs ?: 0L),
                artist = existing?.artist?.takeIf { it.isNotBlank() } ?: cleaned.artist,
                album = existing?.album?.takeIf { it.isNotBlank() } ?: extracted.album,
                cleanTitle = existing?.cleanTitle?.takeIf { it.isNotBlank() }
                    ?: cleaned.cleanTitle.takeIf { !cleaned.isUnidentified && it.isNotBlank() },
                variantTag = existing?.variantTag?.takeIf { it.isNotBlank() } ?: cleaned.variantTag,
                customCoverPath = existing?.customCoverPath,
                mimeType = extracted.mimeType ?: existing?.mimeType,
                sourceType = if (item.isMappedExternal) {
                    LocalMediaMetadataEntity.SOURCE_MAPPED_EXTERNAL
                } else {
                    LocalMediaMetadataEntity.SOURCE_VAULT
                },
                isHidden = existing?.isHidden ?: false,
                indexedAtMillis = now
            )
            batch += entity
            indexedCount++

            if (batch.size >= 16) {
                runCatching { metadataDao.upsertAll(batch.toList()) }
                batch.clear()
                yield()
            }
        }

        if (batch.isNotEmpty()) {
            runCatching { metadataDao.upsertAll(batch.toList()) }
        }
        indexedCount
    }

    internal data class ExtractedFileMeta(
        val durationMs: Long,
        val artist: String?,
        val album: String?,
        val embeddedTitle: String?,
        val mimeType: String?
    )

    internal fun readRawEmbeddedMetadata(file: File): ExtractedFileMeta = extractFileMetadata(file)

    private fun extractFileMetadata(file: File): ExtractedFileMeta {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.trim()
                ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                    ?.trim()
                    ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.trim()
                ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.trim()
                ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
            val mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            ExtractedFileMeta(
                durationMs = durationMs,
                artist = artist,
                album = album,
                embeddedTitle = title,
                mimeType = mime
            )
        } catch (_: Throwable) {
            ExtractedFileMeta(0L, null, null, null, null)
        } finally {
            runCatching { retriever.release() }
        }
    }
}
