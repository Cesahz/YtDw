package com.mediavault.core.stats

import java.time.Instant
import java.time.ZoneId

enum class StatsTimeWindow(val label: String) {
    WEEK("7 días"),
    MONTH("30 días"),
    YEAR("Este año"),
    ALL_TIME("De por vida")
}

data class ListeningEventRecord(
    val trackKey: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long = 0L,
    val listenedMs: Long = 0L,
    val isVideo: Boolean = false,
    val playedAtMillis: Long = 0L
)

data class RankedTrackStat(
    val trackKey: String,
    val title: String,
    val artist: String,
    val playCount: Int,
    val totalListenedMs: Long
)

data class RankedArtistStat(
    val artist: String,
    val playCount: Int,
    val totalListenedMs: Long
)

data class YearlyListenStat(
    val year: Int,
    val playCount: Int,
    val totalListenedMs: Long
)

data class ListeningStatsSummary(
    val window: StatsTimeWindow,
    val totalPlays: Int = 0,
    val totalListenedMs: Long = 0L,
    val uniqueTracks: Int = 0,
    val uniqueArtists: Int = 0,
    val audioPlays: Int = 0,
    val videoPlays: Int = 0,
    val topTracks: List<RankedTrackStat> = emptyList(),
    val topArtists: List<RankedArtistStat> = emptyList(),
    val yearlyBreakdown: List<YearlyListenStat> = emptyList()
)

/**
 * Motor analítico puro para estadísticas personales de escucha de por vida.
 * Opera sobre registros ligeros [ListeningEventRecord] sin depender de Android ni servicios externos.
 */
object ListeningStatsCalculator {

    private val NON_ALNUM = Regex("[^\\p{L}\\p{Nd}]+")
    private val CLIP_RANGE_SUFFIX = Regex("""\(\d{2}-\d{2}-\d{2}-\d{2}\)\s*$""")
    private val SUBTITLE_BULLET_DURATION = Regex("""•\s*\d+:\d{2}""")

    const val MIN_SONG_DURATION_MS = 25_000L
    const val MIN_QUALIFYING_LISTEN_MS = 20_000L

    private val NON_ARTIST_LABELS = setOf(
        "clips",
        "general",
        "bóveda",
        "boveda",
        "descargas",
        "downloads",
        "audio",
        "video",
        "videos",
        "music",
        "música",
        "musica",
        "sin artista",
        "desconocido",
        "artista desconocido",
        "unknown",
        "archivo externo"
    )

    /**
     * Umbral mínimo de reproducción continua para considerar una escucha musical real:
     * - Pistas menores a 25 s (clips/memes/efectos) no califican.
     * - Pistas de 25–60 s requieren al menos el 70 % (mínimo 20 s).
     * - Pistas de 60 s o más (o duración desconocida) requieren al menos 30 s.
     */
    fun realListenThresholdMs(durationMs: Long): Long = when {
        durationMs in 1L until MIN_SONG_DURATION_MS -> Long.MAX_VALUE
        durationMs in MIN_SONG_DURATION_MS..60_000L ->
            ((durationMs * 70L) / 100L).coerceAtLeast(MIN_QUALIFYING_LISTEN_MS)
        else -> 30_000L
    }

    /**
     * Determina si una reproducción cuenta como escucha real de música (evitando inflar el historial
     * al saltar canciones rápido o ver clips cortos/memes).
     */
    fun qualifiesAsRealListen(listenedMs: Long, durationMs: Long): Boolean {
        if (durationMs in 1L until MIN_SONG_DURATION_MS) return false
        return listenedMs >= realListenThresholdMs(durationMs)
    }

    fun isClipLikeTitle(title: String): Boolean =
        CLIP_RANGE_SUFFIX.containsMatchIn(title.trim())

    fun isValidArtistLabel(
        raw: String,
        excludedFolderNamesLower: Set<String> = emptySet()
    ): Boolean {
        val clean = raw.trim()
        if (clean.isBlank()) return false
        val lower = clean.lowercase()
        if (lower in NON_ARTIST_LABELS) return false
        if (lower in excludedFolderNamesLower) return false
        if (SUBTITLE_BULLET_DURATION.containsMatchIn(clean)) return false
        if (lower.contains("sin guardar en bóveda") || lower.contains("archivo externo")) return false
        return true
    }

    /**
     * Filtra eventos históricos y nuevos para conservar únicamente escuchas reales de música,
     * excluyendo videos, clips recortados y fragmentos cortos menores a 25 s.
     */
    fun isMusicListenEvent(ev: ListeningEventRecord): Boolean {
        if (ev.isVideo) return false
        if (ev.durationMs in 1L until MIN_SONG_DURATION_MS) return false
        if (ev.listenedMs < MIN_QUALIFYING_LISTEN_MS) return false
        if (isClipLikeTitle(ev.title)) return false
        if (ev.artist.trim().equals("Clips", ignoreCase = true)) return false
        return true
    }

    /**
     * Construye una clave estable independiente de la ruta en disco para que mover archivos
     * entre carpetas o cambiar de teléfono no fragmente el historial de una misma canción.
     */
    fun buildTrackKey(
        title: String,
        artist: String? = null,
        videoId: String? = null,
        fallbackPath: String? = null
    ): String {
        val normTitle = normalizeToken(title)
        val normArtist = normalizeToken(artist.orEmpty())
        if (normTitle.isNotEmpty() && normArtist.isNotEmpty()) {
            return "$normArtist::$normTitle"
        }
        if (normTitle.isNotEmpty()) {
            return "t::$normTitle"
        }
        val vid = videoId?.trim().orEmpty()
        if (vid.isNotEmpty()) return "vid::$vid"
        return "p::${fallbackPath.orEmpty().trim().lowercase()}"
    }

    fun windowStartMillis(
        window: StatsTimeWindow,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long = when (window) {
        StatsTimeWindow.WEEK -> nowMillis - 7L * 24L * 60L * 60L * 1000L
        StatsTimeWindow.MONTH -> nowMillis - 30L * 24L * 60L * 60L * 1000L
        StatsTimeWindow.YEAR -> {
            val currentYear = Instant.ofEpochMilli(nowMillis).atZone(zoneId).year
            Instant.ofEpochMilli(nowMillis).atZone(zoneId)
                .withYear(currentYear).withDayOfYear(1)
                .withHour(0).withMinute(0).withSecond(0).withNano(0)
                .toInstant().toEpochMilli()
        }
        StatsTimeWindow.ALL_TIME -> 0L
    }

    fun compute(
        events: List<ListeningEventRecord>,
        window: StatsTimeWindow,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        topLimit: Int = 10,
        excludedFolderNames: Set<String> = emptySet()
    ): ListeningStatsSummary {
        val cutoff = windowStartMillis(window, nowMillis, zoneId)
        val excludedLower = excludedFolderNames.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        val filtered = events.filter { ev ->
            (cutoff <= 0L || ev.playedAtMillis >= cutoff) && isMusicListenEvent(ev)
        }
        if (filtered.isEmpty()) return ListeningStatsSummary(window = window)

        var totalMs = 0L
        var audioPlays = 0
        var videoPlays = 0
        val byTrack = LinkedHashMap<String, MutableTrackAcc>()
        val byArtist = LinkedHashMap<String, MutableArtistAcc>()
        val byYear = LinkedHashMap<Int, MutableYearAcc>()

        for (ev in filtered) {
            val dur = ev.listenedMs.coerceAtLeast(0L)
            totalMs += dur
            if (ev.isVideo) videoPlays++ else audioPlays++

            val validArtist = ev.artist.trim().takeIf { isValidArtistLabel(it, excludedLower) }.orEmpty()

            val tAcc = byTrack.getOrPut(ev.trackKey) {
                MutableTrackAcc(
                    trackKey = ev.trackKey,
                    title = ev.title.ifBlank { "Sin título" },
                    artist = validArtist
                )
            }
            tAcc.plays++
            tAcc.ms += dur
            if (tAcc.artist.isBlank() && validArtist.isNotBlank()) {
                tAcc.artist = validArtist
            }

            if (validArtist.isNotBlank()) {
                val aKey = normalizeToken(validArtist).ifEmpty { validArtist.lowercase() }
                val aAcc = byArtist.getOrPut(aKey) { MutableArtistAcc(validArtist) }
                aAcc.plays++
                aAcc.ms += dur
            }

            if (ev.playedAtMillis > 0L) {
                val year = Instant.ofEpochMilli(ev.playedAtMillis).atZone(zoneId).year
                val yAcc = byYear.getOrPut(year) { MutableYearAcc(year) }
                yAcc.plays++
                yAcc.ms += dur
            }
        }

        val topTracks = byTrack.values
            .sortedWith(compareByDescending<MutableTrackAcc> { it.plays }.thenByDescending { it.ms })
            .take(topLimit)
            .map { RankedTrackStat(it.trackKey, it.title, it.artist, it.plays, it.ms) }

        val topArtists = byArtist.values
            .sortedWith(compareByDescending<MutableArtistAcc> { it.plays }.thenByDescending { it.ms })
            .take(topLimit)
            .map { RankedArtistStat(it.displayName, it.plays, it.ms) }

        val yearly = byYear.values
            .sortedByDescending { it.year }
            .map { YearlyListenStat(it.year, it.plays, it.ms) }

        return ListeningStatsSummary(
            window = window,
            totalPlays = filtered.size,
            totalListenedMs = totalMs,
            uniqueTracks = byTrack.size,
            uniqueArtists = byArtist.size,
            audioPlays = audioPlays,
            videoPlays = videoPlays,
            topTracks = topTracks,
            topArtists = topArtists,
            yearlyBreakdown = yearly
        )
    }

    private fun normalizeToken(raw: String): String =
        NON_ALNUM.replace(raw.lowercase().trim(), " ").trim().replace(" ", "_")

    private class MutableTrackAcc(
        val trackKey: String,
        var title: String,
        var artist: String,
        var plays: Int = 0,
        var ms: Long = 0L
    )

    private class MutableArtistAcc(
        val displayName: String,
        var plays: Int = 0,
        var ms: Long = 0L
    )

    private class MutableYearAcc(
        val year: Int,
        var plays: Int = 0,
        var ms: Long = 0L
    )
}
