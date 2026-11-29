package com.mediavault.core.engine

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Utilidades puras para analizar mensajes de error de yt-dlp y antigüedad de versión.
 */
object EngineDiagnostics {

    private val VERSION_DATE_REGEX = Regex("""(\d{4})\.(\d{2})\.(\d{2})""")

    /**
     * Extrae la línea de error real más relevante omitiendo avisos WARNING de versión
     * para mostrar un resumen claro al usuario sin perder el log completo.
     */
    fun summarizeError(rawError: String?): String {
        if (rawError.isNullOrBlank()) return "Error durante la descarga"

        val lines = rawError
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()

        val errorLine = lines.lastOrNull { it.startsWith("ERROR:", ignoreCase = true) }
        if (errorLine != null) {
            return errorLine.removePrefix("ERROR:").removePrefix("error:").trim()
                .ifBlank { errorLine }
        }

        val nonWarning = lines.firstOrNull { line ->
            !line.startsWith("WARNING:", ignoreCase = true) &&
                !line.startsWith("It is strongly recommended", ignoreCase = true) &&
                !line.startsWith("Run \"yt-dlp", ignoreCase = true)
        }
        return nonWarning ?: lines.first()
    }

    /**
     * Detecta bloqueos temporales de YouTube (HTTP 429 o verificación anti-bot del cliente web)
     * para activar un reintento automático con clientes móviles/VR alternativos sin requerir inicio de sesión.
     */
    fun isYouTubeBotOrRateLimitError(rawError: String?): Boolean {
        if (rawError.isNullOrBlank()) return false
        return rawError.contains("Sign in to confirm", ignoreCase = true) ||
            rawError.contains("not a bot", ignoreCase = true) ||
            rawError.contains("HTTP Error 429", ignoreCase = true) ||
            rawError.contains("Too Many Requests", ignoreCase = true) ||
            rawError.contains("Unable to download webpage", ignoreCase = true)
    }

    /**
     * Indica si una versión de yt-dlp (formato YYYY.MM.DD) tiene más de [maxAgeDays] días.
     */
    fun isVersionOutdated(
        versionRaw: String?,
        referenceDate: LocalDate = LocalDate.now(),
        maxAgeDays: Long = 45L
    ): Boolean {
        if (versionRaw.isNullOrBlank()) return true
        val match = VERSION_DATE_REGEX.find(versionRaw) ?: return false
        val year = match.groupValues[1].toIntOrNull() ?: return false
        val month = match.groupValues[2].toIntOrNull() ?: return false
        val day = match.groupValues[3].toIntOrNull() ?: return false
        val releaseDate = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: return false
        return ChronoUnit.DAYS.between(releaseDate, referenceDate) > maxAgeDays
    }
}
