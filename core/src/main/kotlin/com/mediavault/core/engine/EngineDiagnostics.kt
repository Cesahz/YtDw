package com.mediavault.core.engine

import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class EngineErrorKind {
    DRM,
    INSTAGRAM_AUTH,
    NETWORK,
    YOUTUBE_RATE_LIMIT,
    YOUTUBE_BOT_OR_403,
    GENERIC
}

/**
 * Utilidades puras para analizar mensajes de error de yt-dlp y antigüedad de versión.
 */
object EngineDiagnostics {

    private val VERSION_DATE_REGEX = Regex("""(\d{4})\.(\d{2})\.(\d{2})""")

    fun classifyError(rawError: String?): EngineErrorKind {
        if (rawError.isNullOrBlank()) return EngineErrorKind.GENERIC
        val lower = rawError.lowercase()
        return when {
            lower.contains("known to use drm protection") || lower.contains("[drm]") ->
                EngineErrorKind.DRM
            lower.contains("instagram") && (
                lower.contains("redirected to the login page") ||
                    lower.contains("accounts/login") ||
                    lower.contains("instagram api is not granting access") ||
                    lower.contains("rate-limit for accessing posts anonymously")
                ) ->
                EngineErrorKind.INSTAGRAM_AUTH
            isTransientNetworkError(rawError) ->
                EngineErrorKind.NETWORK
            lower.contains("http error 429") || lower.contains("too many requests") ->
                EngineErrorKind.YOUTUBE_RATE_LIMIT
            isYouTubeBotOrRateLimitError(rawError) ->
                EngineErrorKind.YOUTUBE_BOT_OR_403
            else -> EngineErrorKind.GENERIC
        }
    }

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
            lower.contains("http error 403") || lower.contains("403: forbidden") ||
                lower.contains("sabr") || lower.contains("po token") ||
                lower.contains("requested format is not available") ||
                lower.contains("challenge solving failed") || lower.contains("nsig") ->
                "YouTube bloqueó temporalmente este formato (HTTP 403/PO Token). Actualiza yt-dlp o reintenta en unos segundos."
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
            lower.contains("network is unreachable")
    }

    /**
     * Detecta bloqueos temporales de YouTube (HTTP 429, HTTP 403, SABR, PO Token, desafío JS
     * o verificación anti-bot) para activar reintento automático con clientes alternativos.
     */
    fun isYouTubeBotOrRateLimitError(rawError: String?): Boolean {
        if (rawError.isNullOrBlank()) return false
        if (isTransientNetworkError(rawError)) return false
        val lower = rawError.lowercase()
        return lower.contains("sign in to confirm") ||
            lower.contains("not a bot") ||
            lower.contains("http error 429") ||
            lower.contains("too many requests") ||
            lower.contains("unable to download webpage") ||
            lower.contains("http error 403") ||
            lower.contains("403: forbidden") ||
            lower.contains("sabr") ||
            lower.contains("missing a url") ||
            lower.contains("only images are available") ||
            lower.contains("po token") ||
            lower.contains("gvs po token") ||
            lower.contains("requested format is not available") ||
            lower.contains("nsig") ||
            lower.contains("signature extraction failed") ||
            lower.contains("challenge solving failed") ||
            lower.contains("failed to load player for js challenge")
    }

    /**
     * Indica si una versión de yt-dlp (formato YYYY.MM.DD) tiene más de [maxAgeDays] días
     * o si no contiene una fecha verificable (p. ej. "Integrada" / "Bundled").
     */
    fun isVersionOutdated(
        versionRaw: String?,
        referenceDate: LocalDate = LocalDate.now(),
        maxAgeDays: Long = 45L
    ): Boolean {
        if (versionRaw.isNullOrBlank()) return true
        val match = VERSION_DATE_REGEX.find(versionRaw) ?: return true
        val year = match.groupValues[1].toIntOrNull() ?: return true
        val month = match.groupValues[2].toIntOrNull() ?: return true
        val day = match.groupValues[3].toIntOrNull() ?: return true
        val releaseDate = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: return true
        return ChronoUnit.DAYS.between(releaseDate, referenceDate) > maxAgeDays
    }
}
