package com.mediavault.core.model

/**
 * Rango temporal inmutable para recortar un clip de audio o video (en línea o en Bóveda).
 */
data class ClipRange(
    val startSeconds: Long,
    val endSeconds: Long,
    val exactCut: Boolean = false,
    val customTitle: String? = null
) {
    init {
        require(startSeconds >= 0L) { "startSeconds debe ser >= 0" }
        require(endSeconds > startSeconds) { "endSeconds ($endSeconds) debe ser mayor a startSeconds ($startSeconds)" }
    }

    val durationSeconds: Long get() = endSeconds - startSeconds

    /**
     * Formato oficial de `yt-dlp --download-sections`: `*HH:MM:SS-HH:MM:SS`.
     */
    fun formatDownloadSection(): String =
        "*${formatTimestamp(startSeconds)}-${formatTimestamp(endSeconds)}"

    companion object {
        fun formatTimestamp(totalSeconds: Long): String {
            val s = totalSeconds.coerceAtLeast(0L)
            val hrs = s / 3600L
            val mins = (s % 3600L) / 60L
            val secs = s % 60L
            return "%02d:%02d:%02d".format(hrs, mins, secs)
        }

        fun formatShortTimestamp(totalSeconds: Long): String {
            val s = totalSeconds.coerceAtLeast(0L)
            val hrs = s / 3600L
            val mins = (s % 3600L) / 60L
            val secs = s % 60L
            return if (hrs > 0L) "%02d:%02d:%02d".format(hrs, mins, secs)
            else "%02d:%02d".format(mins, secs)
        }

        /**
         * Parsea `ss`, `mm:ss` o `hh:mm:ss` a segundos totales.
         */
        fun parseTimestamp(raw: String): Long? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val parts = trimmed.split(':')
            return when (parts.size) {
                1 -> parts[0].toLongOrNull()?.takeIf { it >= 0L }
                2 -> {
                    val m = parts[0].toLongOrNull() ?: return null
                    val s = parts[1].toLongOrNull() ?: return null
                    if (m < 0L || s !in 0L..59L) null else m * 60L + s
                }
                3 -> {
                    val h = parts[0].toLongOrNull() ?: return null
                    val m = parts[1].toLongOrNull() ?: return null
                    val s = parts[2].toLongOrNull() ?: return null
                    if (h < 0L || m !in 0L..59L || s !in 0L..59L) null else h * 3600L + m * 60L + s
                }
                else -> null
            }
        }
    }
}
