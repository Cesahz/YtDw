package com.mediavault.core.update

import java.io.File
import java.io.FileInputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

sealed interface UpdateResult {
    data class Updated(val version: String) : UpdateResult
    data class Failed(val reason: String) : UpdateResult
}

interface BinaryDownloader {
    /** Descarga [url] hacia [destFile] y devuelve true si la descarga HTTP fue 200 OK. */
    fun downloadToFile(url: String, destFile: File): Boolean

    /** Descarga contenido de texto (ej. SHA2-256SUMS). */
    fun downloadText(url: String): String?
}

fun interface EngineSmokeTester {
    /** Ejecuta el binario recien descargado (ej. `--version`) y devuelve la version o null si fallo. */
    fun verifyVersion(binaryFile: File): String?
}

/**
 * Actualizador atomico de yt-dlp:
 * 1. Usa endpoints directos `/releases/latest/download/` (evita rate-limit 60 req/h de GitHub API).
 * 2. Verifica SHA-256 contra SHA2-256SUMS oficial.
 * 3. Ejecuta smoke-test del nuevo binario antes del swap.
 * 4. Hace reemplazo atomico con backup `.bak` y rollback automatico si algo falla.
 */
class AtomicEngineUpdater(
    private val downloader: BinaryDownloader,
    private val smokeTester: EngineSmokeTester,
    private val binaryUrl: String = DEFAULT_BINARY_URL,
    private val checksumsUrl: String = DEFAULT_CHECKSUMS_URL,
    private val assetName: String = DEFAULT_ASSET_NAME
) {

    fun update(targetBinary: File): UpdateResult {
        val parent = targetBinary.parentFile
            ?: return UpdateResult.Failed("Ruta de binario invalida")
        parent.mkdirs()

        val tmpFile = File(parent, "${targetBinary.name}.tmp")
        val bakFile = File(parent, "${targetBinary.name}.bak")
        tmpFile.delete()

        try {
            val checksumsText = downloader.downloadText(checksumsUrl)
                ?: return UpdateResult.Failed("No se pudo descargar SHA2-256SUMS")
            val expectedHash = parseExpectedSha256(checksumsText, assetName)
                ?: return UpdateResult.Failed("No se encontro hash SHA-256 para '$assetName'")

            if (!downloader.downloadToFile(binaryUrl, tmpFile) || !tmpFile.isFile || tmpFile.length() == 0L) {
                return UpdateResult.Failed("Fallo la descarga del binario yt-dlp")
            }

            val actualHash = computeSha256(tmpFile)
            if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                return UpdateResult.Failed("SHA-256 invalido: esperado $expectedHash, recibido $actualHash")
            }

            tmpFile.setExecutable(true, true)
            val version = smokeTester.verifyVersion(tmpFile)?.trim()
            if (version.isNullOrEmpty()) {
                return UpdateResult.Failed("El binario descargado fallo el smoke-test")
            }

            // Reemplazo atomico con respaldo y rollback
            val hadPrevious = targetBinary.exists()
            if (hadPrevious) {
                bakFile.delete()
                moveAtomicOrFallback(targetBinary, bakFile)
            }

            return try {
                moveAtomicOrFallback(tmpFile, targetBinary)
                bakFile.delete()
                UpdateResult.Updated(version)
            } catch (swapErr: Exception) {
                if (hadPrevious && bakFile.exists()) {
                    runCatching { moveAtomicOrFallback(bakFile, targetBinary) }
                }
                UpdateResult.Failed("Fallo el reemplazo atomico: ${swapErr.message}")
            }
        } catch (ex: Exception) {
            return UpdateResult.Failed(ex.message ?: "Error inesperado durante actualizacion")
        } finally {
            tmpFile.delete()
        }
    }

    private fun moveAtomicOrFallback(source: File, dest: File) {
        try {
            Files.move(
                source.toPath(),
                dest.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        } catch (_: Exception) {
            Files.move(
                source.toPath(),
                dest.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
        }
    }

    companion object {
        const val DEFAULT_ASSET_NAME = "yt-dlp"
        const val DEFAULT_BINARY_URL =
            "https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp"
        const val DEFAULT_CHECKSUMS_URL =
            "https://github.com/yt-dlp/yt-dlp/releases/latest/download/SHA2-256SUMS"

        fun parseExpectedSha256(checksumsText: String, assetName: String): String? {
            for (rawLine in checksumsText.lineSequence()) {
                val line = rawLine.trim()
                if (line.isEmpty()) continue
                val parts = line.split(Regex("""\s+"""), limit = 2)
                if (parts.size == 2 && parts[1].trimStart('*').removePrefix("./") == assetName) {
                    val hash = parts[0].lowercase()
                    if (hash.length == 64 && hash.all { it in '0'..'9' || it in 'a'..'f' }) {
                        return hash
                    }
                }
            }
            return null
        }

        fun computeSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(16 * 1024)
            FileInputStream(file).use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
