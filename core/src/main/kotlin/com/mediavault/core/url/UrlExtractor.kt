package com.mediavault.core.url

import java.net.URI

/**
 * Extrae URLs http/https validas de texto libre (portapapeles, Share Sheet o lotes),
 * preservando orden de aparicion y eliminando duplicados en O(N).
 */
object UrlExtractor {

    private val RAW_URL_REGEX = Regex("""https?://[^\s,;"'<>]+""", RegexOption.IGNORE_CASE)
    private const val TRAILING_NOISE = ").,;]}'\""

    fun extract(rawText: String?): List<String> {
        if (rawText.isNullOrBlank()) return emptyList()

        val seen = LinkedHashSet<String>()
        for (match in RAW_URL_REGEX.findAll(rawText)) {
            val cleaned = trimTrailingNoise(match.value)
            if (isValidHttpUrl(cleaned)) {
                seen.add(cleaned)
            }
        }
        return seen.toList()
    }

    private fun trimTrailingNoise(candidate: String): String {
        var end = candidate.length
        while (end > 0 && candidate[end - 1] in TRAILING_NOISE) {
            end--
        }
        return candidate.substring(0, end)
    }

    private fun isValidHttpUrl(url: String): Boolean {
        if (url.isBlank()) return false
        return try {
            val uri = URI(url)
            val scheme = uri.scheme?.lowercase()
            (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }
}
