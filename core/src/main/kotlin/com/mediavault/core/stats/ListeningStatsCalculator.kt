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

    /**
     * Umbral mínimo de reproducción continua para considerar una escucha real:
     * 30 s estándar, o la mitad de la duración en pistas cortas (5–60 s).
     */
    fun realListenThresholdMs(durationMs: Long): Long = when {
        durationMs in 5_000L..60_000L -> (durationMs / 2L).coerceAtLeast(2_500L)
        else -> 30_000L
    }

    /**
     * Determina si una reproducción cuenta como escucha real (evitando inflar el historial al saltar
     * canciones en pocos segundos): mínimo 30 s escuchados o >= 50 % en pistas cortas (5–60 s).
     */
    fun qualifiesAsRealListen(listenedMs: Long, durationMs: Long): Boolean {
        return listenedMs >= realListenThresholdMs(durationMs)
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
        topLimit: Int = 10
    ): ListeningStatsSummary {
        val cutoff = windowStartMillis(window, nowMillis, zoneId)
        val filtered = if (cutoff <= 0L) events else events.filter { it.playedAtMillis >= cutoff }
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

            val tAcc = byTrack.getOrPut(ev.trackKey) {
                MutableTrackAcc(
                    trackKey = ev.trackKey,
                    title = ev.title.ifBlank { "Sin título" },
                    artist = ev.artist.trim()
                )
            }
            tAcc.plays++
            tAcc.ms += dur
            if (tAcc.artist.isBlank() && ev.artist.isNotBlank()) {
                tAcc.artist = ev.artist.trim()
            }

            val cleanArtist = ev.artist.trim()
            if (cleanArtist.isNotBlank() && !cleanArtist.equals("Desconocido", ignoreCase = true)) {
                val aKey = normalizeToken(cleanArtist).ifEmpty { cleanArtist.lowercase() }
                val aAcc = byArtist.getOrPut(aKey) { MutableArtistAcc(cleanArtist) }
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
