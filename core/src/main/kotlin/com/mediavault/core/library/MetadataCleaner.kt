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
 * Limpiador no destructivo v2 de títulos, artistas y variantes para la Bóveda y el importador
 * de playlists (`v0.4.0`). No modifica archivos físicos ni rompe rutas:
 * - Elimina ruido entre paréntesis/corchetes en inglés y español (incluyendo años y restos vacíos).
 * - Detecta formato `"Título by Artista"`.
 * - Aplica heurísticas anti-inversión (`Título - Artista`) y evita etiquetar videojuegos/OSTs o
 *   subtítulos (`Part 2`, `Intro`, `Theme`) como artistas.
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
        pattern = "\\s*[(\\[][^)\\]]*\\b(?:official\\s+(?:hd\\s+|4k\\s+|8k\\s+)?(?:music\\s+)?(?:video|audio|lyric\\s*video|visualizer|m/?v|remaster(?:ed)?)|music\\s+video|video\\s+oficial|videoclip\\s+oficial|video\\s+clip|clip\\s+oficial|audio\\s+oficial|audio\\s+only|solo\\s+audio|letra\\s+oficial|letra\\s*/\\s*lyrics?|con\\s+letra|lyrics?|lyric\\s+video|sub\\.?\\s*espa[ñn]ol|subtitulad[ao][^)\\]]*|traducid[ao][^)\\]]*|visualizer|full\\s+(?:song|audio|hd|version)|album\\s+version|single\\s+version|radio\\s+edit|original\\s+mix|bonus\\s+track|deluxe(?:\\s+edition)?|standard\\s+edition|explicit|clean\\s+version|remaster(?:ed)?(?:\\s+\\d{4})?|m/?v|hd|hq|4k|8k|1080p|720p|60fps|320\\s*kbps|256\\s*kbps|128\\s*kbps|topic)\\b[^)\\]]*[)\\]]",
        option = RegexOption.IGNORE_CASE
    )

    private val trailingNoiseWordRegex = Regex(
        pattern = "\\s+(?:official\\s+(?:hd\\s+|4k\\s+)?(?:music\\s+)?(?:video|audio)|video\\s+oficial|videoclip\\s+oficial|audio\\s+oficial|lyric\\s+video|sub\\s+espa[ñn]ol|m/?v|4k|1080p|hd|hq)$",
        option = RegexOption.IGNORE_CASE
    )

    private val topicSuffixRegex = Regex(
        pattern = "\\s*[-–—]\\s*topic$",
        option = RegexOption.IGNORE_CASE
    )

    private val subtitleRightTokens = Regex(
        pattern = "^(?:part\\s*\\d+|pt\\.?\\s*\\d+|parte\\s*\\d+|intro|outro|interlude|demo|bonus|theme|opening|ending|op\\s*\\d*|ed\\s*\\d*|ver\\.?\\s*\\d*|version\\s*\\d*|full|short|edit|mix|ost|soundtrack)\\b.*$",
        option = RegexOption.IGNORE_CASE
    )

    private val nonArtistPrefixRegex = Regex(
        pattern = "(?:\\b(?:ost|soundtrack|original\\s+score|banda\\s+sonora|season\\s+\\d+|episode\\s+\\d+|vol\\.?\\s*\\d+|metal\\s+gear\\s+solid|undertale|deltarune|zelda|final\\s+fantasy|persona\\s+\\d|naruto|bleach|dragon\\s+ball|attack\\s+on\\s+titan)\\b|:)",
        option = RegexOption.IGNORE_CASE
    )

    private val titleByArtistRegex = Regex(
        pattern = "^(.{2,70}?)\\s+by\\s+([A-Za-zÀ-ÿ0-9][A-Za-zÀ-ÿ0-9\\s.&'\\-]{1,45})$",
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

    private val diacriticalMarksRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val nonComparisonCharsRegex = Regex("[^\\p{L}\\p{Nd}\\s]")
    private val multiSpaceRegex = Regex("\\s+")
    private val artistSplitRegex = Regex("^(.{2,60}?)\\s+[-–—]\\s+(.{2,})$")
    private val emptyParenRegex = Regex("\\(\\s*[-–—+|,&/•]*\\s*\\)")
    private val emptyBracketRegex = Regex("\\[\\s*[-–—+|,&/•]*\\s*\\]")
    private val openParenNoiseRegex = Regex("\\(\\s*[-–—+|,&/]+\\s*")
    private val closeParenNoiseRegex = Regex("\\s*[-–—+|,&/]+\\s*\\)")
    private val openBracketNoiseRegex = Regex("\\[\\s*[-–—+|,&/]+\\s*")
    private val closeBracketNoiseRegex = Regex("\\s*[-–—+|,&/]+\\s*\\]")
    private val doubleSpaceRegex = Regex("\\s{2,}")
    private val mediaExtensions = setOf(
        "mp3", "m4a", "opus", "ogg", "wav", "flac", "aac", "wma",
        "m4b", "amr", "mp4", "mkv", "webm", "mov", "3gp"
    )

    fun isRawOrUnidentifiedName(nameWithoutExt: String): Boolean {
        val trimmed = nameWithoutExt.trim()
        if (trimmed.length <= 2) return true
        if (rawFilenamePatterns.any { it.matches(trimmed) }) return true
        val letters = trimmed.count { it.isLetter() }
        val digits = trimmed.count { it.isDigit() }
        if (letters == 0) return true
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
        existingVariantTag: String? = null,
        knownArtists: Set<String> = emptySet(),
        preNormalizedKnownArtists: Set<String>? = null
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

        // 1. Eliminar ruido completo entre paréntesis/corchetes primero (ej. "(Official HD Video 2024)", "(Album Version)")
        var prev: String
        do {
            prev = working
            working = noiseBracketedRegex.replace(working, " ")
            working = trailingNoiseWordRegex.replace(working, "")
        } while (working != prev)

        // 2. Detectar y extraer variantTag
        var detectedVariant = existingVariantTag?.trim()?.takeIf { it.isNotBlank() }
        for (vp in variantPatterns) {
            if (vp.regex.containsMatchIn(working)) {
                if (detectedVariant == null) {
                    detectedVariant = vp.canonical
                }
                working = vp.regex.replace(working, " ")
            }
        }

        // 3. Limpiar paréntesis/corchetes vacíos, desbalanceados o con restos de conectores ("( + )", "( & )")
        working = sanitizeResidualBrackets(working)

        val normalizedKnownArtists = preNormalizedKnownArtists ?: rememberNormalizedSet(knownArtists)

        // 4. Resolver artista y título evitando invertir "Título - Artista" ni marcar OST/juegos/subtítulos como artistas
        var resolvedArtist = validEmbeddedArtist
        var resolvedTitle = working

        val splitMatch = artistSplitRegex.find(working)
        if (splitMatch != null) {
            val leftRaw = splitMatch.groupValues[1].trim()
            val rightRaw = splitMatch.groupValues[2].trim()
            val leftArtist = cleanArtistName(leftRaw)
            val rightArtist = cleanArtistName(rightRaw)
            val leftKey = normalizeComparisonKey(leftRaw)
            val rightKey = normalizeComparisonKey(rightRaw)

            if (resolvedArtist != null) {
                val existingKey = normalizeComparisonKey(resolvedArtist)
                when {
                    leftKey == existingKey && rightRaw.isNotBlank() -> resolvedTitle = rightRaw
                    rightKey == existingKey && leftRaw.isNotBlank() -> resolvedTitle = leftRaw
                }
            } else if (leftArtist != null && rightRaw.isNotBlank()) {
                val leftIsKnownArtist = leftKey in normalizedKnownArtists
                val rightIsKnownArtist = rightKey in normalizedKnownArtists
                val rightLooksLikeSubtitle = subtitleRightTokens.matches(rightRaw)
                val leftLooksLikeOstOrMedia = nonArtistPrefixRegex.containsMatchIn(leftRaw)

                when {
                    rightIsKnownArtist && !leftIsKnownArtist && rightArtist != null -> {
                        // Orden invertido real ("The Man Who Sold The World - Nirvana")
                        resolvedArtist = rightArtist
                        resolvedTitle = leftRaw
                    }
                    rightLooksLikeSubtitle -> {
                        // No partir subtítulos ("Canción - Parte 2") como artista
                        resolvedTitle = working
                    }
                    leftLooksLikeOstOrMedia -> {
                        // Prefijo de juego/OST ("Metal Gear Solid V - Here's To You"): no etiquetar el juego como artista
                        resolvedTitle = rightRaw
                    }
                    else -> {
                        resolvedArtist = leftArtist
                        resolvedTitle = rightRaw
                    }
                }
            }
        } else if (resolvedArtist == null) {
            // Formato "Título by Artista" (ej. "Nuclear by Mike Oldfield")
            val byMatch = titleByArtistRegex.find(working)
            if (byMatch != null) {
                val candTitle = byMatch.groupValues[1].trim()
                val candArtist = cleanArtistName(byMatch.groupValues[2])
                if (candTitle.length >= 2 && candArtist != null) {
                    resolvedTitle = candTitle
                    resolvedArtist = candArtist
                }
            }
        }

        resolvedTitle = sanitizeResidualBrackets(resolvedTitle)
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
        val trimmed = rawArtist?.replace('\u00A0', ' ')?.trim() ?: return null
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
        val decomposed = Normalizer.normalize(text.replace('\u00A0', ' ').lowercase(Locale.ROOT), Normalizer.Form.NFD)
        val noMarks = decomposed.replace(diacriticalMarksRegex, "")
        return noMarks
            .replace(nonComparisonCharsRegex, " ")
            .replace(multiSpaceRegex, " ")
            .trim()
    }

    fun normalizeKnownArtistSet(values: Set<String>): Set<String> = rememberNormalizedSet(values)

    private fun rememberNormalizedSet(values: Set<String>): Set<String> {
        if (values.isEmpty()) return emptySet()
        return values.mapNotNull { normalizeComparisonKey(it).takeIf { k -> k.length >= 2 } }.toSet()
    }

    private fun sanitizeResidualBrackets(input: String): String {
        var s = input
        var prev: String
        do {
            prev = s
            s = s
                .replace(emptyParenRegex, " ")
                .replace(emptyBracketRegex, " ")
                .replace(openParenNoiseRegex, "(")
                .replace(closeParenNoiseRegex, ")")
                .replace(openBracketNoiseRegex, "[")
                .replace(closeBracketNoiseRegex, "]")
                .replace(doubleSpaceRegex, " ")
                .trim(' ', '-', '–', '—', '|', '_')
        } while (s != prev)

        // Eliminar paréntesis/corchetes sueltos desbalanceados al final o inicio
        val openParen = s.count { it == '(' }
        val closeParen = s.count { it == ')' }
        if (openParen != closeParen) {
            if (openParen == 1 && closeParen == 0) s = s.replace("(", " ")
            if (closeParen == 1 && openParen == 0) s = s.replace(")", " ")
        }
        val openBr = s.count { it == '[' }
        val closeBr = s.count { it == ']' }
        if (openBr != closeBr) {
            if (openBr == 1 && closeBr == 0) s = s.replace("[", " ")
            if (closeBr == 1 && openBr == 0) s = s.replace("]", " ")
        }
        return s.replace(doubleSpaceRegex, " ").trim(' ', '-', '–', '—', '|', '_')
    }

    private fun stripExtension(fileName: String): String {
        val lastDot = fileName.lastIndexOf('.')
        if (lastDot <= 0) return fileName
        val ext = fileName.substring(lastDot + 1).lowercase(Locale.ROOT)
        return if (ext in mediaExtensions) {
            fileName.substring(0, lastDot)
        } else {
            fileName
        }
    }

    private fun normalizeSeparators(input: String): String {
        val cleanSpaces = input.replace('\u00A0', ' ')
        val underscoreCount = cleanSpaces.count { it == '_' }
        val spaceCount = cleanSpaces.count { it == ' ' }
        val replaced = if (underscoreCount >= 2 && spaceCount <= underscoreCount) {
            cleanSpaces.replace('_', ' ')
        } else {
            cleanSpaces
        }
        return replaced.replace(doubleSpaceRegex, " ").trim()
    }
}
