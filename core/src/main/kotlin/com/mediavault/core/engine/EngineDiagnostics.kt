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

        val humanFriendly = mapKnownPlatformError(rawError)
        if (humanFriendly != null) return humanFriendly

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
     * Traduce errores recurrentes de plataformas y red a avisos claros en español.
     */
    fun mapKnownPlatformError(rawError: String?): String? {
        if (rawError.isNullOrBlank()) return null
        val lower = rawError.lowercase()
        return when {
            lower.contains("known to use drm protection") || lower.contains("[drm]") ->
                "Este enlace está protegido con DRM y no se puede descargar."
            lower.contains("instagram") && (
                lower.contains("redirected to the login page") ||
                    lower.contains("accounts/login") ||
                    lower.contains("instagram api is not granting access") ||
                    lower.contains("rate-limit for accessing posts anonymously")
                ) ->
                "Instagram limitó el acceso anónimo o requiere inicio de sesión para esta publicación."
            isTransientNetworkError(rawError) ->
                "Corte temporal de conexión o DNS. Toca Reintentar para continuar."
            lower.contains("http error 429") || lower.contains("too many requests") ->
                "YouTube limitó temporalmente las peticiones (HTTP 429). Espera unos segundos o reduce las descargas simultáneas."
            lower.contains("sign in to confirm") || lower.contains("not a bot") ->
                "YouTube pidió verificación temporal en esta conexión. Espera unos minutos o reintenta desde otra red."
            else -> null
        }
    }

    /**
     * Detecta micro-cortes transitorios de DNS o red en Android para permitir un reintento automático breve.
     */
    fun isTransientNetworkError(rawError: String?): Boolean {
        if (rawError.isNullOrBlank()) return false
        val lower = rawError.lowercase()
        return lower.contains("no address associated with hostname") ||
            lower.contains("errno 7") ||
            lower.contains("read operation timed out") ||
            lower.contains("temporary failure in name resolution") ||
            lower.contains("connection reset by peer") ||
            lower.contains("network is unreachable") ||
            lower.contains("failed to load player for js challenge")
    }

    /**
     * Detecta bloqueos temporales de YouTube (HTTP 429 o verificación anti-bot del cliente web)
     * para activar un reintento automático con clientes alternativos sin requerir inicio de sesión.
     */
    fun isYouTubeBotOrRateLimitError(rawError: String?): Boolean {
        if (rawError.isNullOrBlank()) return false
        if (isTransientNetworkError(rawError)) return false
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
