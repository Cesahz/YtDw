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

data class LyricsCandidate(
    val id: Long,
    val trackName: String,
    val artistName: String,
    val albumName: String = "",
    val durationSec: Int = 0,
    val syncedLrc: String = "",
    val plainLyrics: String = ""
) {
    val isSynced: Boolean get() = syncedLrc.isNotBlank()
}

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
            if (!filePath.isNullOrBlank()) {
                runCatching { dao.deleteByFilePath(filePath) }
            }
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

    suspend fun hasLocalOrCachedLyrics(
        filePath: String?,
        title: String,
        artist: String?
    ): Boolean = withContext(Dispatchers.IO) {
        if (!filePath.isNullOrBlank() && findSiblingLrcFile(filePath) != null) return@withContext true
        val cleaned = MetadataCleaner.clean(
            rawFileName = title,
            embeddedTitle = title,
            embeddedArtist = artist
        )
        val effectiveTitle = cleaned.cleanTitle.ifBlank { title.trim() }
        val effectiveArtist = cleaned.artist ?: artist?.trim()?.takeIf { it.isNotBlank() }
        val cacheKey = LyricsParser.buildCacheKey(effectiveArtist, effectiveTitle)
        val cached = runCatching {
            filePath?.let { dao.getByFilePath(it) } ?: dao.getByKey(cacheKey)
        }.getOrNull()
        cached != null && (cached.syncedLrc.isNotBlank() || cached.plainLyrics.isNotBlank())
    }

    suspend fun searchCandidates(
        title: String,
        artist: String?,
        durationMs: Long = 0L
    ): List<LyricsCandidate> = withContext(Dispatchers.IO) {
        val cleaned = MetadataCleaner.clean(
            rawFileName = title,
            embeddedTitle = title,
            embeddedArtist = artist
        )
        val effectiveTitle = cleaned.cleanTitle.ifBlank { title.trim() }
        val effectiveArtist = cleaned.artist ?: artist?.trim()?.takeIf { it.isNotBlank() }
        if (effectiveTitle.length < 2) return@withContext emptyList()
        val durationSec = (durationMs / 1000L).toInt().takeIf { it > 0 }

        val queries = buildList {
            if (!effectiveArtist.isNullOrBlank()) add("$effectiveArtist $effectiveTitle")
            add(effectiveTitle)
        }.distinct()

        val collected = LinkedHashMap<Long, Pair<Int, LyricsCandidate>>()
        for (q in queries) {
            val searchUrl = "https://lrclib.net/api/search?q=${URLEncoder.encode(q, "UTF-8")}"
            val body = httpGet(searchUrl) ?: continue
            runCatching {
                val array = JSONArray(body)
                for (i in 0 until array.length().coerceAtMost(10)) {
                    val obj = array.optJSONObject(i) ?: continue
                    val synced = obj.optString("syncedLyrics", "").trim()
                    val plain = obj.optString("plainLyrics", "").trim()
                    if (synced.isBlank() && plain.isBlank()) continue
                    val id = obj.optLong("id", i.toLong() + 1L)
                    val cand = LyricsCandidate(
                        id = id,
                        trackName = obj.optString("trackName", "").ifBlank { obj.optString("name", effectiveTitle) }.trim(),
                        artistName = obj.optString("artistName", "").trim(),
                        albumName = obj.optString("albumName", "").trim(),
                        durationSec = obj.optDouble("duration", 0.0).toInt().coerceAtLeast(0),
                        syncedLrc = synced,
                        plainLyrics = plain
                    )
                    val score = scoreLrclibCandidate(
                        obj = obj,
                        targetTitle = effectiveTitle,
                        targetArtist = effectiveArtist,
                        durationSec = durationSec,
                        strictAutoMatch = false
                    )
                    val existing = collected[id]
                    if (existing == null || score > existing.first) {
                        collected[id] = score to cand
                    }
                }
            }
            if (collected.size >= 6) break
        }
        collected.values
            .sortedByDescending { it.first }
            .map { it.second }
            .take(8)
    }

    suspend fun saveSelectedCandidate(
        filePath: String?,
        title: String,
        artist: String?,
        candidate: LyricsCandidate
    ): LoadedLyrics? = withContext(Dispatchers.IO) {
        val raw = candidate.syncedLrc.ifBlank { candidate.plainLyrics }
        val parsed = LyricsParser.parse(raw)
        if (parsed.isBlank) return@withContext null
        val cleaned = MetadataCleaner.clean(
            rawFileName = title,
            embeddedTitle = title,
            embeddedArtist = artist
        )
        val effectiveTitle = cleaned.cleanTitle.ifBlank { title.trim() }
        val effectiveArtist = cleaned.artist ?: artist?.trim()?.takeIf { it.isNotBlank() }
        val cacheKey = LyricsParser.buildCacheKey(effectiveArtist, effectiveTitle)
        runCatching {
            dao.upsert(
                LyricsCacheEntity(
                    cacheKey = cacheKey,
                    filePath = filePath,
                    plainLyrics = parsed.plainText,
                    syncedLrc = if (parsed.isSynced) candidate.syncedLrc else "",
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
                parseLrclibObject(exactBody, expectedDurationSec = durationSec)?.let { return it }
            }
        }

        // Respaldo con /api/search puntuando título, artista y duración (±8 s) de forma estricta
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
                    durationSec = durationSec,
                    strictAutoMatch = true
                )
                if (score > bestScore) {
                    bestScore = score
                    bestPayload = RemoteLyricsPayload(syncedLrc = synced, plainLyrics = plain)
                }
            }
            if (bestScore >= 40) bestPayload else null
        }.getOrNull()
    }

    private fun scoreLrclibCandidate(
        obj: JSONObject,
        targetTitle: String,
        targetArtist: String?,
        durationSec: Int?,
        strictAutoMatch: Boolean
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
            val fullArtistMatch = candArtist == srcArtist || candArtist.contains(srcArtist) || srcArtist.contains(candArtist).and(candArtist.length >= 3)
            val partialArtistMatch = artistTokens.isNotEmpty() && artistTokens.any { it in candArtist }
            if (fullArtistMatch) {
                score += 30
            } else if (partialArtistMatch) {
                score += 12
            } else {
                // Evitar devolver letras de otro artista distinto para títulos homónimos
                if (strictAutoMatch) return Int.MIN_VALUE
                score -= 30
            }
        }
        val candDur = obj.optDouble("duration", -1.0)
        val hasDurationCheck = durationSec != null && durationSec > 0 && candDur > 0.0
        if (hasDurationCheck) {
            val diff = abs(candDur - durationSec!!.toDouble())
            when {
                diff <= 8.0 -> score += 25
                diff <= 18.0 -> score += 8
                else -> {
                    if (strictAutoMatch) return Int.MIN_VALUE
                    score -= 35
                }
            }
        } else if (strictAutoMatch && srcArtist.isBlank()) {
            // Sin artista conocido ni duración verificable, no adivinar entre homónimos
            return Int.MIN_VALUE
        }
        if (obj.optString("syncedLyrics", "").isNotBlank()) {
            score += 10
        }
        return score
    }

    private fun parseLrclibObject(json: String, expectedDurationSec: Int? = null): RemoteLyricsPayload? = runCatching {
        val obj = JSONObject(json)
        val candDur = obj.optDouble("duration", -1.0)
        if (expectedDurationSec != null && expectedDurationSec > 0 && candDur > 0.0 && abs(candDur - expectedDurationSec.toDouble()) > 15.0) {
            return@runCatching null
        }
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
