package com.mediavault.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.ui.graphics.Color
import com.mediavault.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Almacén ligero de portadas locales en `filesDir/covers/` (~15-30 KB por pista):
 * - Resuelve portadas reales para todos los audios y videos de Bóveda aunque yt-dlp no embeba
 *   metadatos ID3/MP4 en Android.
 * - Provee bytes JPEG para Media3 (`MediaMetadata.artworkData`) habilitando el fondo moderno y
 *   carátula en pantalla de bloqueo, barra de estado e isla dinámica.
 * - Extrae un acento cromático vibrante y legible a partir de cualquier portada.
 */
class LocalCoverArtStore(
    private val context: Context,
    private val externalCoversDirPath: String? = null
) {

    private val internalCoversDir: File by lazy {
        File(context.filesDir, "covers").apply { mkdirs() }
    }
    private val embeddedArtworkCache = ConcurrentHashMap<String, Boolean>()

    private fun resolveExternalCoversDir(): File? {
        val raw = externalCoversDirPath?.takeIf { it.isNotBlank() } ?: return null
        val dir = File(raw)
        return runCatching {
            if (dir.isDirectory || dir.mkdirs()) {
                File(dir, ".nomedia").runCatching { if (!exists()) createNewFile() }
                dir
            } else null
        }.getOrNull()
    }

    fun coverFileForVideoId(videoId: String): File =
        File(resolveExternalCoversDir() ?: internalCoversDir, "${sanitizeKey(videoId)}.jpg")

    fun existingCoverFile(videoId: String?): File? {
        if (videoId.isNullOrBlank()) return null
        val key = "${sanitizeKey(videoId)}.jpg"
        val ext = resolveExternalCoversDir()?.let { File(it, key) }
        if (ext != null && ext.isFile && ext.length() > 1_024L) return ext
        val internal = File(internalCoversDir, key)
        if (internal.isFile && internal.length() > 1_024L) {
            // Espejar atómicamente a .meta/covers para sobrevivir futuras reinstalaciones
            if (ext != null) {
                runCatching {
                    val tmp = File(ext.parentFile, "${ext.name}.${System.nanoTime()}.tmp")
                    internal.copyTo(tmp, overwrite = true)
                    if (!tmp.renameTo(ext)) {
                        tmp.delete()
                    }
                }
            }
            return internal
        }
        return null
    }

    suspend fun saveCoverForVideoId(videoId: String, preferredUrl: String? = null): File? =
        withContext(Dispatchers.IO) {
            if (videoId.isBlank()) return@withContext null
            existingCoverFile(videoId)?.let { return@withContext it }

            val candidates = buildList {
                add("https://i.ytimg.com/vi/$videoId/maxresdefault.jpg")
                add("https://i.ytimg.com/vi/$videoId/sddefault.jpg")
                preferredUrl?.trim()?.takeIf { it.startsWith("http") }?.let { add(it) }
                add("https://i.ytimg.com/vi/$videoId/hqdefault.jpg")
                add("https://i.ytimg.com/vi/$videoId/mqdefault.jpg")
            }.distinct()

            for (url in candidates) {
                val bytes = downloadImageBytes(url)
                if (bytes != null && bytes.size > 1_024) {
                    val saved = writeCoverBytes(videoId, bytes)
                    if (saved != null) return@withContext saved
                }
            }
            null
        }

    /**
     * Guarda una portada desde cualquier URL (SoundCloud, Twitch, TikTok, etc.) bajo una clave estable.
     */
    suspend fun saveCoverFromUrl(key: String, imageUrl: String?): File? =
        withContext(Dispatchers.IO) {
            if (key.isBlank() || imageUrl.isNullOrBlank() || !imageUrl.startsWith("http")) return@withContext null
            existingCoverFile(key)?.let { return@withContext it }
            val bytes = downloadImageBytes(imageUrl) ?: return@withContext null
            if (bytes.size <= 1_024) return@withContext null
            writeCoverBytes(key, bytes)
        }

    /**
     * Guarda una portada personalizada elegida por el usuario desde galería/archivos
     * en `.meta/covers/custom_<key>.jpg` para que persista aunque borre la imagen original.
     */
    suspend fun saveCustomCoverFromUri(trackPath: String, imageUri: Uri): File? =
        withContext(Dispatchers.IO) {
            val rawBytes = runCatching {
                context.contentResolver.openInputStream(imageUri)?.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8 * 1024)
                    var total = 0
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_CUSTOM_COVER_INPUT_BYTES) {
                            return@use null
                        }
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                }
            }.getOrNull() ?: return@withContext null
            if (rawBytes.size < 256) return@withContext null
            val normalizedJpeg = transcodeBoundedJpeg(rawBytes, maxEdgePx = 800, quality = 85)
                ?: return@withContext null
            val key = "custom_${trackPath.hashCode().toUInt().toString(16)}"
            writeCoverBytes(key, normalizedJpeg)
        }

    /**
     * Indica rápidamente si un archivo de audio local trae portada embebida (ID3/MP4/FLAC),
     * con caché en memoria por `(ruta, tamaño, fecha)` para evitar abrir `MediaMetadataRetriever`
     * repetidamente en cada refresco de Bóveda.
     */
    fun hasEmbeddedArtwork(localFilePath: String): Boolean {
        val file = File(localFilePath)
        if (!file.isFile) return false
        val cacheKey = "${file.absolutePath}:${file.length()}:${file.lastModified()}"
        embeddedArtworkCache[cacheKey]?.let { return it }
        val retriever = MediaMetadataRetriever()
        val result = try {
            retriever.setDataSource(file.absolutePath)
            val pic = retriever.embeddedPicture
            pic != null && pic.size > 512
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { retriever.release() }
        }
        if (embeddedArtworkCache.size > 2_500) {
            embeddedArtworkCache.clear()
        }
        embeddedArtworkCache[cacheKey] = result
        return result
    }

    private fun writeCoverBytes(key: String, bytes: ByteArray): File? {
        val filename = "${sanitizeKey(key)}.jpg"
        val targets = listOfNotNull(
            resolveExternalCoversDir()?.let { File(it, filename) },
            File(internalCoversDir, filename)
        )
        var primarySaved: File? = null
        for (dest in targets) {
            val parent = dest.parentFile ?: continue
            val tmp = File(parent, "${dest.name}.${System.nanoTime()}.tmp")
            val ok = runCatching {
                FileOutputStream(tmp).use { it.write(bytes) }
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                }
                true
            }.getOrDefault(false)
            if (ok && dest.isFile) {
                if (primarySaved == null) primarySaved = dest
            } else {
                tmp.delete()
            }
        }
        return primarySaved
    }

    fun readLocalArtworkBytes(
        localFilePath: String?,
        coverFilePath: String?,
        videoId: String?
    ): ByteArray? {
        // 1. Archivo de portada ya cacheado en disco (instantáneo)
        val cached = coverFilePath?.let { File(it) }?.takeIf { it.isFile && it.length() > 1_024L }
            ?: existingCoverFile(videoId)
        if (cached != null) {
            return runCatching { compressArtworkForMediaSession(cached.readBytes()) }.getOrNull()
        }

        // 2. Carátula embebida o fotograma local vía MediaMetadataRetriever
        val mediaFile = localFilePath?.let { File(it) }?.takeIf { it.isFile } ?: return null
        val isVideoExt = mediaFile.extension.lowercase() in setOf("mp4", "mkv", "webm", "mov", "avi", "m4v")
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(mediaFile.absolutePath)
            val embedded = retriever.embeddedPicture?.takeIf { it.size > 512 }
            if (embedded != null) {
                compressArtworkForMediaSession(embedded)
            } else if (isVideoExt) {
                val frame = retriever.getFrameAtTime(2_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) {
                    val out = ByteArrayOutputStream()
                    frame.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    frame.recycle()
                    compressArtworkForMediaSession(out.toByteArray())
                } else {
                    null
                }
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun fetchUrlArtworkBytes(url: String?): ByteArray? = withContext(Dispatchers.IO) {
        if (url.isNullOrBlank() || !url.startsWith("http")) return@withContext null
        downloadImageBytes(url)?.let { compressArtworkForMediaSession(it) }
    }

    private fun downloadImageBytes(url: String): ByteArray? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 6_000
            readTimeout = 8_000
            setRequestProperty("User-Agent", "YtDw/${BuildConfig.VERSION_NAME}")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
            val raw = conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_REMOTE_COVER_BYTES) return@use null
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            } ?: return@runCatching null
            // Verificar que realmente es una imagen decodificable
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
            if (bounds.outWidth > 0 && bounds.outHeight > 0) raw else null
        } finally {
            runCatching { conn.errorStream?.close() }
            conn.disconnect()
        }
    }.getOrNull()

    private fun sanitizeKey(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9_-]"), "_").take(64)

    companion object {
        private const val MAX_REMOTE_COVER_BYTES = 8 * 1024 * 1024
        private const val MAX_CUSTOM_COVER_INPUT_BYTES = 16 * 1024 * 1024
        private const val MAX_MEDIA_SESSION_ARTWORK_BYTES = 120 * 1024

        /**
         * Reequilibra el peso de la carátula enviada por Binder IPC a MediaSession/SystemUI
         * para evitar picos de memoria y `TransactionTooLargeException`.
         */
        fun compressArtworkForMediaSession(bytes: ByteArray): ByteArray {
            if (bytes.size <= MAX_MEDIA_SESSION_ARTWORK_BYTES) return bytes
            return transcodeBoundedJpeg(bytes, maxEdgePx = 512, quality = 82) ?: bytes
        }

        private fun transcodeBoundedJpeg(raw: ByteArray, maxEdgePx: Int, quality: Int): ByteArray? = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            var sampleSize = 1
            while ((srcW / sampleSize) > maxEdgePx * 2 || (srcH / sampleSize) > maxEdgePx * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = BitmapFactory.decodeByteArray(raw, 0, raw.size, decodeOpts) ?: return null
            val maxDim = maxOf(decoded.width, decoded.height)
            val scaled = if (maxDim > maxEdgePx) {
                val ratio = maxEdgePx.toFloat() / maxDim.toFloat()
                val dstW = (decoded.width * ratio).toInt().coerceAtLeast(1)
                val dstH = (decoded.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, dstW, dstH, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            scaled.recycle()
            out.toByteArray()
        }.getOrNull()
        /**
         * Recorta las franjas negras horizontales (letterbox 4:3 de `hqdefault.jpg`) para que todas
         * las portadas llenen las tarjetas cuadradas de borde a borde sin bandas negras.
         */
        fun trimBlackLetterboxBars(bitmap: Bitmap): Bitmap {
            val w = bitmap.width
            val h = bitmap.height
            if (w < 64 || h < 64) return bitmap
            val maxScan = (h * 0.22f).toInt().coerceAtLeast(1)

            fun isRowNearBlack(y: Int): Boolean {
                val samples = 12
                for (i in 1 until samples) {
                    val x = (w * i) / samples
                    val p = bitmap.getPixel(x, y)
                    val r = AndroidColor.red(p)
                    val g = AndroidColor.green(p)
                    val b = AndroidColor.blue(p)
                    if (r > 22 || g > 22 || b > 22) return false
                }
                return true
            }

            var top = 0
            while (top < maxScan && isRowNearBlack(top)) top++
            var bottom = h - 1
            while (bottom > h - 1 - maxScan && isRowNearBlack(bottom)) bottom--

            val trimmedHeight = bottom - top + 1
            // Solo recortar si efectivamente hay franjas simétricas arriba y abajo (al menos 6% por lado)
            val minBar = (h * 0.06f).toInt()
            if (top >= minBar && (h - 1 - bottom) >= minBar && trimmedHeight >= h / 2) {
                return runCatching {
                    Bitmap.createBitmap(bitmap, 0, top, w, trimmedHeight)
                }.getOrDefault(bitmap)
            }
            return bitmap
        }

        /**
         * Extrae un color de acento vibrante y de alto contraste a partir de una portada.
         * Si la imagen es completamente gris/blanca/negra devuelve null para conservar el tema activo.
         */
        fun extractVibrantAccentColor(bitmap: Bitmap): Color? {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= 0 || h <= 0) return null

            val hsv = FloatArray(3)
            var bestScore = -1f
            var bestHue = 0f
            var bestSat = 0f
            var bestVal = 0f

            val steps = 14
            for (yi in 1 until steps) {
                val y = (h * yi) / steps
                for (xi in 1 until steps) {
                    val x = (w * xi) / steps
                    val pixel = bitmap.getPixel(x, y)
                    AndroidColor.colorToHSV(pixel, hsv)
                    val sat = hsv[1]
                    val value = hsv[2]
                    if (sat < 0.24f || value < 0.18f) continue
                    // Priorizar tonos vivos de brillo medio-alto sin blancos quemados
                    val valWeight = 1f - kotlin.math.abs(value - 0.65f)
                    val score = sat * 1.35f + valWeight * 0.65f
                    if (score > bestScore) {
                        bestScore = score
                        bestHue = hsv[0]
                        bestSat = sat
                        bestVal = value
                    }
                }
            }
            if (bestScore < 0f) return null

            val tunedHsv = floatArrayOf(
                bestHue,
                bestSat.coerceIn(0.55f, 0.88f),
                bestVal.coerceIn(0.68f, 0.94f)
            )
            return Color(AndroidColor.HSVToColor(tunedHsv))
        }
    }
}
