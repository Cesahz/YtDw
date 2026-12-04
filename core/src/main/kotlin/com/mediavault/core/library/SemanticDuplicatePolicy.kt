package com.mediavault.core.library

import kotlin.math.abs

data class SemanticCandidate(
    val filePath: String,
    val displayName: String,
    val cleanTitle: String,
    val artist: String?,
    val variantTag: String?,
    val durationMs: Long,
    val sizeBytes: Long,
    val folderName: String,
    val isAudio: Boolean
)

data class SemanticDuplicateGroup(
    val groupKey: String,
    val displayTitle: String,
    val variantTag: String?,
    val items: List<SemanticCandidate>
)

/**
 * Detector bajo demanda de duplicados semánticos (misma canción en distinta calidad,
 * formato o carpeta): agrupa por `cleanTitle` + `variantTag` + compatibilidad de artista
 * y cercanía de duración (`±2.5 s`).
 */
object SemanticDuplicatePolicy {

    const val DEFAULT_DURATION_TOLERANCE_MS: Long = 2_500L

    fun findSemanticDuplicates(
        candidates: List<SemanticCandidate>,
        maxDurationDeltaMs: Long = DEFAULT_DURATION_TOLERANCE_MS,
        exactDuplicatePathsToSkip: Set<String> = emptySet()
    ): List<SemanticDuplicateGroup> {
        val eligible = candidates.filter { item ->
            item.isAudio &&
                item.filePath !in exactDuplicatePathsToSkip &&
                !MetadataCleaner.isRawOrUnidentifiedName(item.cleanTitle)
        }
        if (eligible.size < 2) return emptyList()

        // Agrupar primero por (cleanTitle normalizado, variantTag normalizado)
        val buckets = eligible.groupBy { item ->
            val titleKey = MetadataCleaner.normalizeComparisonKey(item.cleanTitle)
            val variantKey = MetadataCleaner.normalizeComparisonKey(item.variantTag.orEmpty())
            "$titleKey|$variantKey"
        }

        val groups = ArrayList<SemanticDuplicateGroup>()
        for ((bucketKey, bucketItems) in buckets) {
            val titlePart = bucketKey.substringBefore('|')
            if (titlePart.length < 3 || bucketItems.size < 2) continue

            val clusters = ArrayList<MutableList<SemanticCandidate>>()
            for (item in bucketItems) {
                val matchedCluster = clusters.firstOrNull { cluster ->
                    val anchor = cluster.first()
                    areArtistsCompatible(anchor.artist, item.artist) &&
                        areDurationsCompatible(anchor.durationMs, item.durationMs, maxDurationDeltaMs)
                }
                if (matchedCluster != null) {
                    matchedCluster += item
                } else {
                    clusters += mutableListOf(item)
                }
            }

            clusters.forEachIndexed { idx, cluster ->
                if (cluster.size >= 2) {
                    // Ordenar recomendando conservar el archivo de mayor tamaño/calidad y nombre limpio
                    val ordered = cluster.sortedWith(
                        compareByDescending<SemanticCandidate> { it.sizeBytes }
                            .thenBy { it.displayName.length }
                            .thenBy { it.filePath }
                    )
                    val first = ordered.first()
                    groups += SemanticDuplicateGroup(
                        groupKey = "$bucketKey#$idx",
                        displayTitle = first.cleanTitle,
                        variantTag = first.variantTag,
                        items = ordered
                    )
                }
            }
        }

        return groups.sortedBy { it.displayTitle.lowercase() }
    }

    private fun areArtistsCompatible(a: String?, b: String?): Boolean {
        val normA = MetadataCleaner.normalizeComparisonKey(a.orEmpty())
        val normB = MetadataCleaner.normalizeComparisonKey(b.orEmpty())
        if (normA.isBlank() || normB.isBlank()) return true
        if (normA == normB) return true
        return normA.contains(normB) || normB.contains(normA)
    }

    private fun areDurationsCompatible(aMs: Long, bMs: Long, toleranceMs: Long): Boolean {
        if (aMs <= 0L || bMs <= 0L) return true
        return abs(aMs - bMs) <= toleranceMs
    }
}
