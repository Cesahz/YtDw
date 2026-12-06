package com.mediavault.app.data

import com.mediavault.app.BuildConfig
import com.mediavault.core.library.LyricsParser
import com.mediavault.core.library.MetadataCleaner
import com.mediavault.core.library.ParsedLyrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

data class LoadedLyrics(
    val cacheKey: String,
    val parsed: ParsedLyrics,
    val rawText: String,
    val sourceLabel: String
)

/**
 * Repositorio de letras inmersivas offline-first:
 * 1. Lee archivos `.lrc` locales junto al archivo de audio.
 * 2. Consulta la tabla `lyrics_cache` en Room.
 * 3. Opcionalmente consulta LRCLIB (API pública abierta, sin cuentas ni rastreo) y cachea el resultado.
 * 4. Permite guardar o editar letras manualmente en local.
 */
class LyricsRepository(
    private val dao: LyricsCacheDao
) {

    suspend fun loadLyrics(
        filePath: String?,
        title: String,
        artist: String?,
        durationMs: Long = 0L,
        allowOnlineLookup: Boolean = true,
        forceRefresh: Boolean = false
    ): LoadedLyrics? = withContext(Dispatchers.IO) {
        val cleaned = MetadataCleaner.clean(
            rawFileName = title,
            embeddedTitle = title,
            embeddedArtist = artist
        )
        val effectiveTitle = cleaned.cleanTitle.ifBlank { title.trim() }
        val effectiveArtist = cleaned.artist ?: artist?.trim()?.takeIf { it.isNotBlank() }
        val cacheKey = LyricsParser.buildCacheKey(effectiveArtist, effectiveTitle)

        // 1. Archivo .lrc local junto al audio
        if (!filePath.isNullOrBlank()) {
            val localLrc = findSiblingLrcFile(filePath)
            if (localLrc != null) {
                val raw = runCatching { localLrc.readText(Charsets.UTF_8) }.getOrNull()
                if (!raw.isNullOrBlank()) {
                    val parsed = LyricsParser.parse(raw)
                    if (!parsed.isBlank) {
                        runCatching {
                            dao.upsert(
                                LyricsCacheEntity(
                                    cacheKey = cacheKey,
                                    filePath = filePath,
                                    plainLyrics = parsed.plainText,
                                    syncedLrc = if (parsed.isSynced) raw else "",
                                    source = LyricsCacheEntity.SOURCE_LOCAL_LRC,
                                    updatedAtMillis = System.currentTimeMillis()
                                )
                            )
                        }
                        return@withContext LoadedLyrics(
                            cacheKey = cacheKey,
                            parsed = parsed,
                            rawText = raw,
                            sourceLabel = "Archivo .lrc local"
                        )
                    }
                }
            }
        }

        // 2. Caché Room local (por ruta o por clave normalizada artista::título)
        if (!forceRefresh) {
            val cached = runCatching {
                filePath?.let { dao.getByFilePath(it) } ?: dao.getByKey(cacheKey)
            }.getOrNull()
            if (cached != null) {
                val raw = cached.syncedLrc.ifBlank { cached.plainLyrics }
                val parsed = LyricsParser.parse(raw)
                if (!parsed.isBlank) {
                    return@withContext LoadedLyrics(
                        cacheKey = cached.cacheKey,
                        parsed = parsed,
                        rawText = raw,
                        sourceLabel = sourceLabelFor(cached.source)
                    )
                }
            }
        }

        // 3. Consulta online opcional bajo demanda (LRCLIB público sin API key)
        if (!allowOnlineLookup || effectiveTitle.length < 2) return@withContext null
        val fetched = fetchFromLrclib(
            title = effectiveTitle,
            artist = effectiveArtist,
            durationSec = (durationMs / 1000L).toInt().takeIf { it > 0 }
        ) ?: return@withContext null

        val raw = fetched.syncedLrc.ifBlank { fetched.plainLyrics }
        val parsed = LyricsParser.parse(raw)
        if (parsed.isBlank) return@withContext null

        runCatching {
            dao.upsert(
                LyricsCacheEntity(
                    cacheKey = cacheKey,
                    filePath = filePath,
                    plainLyrics = parsed.plainText,
                    syncedLrc = if (parsed.isSynced) fetched.syncedLrc else "",
                    source = LyricsCacheEntity.SOURCE_ONLINE_LRCLIB,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
        LoadedLyrics(
            cacheKey = cacheKey,
            parsed = parsed,
            rawText = raw,
            sourceLabel = sourceLabelFor(LyricsCacheEntity.SOURCE_ONLINE_LRCLIB)
        )
    }

    suspend fun saveManualLyrics(
        filePath: String?,
        title: String,
        artist: String?,
        rawLyrics: String
    ): LoadedLyrics? = withContext(Dispatchers.IO) {
        val cleaned = MetadataCleaner.clean(
            rawFileName = title,
            embeddedTitle = title,
            embeddedArtist = artist
        )
        val cacheKey = LyricsParser.buildCacheKey(cleaned.artist ?: artist, cleaned.cleanTitle.ifBlank { title })
        val trimmed = rawLyrics.trim()
        if (trimmed.isEmpty()) {
            runCatching { dao.deleteByKey(cacheKey) }
            return@withContext null
        }
        val parsed = LyricsParser.parse(trimmed)
        runCatching {
            dao.upsert(
                LyricsCacheEntity(
                    cacheKey = cacheKey,
                    filePath = filePath,
                    plainLyrics = parsed.plainText,
                    syncedLrc = if (parsed.isSynced) trimmed else "",
                    source = LyricsCacheEntity.SOURCE_MANUAL,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
        LoadedLyrics(
            cacheKey = cacheKey,
            parsed = parsed,
            rawText = trimmed,
            sourceLabel = sourceLabelFor(LyricsCacheEntity.SOURCE_MANUAL)
        )
    }

    private fun findSiblingLrcFile(audioPath: String): File? {
        val audioFile = File(audioPath)
        val parent = audioFile.parentFile ?: return null
        val base = audioFile.nameWithoutExtension
        val candidate = File(parent, "$base.lrc")
        return candidate.takeIf { it.isFile && it.canRead() }
    }

    private data class RemoteLyricsPayload(
        val syncedLrc: String,
        val plainLyrics: String
    )

    private fun fetchFromLrclib(
        title: String,
        artist: String?,
        durationSec: Int?
    ): RemoteLyricsPayload? {
        // Primero intento exacto /api/get cuando hay artista y título
        if (!artist.isNullOrBlank()) {
            val params = buildString {
                append("track_name=").append(URLEncoder.encode(title, "UTF-8"))
                append("&artist_name=").append(URLEncoder.encode(artist, "UTF-8"))
                if (durationSec != null && durationSec > 0) {
                    append("&duration=").append(durationSec)
                }
            }
            val exactBody = httpGet("https://lrclib.net/api/get?$params")
            if (!exactBody.isNullOrBlank()) {
                parseLrclibObject(exactBody)?.let { return it }
            }
        }

        // Respaldo con /api/search puntuando título, artista y duración (±8 s)
        val query = if (!artist.isNullOrBlank()) "$artist $title" else title
        val searchUrl = "https://lrclib.net/api/search?q=${URLEncoder.encode(query, "UTF-8")}"
        val searchBody = httpGet(searchUrl) ?: return null
        return runCatching {
            val array = JSONArray(searchBody)
            var bestScore = Int.MIN_VALUE
            var bestPayload: RemoteLyricsPayload? = null
            for (i in 0 until array.length().coerceAtMost(8)) {
                val obj = array.optJSONObject(i) ?: continue
                val synced = obj.optString("syncedLyrics", "").trim()
                val plain = obj.optString("plainLyrics", "").trim()
                if (synced.isBlank() && plain.isBlank()) continue
                val score = scoreLrclibCandidate(
                    obj = obj,
                    targetTitle = title,
                    targetArtist = artist,
                    durationSec = durationSec
                )
                if (score > bestScore) {
                    bestScore = score
                    bestPayload = RemoteLyricsPayload(syncedLrc = synced, plainLyrics = plain)
                }
            }
            if (bestScore >= 15) bestPayload else null
        }.getOrNull()
    }

    private fun scoreLrclibCandidate(
        obj: JSONObject,
        targetTitle: String,
        targetArtist: String?,
        durationSec: Int?
    ): Int {
        val candTitleRaw = obj.optString("trackName", "").ifBlank { obj.optString("name", "") }
        val candTitle = MetadataCleaner.normalizeComparisonKey(candTitleRaw)
        val candArtist = MetadataCleaner.normalizeComparisonKey(obj.optString("artistName", ""))
        val srcTitle = MetadataCleaner.normalizeComparisonKey(targetTitle)
        val srcArtist = targetArtist?.let { MetadataCleaner.normalizeComparisonKey(it) }.orEmpty()

        var score = 0
        if (srcTitle.isNotBlank()) {
            if (candTitle == srcTitle) {
                score += 45
            } else {
                val tokens = srcTitle.split(' ').filter { it.length >= 2 }
                if (tokens.isNotEmpty()) {
                    val hits = tokens.count { it in candTitle }
                    score += ((hits.toDouble() / tokens.size.toDouble()) * 35.0).toInt()
                }
            }
        }
        if (srcArtist.isNotBlank()) {
            val artistTokens = srcArtist.split(' ').filter { it.length >= 2 }
            if (candArtist == srcArtist || candArtist.contains(srcArtist)) {
                score += 30
            } else if (artistTokens.isNotEmpty() && artistTokens.any { it in candArtist }) {
                score += 12
            } else if (candArtist.isNotBlank()) {
                score -= 20
            }
        }
        val candDur = obj.optDouble("duration", -1.0)
        if (durationSec != null && durationSec > 0 && candDur > 0.0) {
            val diff = abs(candDur - durationSec.toDouble())
            when {
                diff <= 8.0 -> score += 25
                diff <= 20.0 -> score += 8
                else -> score -= 35
            }
        }
        if (obj.optString("syncedLyrics", "").isNotBlank()) {
            score += 10
        }
        return score
    }

    private fun parseLrclibObject(json: String): RemoteLyricsPayload? = runCatching {
        val obj = JSONObject(json)
        val synced = obj.optString("syncedLyrics", "").trim()
        val plain = obj.optString("plainLyrics", "").trim()
        if (synced.isBlank() && plain.isBlank()) null
        else RemoteLyricsPayload(syncedLrc = synced, plainLyrics = plain)
    }.getOrNull()

    private fun httpGet(urlStr: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
                setRequestProperty("User-Agent", "YtDw/${BuildConfig.VERSION_NAME} (https://github.com/Cesahz/YtDw)")
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                runCatching { conn.errorStream?.close() }
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { conn?.errorStream?.close() }
            conn?.disconnect()
        }
    }

    private fun sourceLabelFor(source: String): String = when (source) {
        LyricsCacheEntity.SOURCE_LOCAL_LRC -> "Archivo .lrc local"
        LyricsCacheEntity.SOURCE_MANUAL -> "Letra guardada"
        LyricsCacheEntity.SOURCE_ONLINE_LRCLIB -> "Caché sincronizada"
        else -> "Caché local"
    }
}
