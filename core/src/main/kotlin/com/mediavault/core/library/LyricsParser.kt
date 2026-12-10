package com.mediavault.core.library

data class LrcLine(
    val timestampMs: Long,
    val text: String
)

data class ParsedLyrics(
    val syncedLines: List<LrcLine>,
    val plainText: String
) {
    val isSynced: Boolean get() = syncedLines.isNotEmpty()
    val isBlank: Boolean get() = syncedLines.isEmpty() && plainText.isBlank()
}

/**
 * Parser puro de letras en formato `.lrc` sincronizado o texto plano, con búsqueda binaria O(log N)
 * para resaltar la línea activa sin recargar el reproductor.
 */
object LyricsParser {

    private val timestampRegex = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]")
    private val metadataTagRegex = Regex("^\\[(?:ar|ti|al|by|au|length|offset|re|ve):.*\\]$", RegexOption.IGNORE_CASE)

    fun parse(raw: String?): ParsedLyrics {
        if (raw.isNullOrBlank()) return ParsedLyrics(emptyList(), "")
        val synced = ArrayList<LrcLine>()
        val plainLines = ArrayList<String>()

        for (rawLine in raw.lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                if (plainLines.isNotEmpty() && plainLines.last().isNotEmpty()) {
                    plainLines += ""
                }
                continue
            }
            if (metadataTagRegex.matches(trimmed)) continue

            val matches = timestampRegex.findAll(trimmed).toList()
            if (matches.isEmpty()) {
                plainLines += trimmed
            } else {
                val lyricText = timestampRegex.replace(trimmed, "").trim()
                for (m in matches) {
                    val mins = m.groupValues[1].toLongOrNull() ?: continue
                    val secs = m.groupValues[2].toLongOrNull() ?: continue
                    val fracRaw = m.groupValues[3]
                    val fracMs = when (fracRaw.length) {
                        0 -> 0L
                        1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                        2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                        else -> (fracRaw.take(3).toLongOrNull() ?: 0L)
                    }
                    val tsMs = mins * 60_000L + secs * 1_000L + fracMs
                    synced += LrcLine(timestampMs = tsMs, text = lyricText)
                }
                if (lyricText.isNotEmpty()) {
                    plainLines += lyricText
                }
            }
        }

        val sortedSynced = synced.sortedBy { it.timestampMs }
        val plain = plainLines.joinToString("\n").trim()
        return ParsedLyrics(syncedLines = sortedSynced, plainText = plain)
    }

    /**
     * Devuelve el índice de la línea activa para `positionMs` usando búsqueda binaria O(log N),
     * o `-1` si todavía no comenzó la primera línea.
     */
    fun findActiveLineIndex(lines: List<LrcLine>, positionMs: Long): Int {
        if (lines.isEmpty() || positionMs < lines.first().timestampMs) return -1
        var low = 0
        var high = lines.lastIndex
        var result = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timestampMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    fun buildCacheKey(artist: String?, title: String): String {
        val normTitle = MetadataCleaner.normalizeComparisonKey(title)
        val normArtist = MetadataCleaner.normalizeComparisonKey(artist.orEmpty())
        return if (normArtist.isNotBlank()) "$normArtist::$normTitle" else normTitle
    }

    /**
     * Desplaza todas las marcas de tiempo `[mm:ss.xx]` de una letra `.lrc` en [offsetMs] milisegundos
     * (negativo = la letra aparece antes; positivo = la letra aparece después), acotando a >= 0 ms
     * y preservando intactos los metadatos y texto de cada línea.
     */
    fun shiftLrcTimestamps(rawLrc: String, offsetMs: Long): String {
        if (rawLrc.isBlank() || offsetMs == 0L) return rawLrc
        return rawLrc.lineSequence().joinToString("\n") { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || metadataTagRegex.matches(trimmed)) {
                line
            } else {
                timestampRegex.replace(line) { match ->
                    val mins = match.groupValues[1].toLongOrNull() ?: return@replace match.value
                    val secs = match.groupValues[2].toLongOrNull() ?: return@replace match.value
                    val fracRaw = match.groupValues[3]
                    val fracMs = when (fracRaw.length) {
                        0 -> 0L
                        1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                        2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                        else -> (fracRaw.take(3).toLongOrNull() ?: 0L)
                    }
                    val origMs = mins * 60_000L + secs * 1_000L + fracMs
                    val shiftedMs = (origMs + offsetMs).coerceAtLeast(0L)
                    formatLrcTimestamp(shiftedMs)
                }
            }
        }
    }

    fun formatLrcTimestamp(timestampMs: Long): String {
        val safeMs = timestampMs.coerceAtLeast(0L)
        val totalCentis = (safeMs + 5L) / 10L
        val centis = totalCentis % 100L
        val totalSecs = totalCentis / 100L
        val secs = totalSecs % 60L
        val mins = totalSecs / 60L
        return "[%02d:%02d.%02d]".format(java.util.Locale.US, mins, secs, centis)
    }
}
