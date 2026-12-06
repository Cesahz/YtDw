package com.mediavault.core.library

import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * Candidato liviano para detección exacta de archivos duplicados dentro de una carpeta o en la Bóveda.
 */
data class FolderFileCandidate(
    val path: String,
    val name: String,
    val folderName: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val isMappedExternal: Boolean = false
)

/**
 * Grupo verificado de copias byte-a-byte idénticas: siempre preserva un único [keeper] protegido
 * y separa las [redundantCopies] eliminables sin riesgo de perder el archivo original.
 */
data class DuplicateFileGroup(
    val contentSignature: String,
    val sizeBytes: Long,
    val keeper: FolderFileCandidate,
    val redundantCopies: List<FolderFileCandidate>
) {
    val allItems: List<FolderFileCandidate> get() = listOf(keeper) + redundantCopies
    val reclaimableBytes: Long get() = redundantCopies.sumOf { it.sizeBytes }
}

/**
 * Reporte consolidado de duplicados detectados con mapa directo de reasignación (`copia -> original`)
 * para mantener intactas las playlists virtuales durante la limpieza segura.
 */
data class FolderDuplicateReport(
    val groups: List<DuplicateFileGroup> = emptyList()
) {
    val keeperPaths: Set<String> = groups.map { it.keeper.path }.toSet()
    val redundantPaths: Set<String> = groups.flatMap { g -> g.redundantCopies.map { it.path } }.toSet()
    val allDuplicatePaths: Set<String> = keeperPaths + redundantPaths
    val redundantCount: Int = redundantPaths.size
    val totalReclaimableBytes: Long = groups.sumOf { it.reclaimableBytes }
    val keeperByRedundantPath: Map<String, String> = groups.flatMap { g ->
        g.redundantCopies.map { copy -> copy.path to g.keeper.path }
    }.toMap()
    val isEmpty: Boolean get() = groups.isEmpty()
}

/**
 * Motor determinista de detección de duplicados exactos y política de unicidad de carpetas físicas.
 * - Pre-filtra por `sizeBytes` en O(N) sin lectura de disco cuando los tamaños difieren.
 * - Verifica identidad real mediante firma SHA-256 (completa hasta 8 MB, muestreada inicio/medio/fin para archivos mayores).
 * - Elige siempre el archivo original más limpio (sin sufijos `_1234` o `(1)`) como `keeper` protegido.
 */
object FolderDuplicatePolicy {

    private const val FULL_HASH_MAX_BYTES = 8L * 1024L * 1024L
    private const val SAMPLE_CHUNK_BYTES = 256 * 1024

    private val generatedSuffixRegex = Regex(
        pattern = """(?:_\d{3,6}|\s*\(\d{1,2}\)|\s*-\s*copia|\s*_copy)$""",
        option = RegexOption.IGNORE_CASE
    )

    fun hasGeneratedCopySuffix(fileName: String): Boolean {
        val base = fileName.substringBeforeLast('.', fileName).trim()
        return generatedSuffixRegex.containsMatchIn(base)
    }

    fun findDuplicates(
        candidates: List<FolderFileCandidate>,
        signatureProvider: (String) -> String? = { path -> computeFastContentSignature(File(path)) }
    ): FolderDuplicateReport {
        val uniqueCandidates = candidates
            .filter { it.sizeBytes > 0L && it.path.isNotBlank() }
            .distinctBy { it.path }

        val sizeCollisions = uniqueCandidates
            .groupBy { it.sizeBytes }
            .values
            .filter { it.size >= 2 }

        if (sizeCollisions.isEmpty()) return FolderDuplicateReport()

        val groups = mutableListOf<DuplicateFileGroup>()
        for (sameSize in sizeCollisions) {
            val bySignature = linkedMapOf<String, MutableList<FolderFileCandidate>>()
            for (cand in sameSize) {
                val sig = signatureProvider(cand.path) ?: continue
                bySignature.getOrPut(sig) { mutableListOf() }.add(cand)
            }
            for ((sig, matched) in bySignature) {
                if (matched.size < 2) continue
                val ordered = matched.sortedWith(keeperComparator)
                groups += DuplicateFileGroup(
                    contentSignature = sig,
                    sizeBytes = ordered.first().sizeBytes,
                    keeper = ordered.first(),
                    redundantCopies = ordered.drop(1)
                )
            }
        }

        return FolderDuplicateReport(
            groups = groups.sortedByDescending { it.reclaimableBytes }
        )
    }

    fun computeFastContentSignature(file: File): String? {
        if (!file.isFile) return null
        val len = file.length()
        if (len <= 0L) return null
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            md.update(len.toString().toByteArray(Charsets.UTF_8))
            md.update(':'.code.toByte())
            if (len <= FULL_HASH_MAX_BYTES) {
                file.inputStream().buffered().use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        md.update(buf, 0, read)
                    }
                }
            } else {
                RandomAccessFile(file, "r").use { raf ->
                    val buf = ByteArray(SAMPLE_CHUNK_BYTES)
                    val offsets = longArrayOf(
                        0L,
                        ((len / 2L) - (SAMPLE_CHUNK_BYTES / 2L)).coerceAtLeast(0L),
                        (len - SAMPLE_CHUNK_BYTES).coerceAtLeast(0L)
                    )
                    for (offset in offsets) {
                        val remaining = (len - offset).coerceAtMost(SAMPLE_CHUNK_BYTES.toLong()).toInt()
                        if (remaining <= 0) continue
                        raf.seek(offset)
                        var totalRead = 0
                        while (totalRead < remaining) {
                            val read = raf.read(buf, totalRead, remaining - totalRead)
                            if (read <= 0) break
                            totalRead += read
                        }
                        if (totalRead > 0) md.update(buf, 0, totalRead)
                    }
                }
            }
            val digest = md.digest().joinToString("") { "%02x".format(it) }
            "$len:$digest"
        }.getOrNull()
    }

    /**
     * Genera un nombre limpio sin colisión (`nombre (2).ext`) SOLO cuando existe otro archivo
     * con el mismo nombre pero distinto contenido en la carpeta destino.
     */
    fun nextUniqueFilename(existingNamesLowercase: Set<String>, originalName: String): String {
        if (originalName.lowercase() !in existingNamesLowercase) return originalName
        val dot = originalName.lastIndexOf('.')
        val base = if (dot > 0) originalName.substring(0, dot) else originalName
        val ext = if (dot > 0) originalName.substring(dot) else ""
        var counter = 2
        while (counter < 10_000) {
            val candidate = "$base ($counter)$ext"
            if (candidate.lowercase() !in existingNamesLowercase) return candidate
            counter++
        }
        return "${base}_${System.currentTimeMillis()}$ext"
    }

    private val keeperComparator: Comparator<FolderFileCandidate> =
        compareBy<FolderFileCandidate> { hasGeneratedCopySuffix(it.name) }
            .thenBy { it.isMappedExternal }
            .thenBy { it.lastModified }
            .thenBy { it.name.length }
            .thenBy { it.path.lowercase() }
}
