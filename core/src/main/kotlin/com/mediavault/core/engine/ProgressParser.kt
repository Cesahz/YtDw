package com.mediavault.core.engine

sealed interface ProgressEvent {
    data class Stage(val stage: String) : ProgressEvent

    data class Downloading(
        val percent: Float?,
        val speedLabel: String,
        val etaSeconds: Long?,
        val playlistIndex: Int?,
        val playlistTotal: Int?,
        val title: String,
        val downloadedBytes: Long? = null,
        val totalBytes: Long? = null,
        val isEstimatedTotal: Boolean = false
    ) : ProgressEvent

    data class PostProcessing(val stage: String) : ProgressEvent
    data object Ignored : ProgressEvent
}

/**
 * Parser de bajo overhead para líneas de stdout de yt-dlp.
 * Evita regex en el hot-path usando prefijos exactos y split acotado.
 */
object ProgressParser {

    private const val PREFIX_PIPE = "${CommandBuilder.PROGRESS_PREFIX}|"
    private const val PREFIX_V2 = "${CommandBuilder.PROGRESS_PREFIX}|v2|"

    fun parse(line: String): ProgressEvent {
        if (line.startsWith(PREFIX_V2)) {
            val parts = line.split('|', limit = 12)
            if (parts.size < 12) return ProgressEvent.Ignored

            val status = parts[2].trim()
            if (status != "downloading" && status != "finished") {
                return ProgressEvent.Ignored
            }
            val pct = if (status == "finished") 100f else parsePercent(parts[3])
            val speed = parts[4].trim().takeUnless { it.isEmpty() || it == "NA" || it == "Unknown B/s" } ?: "--"
            val eta = parts[5].trim().toDoubleOrNull()?.toLong()?.coerceAtLeast(0L)
            val downloadedBytes = parsePositiveLong(parts[6])
            val exactTotal = parsePositiveLong(parts[7])
            val estimatedTotal = parsePositiveLong(parts[8])
            val totalBytes = exactTotal ?: estimatedTotal
            val isEstimated = exactTotal == null && estimatedTotal != null
            val idx = parts[9].trim().toIntOrNull()
            val total = parts[10].trim().toIntOrNull()
            val title = parts[11].trim().takeUnless { it == "NA" }.orEmpty()

            return ProgressEvent.Downloading(
                percent = pct,
                speedLabel = speed,
                etaSeconds = eta,
                playlistIndex = idx,
                playlistTotal = total,
                title = title,
                downloadedBytes = downloadedBytes,
                totalBytes = totalBytes,
                isEstimatedTotal = isEstimated
            )
        }

        if (line.startsWith(PREFIX_PIPE)) {
            val parts = line.split('|', limit = 8)
            if (parts.size < 8) return ProgressEvent.Ignored

            val status = parts[1].trim()
            if (status != "downloading" && status != "finished") {
                return ProgressEvent.Ignored
            }
            val pct = if (status == "finished") 100f else parsePercent(parts[2])
            val speed = parts[3].trim().takeUnless { it.isEmpty() || it == "NA" } ?: "--"
            val eta = parts[4].trim().toDoubleOrNull()?.toLong()?.coerceAtLeast(0L)
            val idx = parts[5].trim().toIntOrNull()
            val total = parts[6].trim().toIntOrNull()
            val title = parts[7].trim().takeUnless { it == "NA" }.orEmpty()

            return ProgressEvent.Downloading(
                percent = pct,
                speedLabel = speed,
                etaSeconds = eta,
                playlistIndex = idx,
                playlistTotal = total,
                title = title
            )
        }

        if (line.startsWith("[Merger]") || line.startsWith("[FixupM3u8]")) {
            return ProgressEvent.PostProcessing("Uniendo video y audio...")
        }
        if (line.startsWith("[ExtractAudio]")) {
            return ProgressEvent.PostProcessing("Extrayendo audio...")
        }
        if (line.startsWith("[Metadata]") || line.startsWith("[EmbedThumbnail]")) {
            return ProgressEvent.PostProcessing("Escribiendo metadatos...")
        }

        // Fases reales previas al primer byte para evitar pantalla congelada en 0%
        if (line.contains("Downloading webpage", ignoreCase = true) ||
            line.contains("Downloading API JSON", ignoreCase = true) ||
            line.contains("Downloading tv client", ignoreCase = true) ||
            line.contains("Downloading ios player", ignoreCase = true) ||
            line.contains("Downloading GQL", ignoreCase = true)
        ) {
            return ProgressEvent.Stage("Conectando con el servidor...")
        }
        if (line.contains("Downloading m3u8", ignoreCase = true) ||
            line.contains("Downloading manifest", ignoreCase = true) ||
            line.contains("Downloading player", ignoreCase = true)
        ) {
            return ProgressEvent.Stage("Obteniendo formatos...")
        }
        if (line.startsWith("[info]") && line.contains("Downloading", ignoreCase = true)) {
            return ProgressEvent.Stage("Preparando descarga...")
        }
        if (line.startsWith("[hlsnative]") || line.contains("Total fragments:", ignoreCase = true)) {
            return ProgressEvent.Stage("Preparando fragmentos...")
        }
        if (line.startsWith("[download] Destination:")) {
            return ProgressEvent.Stage("Iniciando transferencia...")
        }

        return ProgressEvent.Ignored
    }

    private fun parsePercent(raw: String): Float? {
        val cleaned = raw.trim().removeSuffix("%").trim()
        return cleaned.toFloatOrNull()?.coerceIn(0f, 100f)
    }

    private fun parsePositiveLong(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed == "NA" || trimmed == "None") return null
        return trimmed.toDoubleOrNull()?.toLong()?.takeIf { it > 0L }
    }
}
