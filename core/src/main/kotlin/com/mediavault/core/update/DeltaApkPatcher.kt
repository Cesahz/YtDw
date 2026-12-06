package com.mediavault.core.update

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

sealed class DeltaPatchResult {
    data class Success(val outputFile: File, val sha256Hex: String) : DeltaPatchResult()
    data class Failed(val reason: String) : DeltaPatchResult()
}

/**
 * Aplicador y generador de parches binarios delta en streaming (`YTDWDLT1`, comprimido con GZIP).
 *
 * Permite descargar únicamente los bloques modificados de un APK (~3–6 MB en lugar de ~67 MB),
 * reconstruyendo bit a bit el APK firmado oficial sobre el dispositivo con <2 MB de RAM y
 * validando integridad SHA-256 tanto del APK base como del APK reconstruido.
 */
object DeltaApkPatcher {

    private val MAGIC = "YTDWDLT1".toByteArray(Charsets.US_ASCII)
    private const val OP_EOF: Byte = 0
    private const val OP_COPY: Byte = 1
    private const val OP_LITERAL: Byte = 2
    private const val IO_BUFFER = 64 * 1024
    private const val MAX_PATCH_TARGET_BYTES = 512L * 1024L * 1024L

    fun applyPatch(
        baseApk: File,
        patchFile: File,
        outputApk: File,
        expectedTargetSha256: String? = null
    ): DeltaPatchResult {
        if (!baseApk.isFile) return DeltaPatchResult.Failed("APK base no accesible")
        if (!patchFile.isFile) return DeltaPatchResult.Failed("Archivo de parche inexistente")

        val actualBaseHash = computeSha256Bytes(baseApk)
        outputApk.parentFile?.mkdirs()
        if (outputApk.exists()) outputApk.delete()

        return try {
            val resultSha = DataInputStream(
                BufferedInputStream(GZIPInputStream(FileInputStream(patchFile), IO_BUFFER), IO_BUFFER)
            ).use { input ->
                val magic = ByteArray(MAGIC.size)
                input.readFully(magic)
                if (!magic.contentEquals(MAGIC)) {
                    return DeltaPatchResult.Failed("Cabecera de parche delta inválida")
                }

                val expectedBaseHash = ByteArray(32).also { input.readFully(it) }
                if (!actualBaseHash.contentEquals(expectedBaseHash)) {
                    return DeltaPatchResult.Failed("El APK instalado no coincide con la base del parche")
                }

                val patchTargetHash = ByteArray(32).also { input.readFully(it) }
                val expectedTargetSize = input.readLong()
                if (expectedTargetSize <= 0L || expectedTargetSize > MAX_PATCH_TARGET_BYTES) {
                    return DeltaPatchResult.Failed("Tamaño objetivo inválido en parche delta")
                }

                val md = MessageDigest.getInstance("SHA-256")
                var writtenBytes = 0L
                val buf = ByteArray(IO_BUFFER)
                val baseLen = baseApk.length()

                RandomAccessFile(baseApk, "r").use { baseRaf ->
                    DigestOutputStream(BufferedOutputStream(FileOutputStream(outputApk), IO_BUFFER), md).use { out ->
                        loop@ while (true) {
                            val op = input.readByte()
                            when (op) {
                                OP_EOF -> break@loop
                                OP_COPY -> {
                                    val offset = input.readLong()
                                    val len = input.readInt()
                                    if (offset < 0L || len < 0 || offset > baseLen || len.toLong() > baseLen - offset) {
                                        throw IllegalStateException("Rango COPY fuera de límites")
                                    }
                                    if (len.toLong() > expectedTargetSize - writtenBytes) {
                                        throw IllegalStateException("Parche delta excede el tamaño objetivo declarado")
                                    }
                                    baseRaf.seek(offset)
                                    var remaining = len
                                    while (remaining > 0) {
                                        val chunk = minOf(remaining, buf.size)
                                        baseRaf.readFully(buf, 0, chunk)
                                        out.write(buf, 0, chunk)
                                        remaining -= chunk
                                        writtenBytes += chunk
                                    }
                                }
                                OP_LITERAL -> {
                                    val len = input.readInt()
                                    if (len < 0) throw IllegalStateException("Longitud LITERAL negativa")
                                    if (len.toLong() > expectedTargetSize - writtenBytes) {
                                        throw IllegalStateException("Parche delta excede el tamaño objetivo declarado")
                                    }
                                    var remaining = len
                                    while (remaining > 0) {
                                        val chunk = minOf(remaining, buf.size)
                                        input.readFully(buf, 0, chunk)
                                        out.write(buf, 0, chunk)
                                        remaining -= chunk
                                        writtenBytes += chunk
                                    }
                                }
                                else -> throw IllegalStateException("Operación desconocida: $op")
                            }
                        }
                        out.flush()
                    }
                }

                if (writtenBytes != expectedTargetSize) {
                    outputApk.delete()
                    return DeltaPatchResult.Failed("Tamaño reconstruido no coincide ($writtenBytes != $expectedTargetSize)")
                }

                val actualTargetHash = md.digest()
                if (!actualTargetHash.contentEquals(patchTargetHash)) {
                    outputApk.delete()
                    return DeltaPatchResult.Failed("SHA-256 reconstruido no coincide con el parche")
                }

                val actualHex = actualTargetHash.toHexString()
                if (!expectedTargetSha256.isNullOrBlank() && !actualHex.equals(expectedTargetSha256.trim(), ignoreCase = true)) {
                    outputApk.delete()
                    return DeltaPatchResult.Failed("SHA-256 reconstruido no coincide con SHA256SUMS")
                }
                actualHex
            }
            DeltaPatchResult.Success(outputApk, resultSha)
        } catch (ex: Exception) {
            outputApk.delete()
            DeltaPatchResult.Failed(ex.message ?: "Error aplicando parche delta")
        }
    }

    /**
     * Generador de referencia en Kotlin (usado en pruebas unitarias herméticas de ida y vuelta).
     */
    fun createPatch(baseFile: File, targetFile: File, patchFile: File, blockSize: Int = 4096) {
        val baseBytes = baseFile.readBytes()
        val targetBytes = targetFile.readBytes()
        val baseHash = sha256Bytes(baseBytes)
        val targetHash = sha256Bytes(targetBytes)

        // Índice de bloques de baseFile por digest SHA-256 (primeros 8 bytes como clave rápida)
        val index = HashMap<Long, MutableList<Int>>()
        var pos = 0
        while (pos + blockSize <= baseBytes.size) {
            val key = blockKey(baseBytes, pos, blockSize)
            index.getOrPut(key) { ArrayList(2) }.add(pos)
            pos += blockSize
        }

        patchFile.parentFile?.mkdirs()
        DataOutputStream(
            BufferedOutputStream(GZIPOutputStream(FileOutputStream(patchFile)), IO_BUFFER)
        ).use { out ->
            out.write(MAGIC)
            out.write(baseHash)
            out.write(targetHash)
            out.writeLong(targetBytes.size.toLong())

            var literalStart = 0
            var cursor = 0

            fun flushLiteral(endExclusive: Int) {
                val len = endExclusive - literalStart
                if (len > 0) {
                    out.writeByte(OP_LITERAL.toInt())
                    out.writeInt(len)
                    out.write(targetBytes, literalStart, len)
                }
                literalStart = endExclusive
            }

            while (cursor + blockSize <= targetBytes.size) {
                val key = blockKey(targetBytes, cursor, blockSize)
                val candidates = index[key]
                var matchedBaseOffset = -1
                if (candidates != null) {
                    for (baseOff in candidates) {
                        if (rangesEqual(baseBytes, baseOff, targetBytes, cursor, blockSize)) {
                            matchedBaseOffset = baseOff
                            break
                        }
                    }
                }
                if (matchedBaseOffset >= 0) {
                    flushLiteral(cursor)
                    var matchLen = blockSize
                    while (cursor + matchLen < targetBytes.size &&
                        matchedBaseOffset + matchLen < baseBytes.size &&
                        baseBytes[matchedBaseOffset + matchLen] == targetBytes[cursor + matchLen]
                    ) {
                        matchLen++
                    }
                    out.writeByte(OP_COPY.toInt())
                    out.writeLong(matchedBaseOffset.toLong())
                    out.writeInt(matchLen)
                    cursor += matchLen
                    literalStart = cursor
                } else {
                    cursor++
                }
            }
            flushLiteral(targetBytes.size)
            out.writeByte(OP_EOF.toInt())
            out.flush()
        }
    }

    private fun blockKey(data: ByteArray, offset: Int, len: Int): Long {
        var h = 1125899906842597L
        for (i in offset until offset + len) {
            h = 31L * h + data[i].toLong()
        }
        return h
    }

    private fun rangesEqual(a: ByteArray, aOff: Int, b: ByteArray, bOff: Int, len: Int): Boolean {
        for (i in 0 until len) {
            if (a[aOff + i] != b[bOff + i]) return false
        }
        return true
    }

    private fun computeSha256Bytes(file: File): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(IO_BUFFER)
        FileInputStream(file).use { input ->
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest()
    }

    private fun sha256Bytes(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun ByteArray.toHexString(): String = joinToString("") { "%02x".format(it) }
}
