package com.mediavault.app.data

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
        allowOnlineLookup: Boolean = true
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

        // Respaldo con /api/search
        val query = if (!artist.isNullOrBlank()) "$artist $title" else title
        val searchUrl = "https://lrclib.net/api/search?q=${URLEncoder.encode(query, "UTF-8")}"
        val searchBody = httpGet(searchUrl) ?: return null
        return runCatching {
            val array = JSONArray(searchBody)
            var bestPlain: RemoteLyricsPayload? = null
            for (i in 0 until array.length().coerceAtMost(8)) {
                val obj = array.optJSONObject(i) ?: continue
                val synced = obj.optString("syncedLyrics", "").trim()
                val plain = obj.optString("plainLyrics", "").trim()
                if (synced.isNotBlank()) {
                    return@runCatching RemoteLyricsPayload(syncedLrc = synced, plainLyrics = plain)
                }
                if (bestPlain == null && plain.isNotBlank()) {
                    bestPlain = RemoteLyricsPayload(syncedLrc = "", plainLyrics = plain)
                }
            }
            bestPlain
        }.getOrNull()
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
                setRequestProperty("User-Agent", "YtDw/0.3.2 (https://github.com/Cesahz/YtDw)")
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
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
