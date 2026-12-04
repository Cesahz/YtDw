package com.mediavault.core.library

import java.text.Normalizer
import java.util.Locale

data class CleanedMediaMetadata(
    val cleanTitle: String,
    val artist: String?,
    val variantTag: String?,
    val isUnidentified: Boolean,
    val changed: Boolean
)

/**
 * Limpiador no destructivo de títulos, artistas y variantes para la Bóveda y futuras
 * importaciones de playlists (`v0.4.0`). No modifica archivos físicos ni rompe rutas.
 */
object MetadataCleaner {

    private val downloaderPrefixRegex = Regex(
        pattern = "^(?:y2mate(?:\\.com|\\.is|\\.mx)?|yt1s(?:\\.com)?|ssyoutube(?:\\.com)?|savefrom(?:\\.net)?|snapinsta(?:\\.app)?|snaptik(?:\\.app)?|spotidownloader(?:\\.com)?|spotifydown(?:\\.com)?|mp3juices(?:\\.cc)?|x2download(?:\\.com)?|ytmp3(?:\\.cc)?)\\s*[-_|:]\\s*",
        option = RegexOption.IGNORE_CASE
    )

    private val trailingVideoIdBracketRegex = Regex(
        pattern = "\\s*\\[[A-Za-z0-9_-]{11}\\]\\s*$"
    )

    private val noiseBracketedRegex = Regex(
        pattern = "\\s*[(\\[](?:official\\s+(?:music\\s+)?(?:video|audio|lyric\\s*video|visualizer)|music\\s+video|video\\s+oficial|audio\\s+oficial|letra\\s+oficial|lyrics?|lyric\\s+video|con\\s+letra|visualizer|full\\s+(?:song|audio|hd)|hd|hq|4k|8k|1080p|720p|60fps|320\\s*kbps|256\\s*kbps|128\\s*kbps|m/?v|remaster(?:ed)?(?:\\s+\\d{4})?|explicit|clean\\s+version|radio\\s+edit|topic)[)\\]]",
        option = RegexOption.IGNORE_CASE
    )

    private val trailingNoiseWordRegex = Regex(
        pattern = "\\s+(?:official\\s+(?:music\\s+)?(?:video|audio)|video\\s+oficial|audio\\s+oficial|lyric\\s+video|m/?v|4k|1080p|hd|hq)$",
        option = RegexOption.IGNORE_CASE
    )

    private val topicSuffixRegex = Regex(
        pattern = "\\s*[-–—]\\s*topic$",
        option = RegexOption.IGNORE_CASE
    )

    private val rawFilenamePatterns: List<Regex> = listOf(
        Regex("^(?:aud|vid|ptt|img|doc|stk)-\\d{6,8}-wa\\d+$", RegexOption.IGNORE_CASE),
        Regex("^whatsapp\\s+(?:audio|video|ptt).*$", RegexOption.IGNORE_CASE),
        Regex("^(?:voice|voz|recording|grabacion|grabación|audio|video|record|memo|clip|track|pista|song|cancion|canción|untitled|sin\\s+titulo|unknown|desconocido)[\\s_-]*\\d{0,14}$", RegexOption.IGNORE_CASE),
        Regex("^[0-9a-f]{8,}$", RegexOption.IGNORE_CASE),
        Regex("^[0-9a-f]{6,}[_-](?:track|audio|video|file|media|copy|download).*$", RegexOption.IGNORE_CASE),
        Regex("^\\d{6,}$"),
        Regex("^\\d{4}[-_]\\d{2}[-_]\\d{2}[\\s_-]\\d{2}[-_.]\\d{2}(?:[-_.]\\d{2})?.*$")
    )

    private data class VariantPattern(val canonical: String, val regex: Regex)

    private val variantPatterns: List<VariantPattern> = listOf(
        VariantPattern(
            canonical = "slowed + reverb",
            regex = Regex("[(\\[]?\\b(?:slowed\\s*(?:\\+|&|and|n)\\s*reverb|reverb\\s*(?:\\+|&|and)\\s*slowed)\\b[)\\]]?", RegexOption.IGNORE_CASE)
        ),
        VariantPattern(
            canonical = "sped up",
            regex = Regex("[(\\[]?\\b(?:sped\\s*up|speed\\s*up|acelerad[ao])\\b[)\\]]?", RegexOption.IGNORE_CASE)
        ),
        VariantPattern(
            canonical = "slowed",
            regex = Regex("[(\\[]?\\b(?:slowed(?:\\s+down)?)\\b[)\\]]?", RegexOption.IGNORE_CASE)
        ),
        VariantPattern(
            canonical = "reverb",
            regex = Regex("[(\\[]?\\b(?:reverb)\\b[)\\]]?", RegexOption.IGNORE_CASE)
        ),
        VariantPattern(
            canonical = "nightcore",
            regex = Regex("[(\\[]?\\b(?:nightcore)\\b[)\\]]?", RegexOption.IGNORE_CASE)
        ),
        VariantPattern(
            canonical = "acoustic",
            regex = Regex("[(\\[]?\\b(?:acoustic|ac[uú]stic[ao]|unplugged)\\b[)\\]]?", RegexOption.IGNORE_CASE)
        ),
        VariantPattern(
            canonical = "instrumental",
            regex = Regex("[(\\[]?\\b(?:instrumental|beat\\s+only)\\b[)\\]]?", RegexOption.IGNORE_CASE)
        ),
        VariantPattern(
            canonical = "karaoke",
            regex = Regex("[(\\[]?\\b(?:karaoke)\\b[)\\]]?", RegexOption.IGNORE_CASE)
        ),
        VariantPattern(
            canonical = "remix",
            regex = Regex("[(\\[]?\\b(?:remix)\\b[)\\]]?", RegexOption.IGNORE_CASE)
        ),
        VariantPattern(
            canonical = "mashup",
            regex = Regex("[(\\[]?\\b(?:mashup)\\b[)\\]]?", RegexOption.IGNORE_CASE)
        ),
        VariantPattern(
            canonical = "cover",
            regex = Regex("[(\\[]?\\b(?:cover)\\b[)\\]]?", RegexOption.IGNORE_CASE)
        ),
        VariantPattern(
            canonical = "live",
            regex = Regex("[(\\[]\\s*(?:live(?:\\s+(?:at|in|from|session|version|performance)[^)\\]]*)?|en\\s+vivo(?:\\s+[^)\\]]*)?)\\s*[)\\]]", RegexOption.IGNORE_CASE)
        ),
        VariantPattern(
            canonical = "8d",
            regex = Regex("[(\\[]?\\b(?:8d\\s*audio|8d)\\b[)\\]]?", RegexOption.IGNORE_CASE)
        )
    )

    fun isRawOrUnidentifiedName(nameWithoutExt: String): Boolean {
        val trimmed = nameWithoutExt.trim()
        if (trimmed.length <= 2) return true
        if (rawFilenamePatterns.any { it.matches(trimmed) }) return true
        val letters = trimmed.count { it.isLetter() }
        val digits = trimmed.count { it.isDigit() }
        if (letters == 0) return true
        // Hash alfanumérico sin espacios de longitud media/larga (ej. "8f91a2bc7d")
        if (!trimmed.contains(' ') && trimmed.length >= 10 && digits >= 4 && !trimmed.contains('-')) {
            val vowels = trimmed.lowercase(Locale.ROOT).count { it in "aeiou" }
            if (vowels <= 1) return true
        }
        return false
    }

    fun clean(
        rawFileName: String,
        embeddedTitle: String? = null,
        embeddedArtist: String? = null,
        existingVariantTag: String? = null
    ): CleanedMediaMetadata {
        val baseFileName = stripExtension(rawFileName).trim()
        val validEmbeddedTitle = embeddedTitle
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) && !isRawOrUnidentifiedName(it) }
        val validEmbeddedArtist = cleanArtistName(embeddedArtist)

        val fileLooksRaw = isRawOrUnidentifiedName(baseFileName)
        if (validEmbeddedTitle == null && fileLooksRaw) {
            return CleanedMediaMetadata(
                cleanTitle = baseFileName,
                artist = validEmbeddedArtist,
                variantTag = existingVariantTag?.trim()?.takeIf { it.isNotBlank() },
                isUnidentified = validEmbeddedArtist == null,
                changed = false
            )
        }

        val sourceTitle = validEmbeddedTitle ?: baseFileName
        var working = normalizeSeparators(sourceTitle)
        working = downloaderPrefixRegex.replace(working, "")
        working = trailingVideoIdBracketRegex.replace(working, "")

        // Detectar y extraer variantTag antes de eliminar corchetes vacíos
        var detectedVariant = existingVariantTag?.trim()?.takeIf { it.isNotBlank() }
        for (vp in variantPatterns) {
            if (vp.regex.containsMatchIn(working)) {
                if (detectedVariant == null) {
                    detectedVariant = vp.canonical
                }
                working = vp.regex.replace(working, " ")
            }
        }

        // Eliminar etiquetas ruidosas repetidamente (ej. "(Official Video) [4K]")
        var prev: String
        do {
            prev = working
            working = noiseBracketedRegex.replace(working, " ")
            working = trailingNoiseWordRegex.replace(working, "")
        } while (working != prev)

        // Limpiar paréntesis/corchetes vacíos que hayan quedado tras extraer variante o ruido
        working = working
            .replace(Regex("\\(\\s*[-–—+|,/]*\\s*\\)"), " ")
            .replace(Regex("\\[\\s*[-–—+|,/]*\\s*\\]"), " ")
            .replace(Regex("\\s{2,}"), " ")
            .trim(' ', '-', '–', '—', '|', '_')

        // Separar "Artista - Título" si no había artista válido
        var resolvedArtist = validEmbeddedArtist
        var resolvedTitle = working

        val splitMatch = Regex("^(.{2,60}?)\\s+[-–—]\\s+(.{2,})$").find(working)
        if (splitMatch != null) {
            val left = cleanArtistName(splitMatch.groupValues[1])
            val right = splitMatch.groupValues[2].trim()
            if (resolvedArtist == null && left != null && right.isNotBlank()) {
                resolvedArtist = left
                resolvedTitle = right
            } else if (resolvedArtist != null && left != null &&
                normalizeComparisonKey(left) == normalizeComparisonKey(resolvedArtist) &&
                right.isNotBlank()
            ) {
                resolvedTitle = right
            }
        }

        if (resolvedTitle.isBlank()) {
            resolvedTitle = validEmbeddedTitle ?: baseFileName
        }

        val changed = resolvedTitle != baseFileName ||
            (resolvedArtist != null && resolvedArtist != embeddedArtist?.trim()) ||
            (detectedVariant != null && detectedVariant != existingVariantTag?.trim())

        return CleanedMediaMetadata(
            cleanTitle = resolvedTitle,
            artist = resolvedArtist,
            variantTag = detectedVariant,
            isUnidentified = false,
            changed = changed
        )
    }

    fun cleanArtistName(rawArtist: String?): String? {
        val trimmed = rawArtist?.trim() ?: return null
        if (trimmed.isBlank() || trimmed.equals("<unknown>", ignoreCase = true) ||
            trimmed.equals("unknown", ignoreCase = true) || trimmed.equals("desconocido", ignoreCase = true)
        ) {
            return null
        }
        val withoutTopic = topicSuffixRegex.replace(trimmed, "").trim()
        return withoutTopic.takeIf { it.isNotBlank() }
    }

    fun normalizeComparisonKey(text: String): String {
        if (text.isBlank()) return ""
        val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        val noMarks = decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return noMarks
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun stripExtension(fileName: String): String {
        val lastDot = fileName.lastIndexOf('.')
        if (lastDot <= 0) return fileName
        val ext = fileName.substring(lastDot + 1).lowercase(Locale.ROOT)
        return if (ext in setOf("mp3", "m4a", "opus", "ogg", "wav", "flac", "aac", "mp4", "mkv", "webm", "mov", "3gp")) {
            fileName.substring(0, lastDot)
        } else {
            fileName
        }
    }

    private fun normalizeSeparators(input: String): String {
        // Convertir guiones bajos a espacios únicamente si el texto no tiene espacios o mezcla muchos `_`
        val underscoreCount = input.count { it == '_' }
        val spaceCount = input.count { it == ' ' }
        val replaced = if (underscoreCount >= 2 && spaceCount <= underscoreCount) {
            input.replace('_', ' ')
        } else {
            input
        }
        return replaced.replace(Regex("\\s{2,}"), " ").trim()
    }
}
