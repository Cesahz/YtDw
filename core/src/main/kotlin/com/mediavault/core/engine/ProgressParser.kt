package com.mediavault.core.engine

sealed interface ProgressEvent {
    data class Downloading(
        val percent: Float?,
        val speedLabel: String,
        val etaSeconds: Long?,
        val playlistIndex: Int?,
        val playlistTotal: Int?,
        val title: String
    ) : ProgressEvent

    data class PostProcessing(val stage: String) : ProgressEvent
    data object Ignored : ProgressEvent
}

/**
 * Parser de bajo overhead para lineas de stdout de yt-dlp.
 * Evita regex en el hot-path usando prefijos exactos y split acotado.
 */
object ProgressParser {

    private const val PREFIX_PIPE = "${CommandBuilder.PROGRESS_PREFIX}|"

    fun parse(line: String): ProgressEvent {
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

        if (line.startsWith("[Merger]")) {
            return ProgressEvent.PostProcessing("Uniendo video y audio")
        }
        if (line.startsWith("[ExtractAudio]")) {
            return ProgressEvent.PostProcessing("Extrayendo audio")
        }
        if (line.startsWith("[Metadata]")) {
            return ProgressEvent.PostProcessing("Escribiendo metadatos")
        }

        return ProgressEvent.Ignored
    }

    private fun parsePercent(raw: String): Float? {
        val cleaned = raw.trim().removeSuffix("%").trim()
        return cleaned.toFloatOrNull()?.coerceIn(0f, 100f)
    }
}
