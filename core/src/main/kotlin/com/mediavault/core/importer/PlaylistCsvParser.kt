package com.mediavault.core.importer

import com.mediavault.core.library.MetadataCleaner

/**
 * Parser puro (RFC 4180 + .txt) para importar playlists completas sin límite de 100 canciones
 * desde Exportify (`exportify.net`), TuneMyMusic, Soundiiz o listas de texto (`Artista - Título`).
 * Produce exactamente el mismo [ImportedPlaylistMetadata] que el extractor por enlace de Spotify,
 * manteniendo 100 % de compatibilidad con la Bóveda offline, el emparejador y la futura sincronización.
 */
object PlaylistCsvParser {

    private val SPOTIFY_ID_REGEX = Regex("^[A-Za-z0-9]{22}$")
    private val MM_SS_REGEX = Regex("^(\\d{1,2}):(\\d{2})(?::(\\d{2}))?$")

    /**
     * Comprueba rápidamente si las primeras líneas de un archivo `.csv` corresponden a una
     * exportación de playlist (Exportify / Spotify / columnas de pista y artista), evitando
     * sugerir CSVs ajenos del dispositivo (facturas, contactos, hojas de cálculo).
     */
    fun looksLikePlaylistCsv(rawText: String): Boolean {
        val firstNonBlank = rawText
            .removePrefix("\uFEFF")
            .lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            ?: return false
        val delimiter = detectDelimiter(firstNonBlank)
        val headers = parseCsvLine(firstNonBlank, delimiter).map { normalizeHeader(it) }
        val hasTitle = headers.any { it in TITLE_HEADERS }
        val hasArtistOrUri = headers.any { it in ARTIST_HEADERS || it in URI_HEADERS }
        return hasTitle && hasArtistOrUri
    }

    /**
     * Parsea un archivo `.csv` o `.txt` en un [ImportedPlaylistMetadata] listo para el importador.
     */
    fun parse(rawText: String, fallbackPlaylistName: String = "Playlist importada"): Result<ImportedPlaylistMetadata> {
        val cleanedText = rawText.removePrefix("\uFEFF").trim()
        if (cleanedText.isBlank()) {
            return Result.failure(IllegalArgumentException("El archivo está vacío."))
        }

        val lines = splitLogicalCsvRows(cleanedText)
        if (lines.isEmpty()) {
            return Result.failure(IllegalArgumentException("No se encontraron pistas en el archivo."))
        }

        val cleanPlaylistTitle = sanitizePlaylistName(fallbackPlaylistName)
        val headerLine = lines.first()
        val delimiter = detectDelimiter(headerLine)
        val headerCols = parseCsvLine(headerLine, delimiter).map { normalizeHeader(it) }

        val titleIdx = headerCols.indexOfFirst { it in TITLE_HEADERS }
        val artistIdx = headerCols.indexOfFirst { it in ARTIST_HEADERS }
        val uriIdx = headerCols.indexOfFirst { it in URI_HEADERS }
        val durationIdx = headerCols.indexOfFirst { it in DURATION_HEADERS }

        val tracks = ArrayList<ImportedSourceTrack>()

        if (titleIdx >= 0) {
            for (rowIdx in 1 until lines.size) {
                val cols = parseCsvLine(lines[rowIdx], delimiter)
                val rawTitle = cols.getOrNull(titleIdx)?.replace('\u00A0', ' ')?.trim().orEmpty()
                if (rawTitle.isBlank()) continue

                val rawArtists = if (artistIdx >= 0) {
                    normalizeArtistSeparators(cols.getOrNull(artistIdx).orEmpty())
                } else {
                    ""
                }
                val primaryArtist = rawArtists.split(',').firstOrNull()?.trim().orEmpty()
                val rawUri = if (uriIdx >= 0) cols.getOrNull(uriIdx)?.trim().orEmpty() else ""
                val spotifyId = extractSpotifyTrackId(rawUri)
                val durationMs = if (durationIdx >= 0) parseDurationToMs(cols.getOrNull(durationIdx)) else 0L

                val cleaned = MetadataCleaner.clean(
                    rawFileName = rawTitle,
                    embeddedTitle = rawTitle,
                    embeddedArtist = primaryArtist.takeIf { it.isNotBlank() }
                )

                tracks += ImportedSourceTrack(
                    index = tracks.size,
                    sourceId = spotifyId ?: "csv_${tracks.size}",
                    rawTitle = rawTitle,
                    cleanTitle = cleaned.cleanTitle.ifBlank { rawTitle },
                    artists = rawArtists,
                    primaryArtist = primaryArtist,
                    durationMs = durationMs,
                    variantTag = cleaned.variantTag,
                    coverUrl = null,
                    previewUrl = null
                )
            }
        } else {
            // Fallback amigable para archivos .txt simples ("Artista - Canción" o "Canción")
            for (line in lines) {
                val trimmed = line.trim()
                if (trimmed.isBlank() || trimmed.startsWith("#")) continue
                val parts = trimmed.split(" - ", " — ", " – ", limit = 2)
                val artist = if (parts.size == 2) parts[0].trim() else ""
                val title = if (parts.size == 2) parts[1].trim() else trimmed
                if (title.isBlank()) continue

                val cleaned = MetadataCleaner.clean(
                    rawFileName = title,
                    embeddedTitle = title,
                    embeddedArtist = artist.takeIf { it.isNotBlank() }
                )
                tracks += ImportedSourceTrack(
                    index = tracks.size,
                    sourceId = "txt_${tracks.size}",
                    rawTitle = title,
                    cleanTitle = cleaned.cleanTitle.ifBlank { title },
                    artists = artist,
                    primaryArtist = artist.split(',').firstOrNull()?.trim().orEmpty(),
                    durationMs = 0L,
                    variantTag = cleaned.variantTag,
                    coverUrl = null,
                    previewUrl = null
                )
            }
        }

        if (tracks.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("No se pudieron leer canciones del archivo. Usa un CSV de Exportify o un TXT con formato 'Artista - Canción'.")
            )
        }

        return Result.success(
            ImportedPlaylistMetadata(
                providerName = "CSV",
                kind = SpotifyEntityKind.PLAYLIST,
                sourceId = "csv_${cleanPlaylistTitle.hashCode().toUInt().toString(16)}",
                title = cleanPlaylistTitle,
                coverUrl = null,
                tracks = tracks,
                note = "Playlist completa importada desde archivo (${tracks.size} pistas, sin límite de 100)."
            )
        )
    }

    fun isValidSpotifyTrackId(sourceId: String?): Boolean {
        if (sourceId.isNullOrBlank()) return false
        return SPOTIFY_ID_REGEX.matches(sourceId.trim())
    }

    private fun extractSpotifyTrackId(raw: String): String? {
        if (raw.isBlank()) return null
        val trimmed = raw.trim()
        val candidate = when {
            trimmed.startsWith("spotify:track:", ignoreCase = true) ->
                trimmed.substringAfterLast(':')
            trimmed.contains("open.spotify.com/track/", ignoreCase = true) ->
                trimmed.substringAfter("/track/").substringBefore('?').substringBefore('/')
            else -> trimmed
        }
        return candidate.takeIf { SPOTIFY_ID_REGEX.matches(it) }
    }

    private fun normalizeArtistSeparators(raw: String): String {
        val clean = raw.replace('\u00A0', ' ').trim()
        if (clean.isBlank()) return ""
        // Exportify separa artistas con ';' (ej. "Daft Punk;Pharrell Williams")
        return clean
            .split(';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(", ")
    }

    private fun parseDurationToMs(raw: String?): Long {
        val text = raw?.trim().orEmpty()
        if (text.isBlank()) return 0L
        text.toLongOrNull()?.let { numeric ->
            if (numeric <= 0L) return 0L
            // Si es <= 36000 probablemente está en segundos; Exportify entrega ms (>= 10000 normalmente)
            return if (numeric < 10_000L) numeric * 1000L else numeric
        }
        val mmss = MM_SS_REGEX.find(text) ?: return 0L
        val a = mmss.groupValues[1].toLongOrNull() ?: return 0L
        val b = mmss.groupValues[2].toLongOrNull() ?: return 0L
        val c = mmss.groupValues[3].toLongOrNull()
        val totalSeconds = if (c != null) (a * 3600L + b * 60L + c) else (a * 60L + b)
        return totalSeconds * 1000L
    }

    private fun sanitizePlaylistName(raw: String): String {
        val base = raw
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .substringBeforeLast('.')
            .replace('_', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
        return base.ifBlank { "Playlist importada" }
    }

    private fun normalizeHeader(raw: String): String =
        raw.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun detectDelimiter(headerLine: String): Char {
        var inQuotes = false
        var commas = 0
        var semicolons = 0
        for (ch in headerLine) {
            if (ch == '"') inQuotes = !inQuotes
            else if (!inQuotes) {
                if (ch == ',') commas++
                else if (ch == ';') semicolons++
            }
        }
        return if (semicolons > commas) ';' else ','
    }

    private fun splitLogicalCsvRows(text: String): List<String> {
        val rows = ArrayList<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                ch == '"' -> {
                    current.append(ch)
                    if (inQuotes && i + 1 < text.length && text[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                (ch == '\n' || ch == '\r') && !inQuotes -> {
                    if (ch == '\r' && i + 1 < text.length && text[i + 1] == '\n') {
                        i++
                    }
                    if (current.isNotBlank()) {
                        rows += current.toString()
                    }
                    current.setLength(0)
                }
                else -> current.append(ch)
            }
            i++
        }
        if (current.isNotBlank()) {
            rows += current.toString()
        }
        return rows
    }

    private fun parseCsvLine(line: String, delimiter: Char): List<String> {
        val result = ArrayList<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    result += field.toString()
                    field.setLength(0)
                }
                else -> field.append(ch)
            }
            i++
        }
        result += field.toString()
        return result
    }

    private val TITLE_HEADERS = setOf(
        "track name", "title", "song", "song name", "name", "track", "canción", "cancion", "título", "titulo"
    )
    private val ARTIST_HEADERS = setOf(
        "artist name(s)", "artist name", "artists", "artist", "artista", "artistas"
    )
    private val URI_HEADERS = setOf(
        "track uri", "spotify uri", "uri", "track id", "spotify id", "track url", "url"
    )
    private val DURATION_HEADERS = setOf(
        "duration (ms)", "track duration (ms)", "duration_ms", "duration", "duración", "duracion"
    )
}
