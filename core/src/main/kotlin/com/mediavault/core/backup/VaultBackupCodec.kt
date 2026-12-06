package com.mediavault.core.backup

/**
 * Formato portable y versionado `.ytdw-backup` (JSON puro UTF-8, sin dependencias externas)
 * para migrar playlists virtuales, orden manual, favoritas, metadatos limpios, letras cacheadas,
 * carpetas vinculadas y preferencias entre dispositivos en segundos.
 */
data class BackupPlaylist(
    val name: String,
    val isFavorites: Boolean,
    val sortMode: String,
    val trackPaths: List<String>,
    val sourceUrl: String? = null,
    val lastSyncedAtMillis: Long = 0L
)

data class BackupListeningEvent(
    val trackKey: String,
    val title: String,
    val artist: String = "",
    val album: String? = null,
    val durationMs: Long = 0L,
    val listenedMs: Long = 0L,
    val isVideo: Boolean = false,
    val playedAtMillis: Long = 0L
)

data class BackupTrackMetadata(
    val filePath: String,
    val cleanTitle: String?,
    val artist: String?,
    val album: String?,
    val variantTag: String?
)

data class BackupLyricEntry(
    val cacheKey: String,
    val filePath: String?,
    val plainLyrics: String,
    val syncedLrc: String,
    val source: String
)

data class BackupMappedFolder(
    val dirPath: String,
    val displayName: String,
    val includeAudio: Boolean,
    val includeVideo: Boolean
)

data class BackupPreferences(
    val themeMode: String = "OLED_DARK",
    val accentColorArgb: Int = 0xFFFF3B4E.toInt(),
    val backgroundStyle: String = "RIBBONS",
    val useOriginalCoverAspect: Boolean = false,
    val minMappedAudioDurationSec: Int = 30,
    val excludeNoisyFolders: Boolean = true,
    val audioFormat: String = "M4A",
    val audioBitrateKbps: Int = 192,
    val pinnedFolders: List<String> = emptyList()
)

data class VaultBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtMillis: Long = 0L,
    val appVersion: String = "0.5.0",
    val playlists: List<BackupPlaylist> = emptyList(),
    val trackMetadata: List<BackupTrackMetadata> = emptyList(),
    val lyrics: List<BackupLyricEntry> = emptyList(),
    val mappedFolders: List<BackupMappedFolder> = emptyList(),
    val listeningEvents: List<BackupListeningEvent> = emptyList(),
    val preferences: BackupPreferences = BackupPreferences()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 2
    }
}

object VaultBackupCodec {

    fun encode(payload: VaultBackupPayload): String {
        val sb = StringBuilder(4096)
        sb.append("{\n")
        sb.append("  \"schemaVersion\": ").append(payload.schemaVersion).append(",\n")
        sb.append("  \"exportedAtMillis\": ").append(payload.exportedAtMillis).append(",\n")
        sb.append("  \"appVersion\": ").append(q(payload.appVersion)).append(",\n")

        sb.append("  \"preferences\": {\n")
        val p = payload.preferences
        sb.append("    \"themeMode\": ").append(q(p.themeMode)).append(",\n")
        sb.append("    \"accentColorArgb\": ").append(p.accentColorArgb).append(",\n")
        sb.append("    \"backgroundStyle\": ").append(q(p.backgroundStyle)).append(",\n")
        sb.append("    \"useOriginalCoverAspect\": ").append(p.useOriginalCoverAspect).append(",\n")
        sb.append("    \"minMappedAudioDurationSec\": ").append(p.minMappedAudioDurationSec).append(",\n")
        sb.append("    \"excludeNoisyFolders\": ").append(p.excludeNoisyFolders).append(",\n")
        sb.append("    \"audioFormat\": ").append(q(p.audioFormat)).append(",\n")
        sb.append("    \"audioBitrateKbps\": ").append(p.audioBitrateKbps).append(",\n")
        sb.append("    \"pinnedFolders\": [")
        p.pinnedFolders.forEachIndexed { idx, f ->
            if (idx > 0) sb.append(", ")
            sb.append(q(f))
        }
        sb.append("]\n  },\n")

        sb.append("  \"playlists\": [\n")
        payload.playlists.forEachIndexed { idx, pl ->
            sb.append("    {\"name\": ").append(q(pl.name))
            sb.append(", \"isFavorites\": ").append(pl.isFavorites)
            sb.append(", \"sortMode\": ").append(q(pl.sortMode))
            sb.append(", \"sourceUrl\": ").append(qOrNull(pl.sourceUrl))
            sb.append(", \"lastSyncedAtMillis\": ").append(pl.lastSyncedAtMillis)
            sb.append(", \"trackPaths\": [")
            pl.trackPaths.forEachIndexed { tIdx, path ->
                if (tIdx > 0) sb.append(", ")
                sb.append(q(path))
            }
            sb.append("]}")
            if (idx < payload.playlists.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append("  ],\n")

        sb.append("  \"trackMetadata\": [\n")
        payload.trackMetadata.forEachIndexed { idx, m ->
            sb.append("    {\"filePath\": ").append(q(m.filePath))
            sb.append(", \"cleanTitle\": ").append(qOrNull(m.cleanTitle))
            sb.append(", \"artist\": ").append(qOrNull(m.artist))
            sb.append(", \"album\": ").append(qOrNull(m.album))
            sb.append(", \"variantTag\": ").append(qOrNull(m.variantTag))
            sb.append("}")
            if (idx < payload.trackMetadata.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append("  ],\n")

        sb.append("  \"lyrics\": [\n")
        payload.lyrics.forEachIndexed { idx, l ->
            sb.append("    {\"cacheKey\": ").append(q(l.cacheKey))
            sb.append(", \"filePath\": ").append(qOrNull(l.filePath))
            sb.append(", \"plainLyrics\": ").append(q(l.plainLyrics))
            sb.append(", \"syncedLrc\": ").append(q(l.syncedLrc))
            sb.append(", \"source\": ").append(q(l.source))
            sb.append("}")
            if (idx < payload.lyrics.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append("  ],\n")

        sb.append("  \"mappedFolders\": [\n")
        payload.mappedFolders.forEachIndexed { idx, mf ->
            sb.append("    {\"dirPath\": ").append(q(mf.dirPath))
            sb.append(", \"displayName\": ").append(q(mf.displayName))
            sb.append(", \"includeAudio\": ").append(mf.includeAudio)
            sb.append(", \"includeVideo\": ").append(mf.includeVideo)
            sb.append("}")
            if (idx < payload.mappedFolders.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append("  ],\n")

        sb.append("  \"listeningEvents\": [\n")
        payload.listeningEvents.forEachIndexed { idx, ev ->
            sb.append("    {\"trackKey\": ").append(q(ev.trackKey))
            sb.append(", \"title\": ").append(q(ev.title))
            sb.append(", \"artist\": ").append(q(ev.artist))
            sb.append(", \"album\": ").append(qOrNull(ev.album))
            sb.append(", \"durationMs\": ").append(ev.durationMs)
            sb.append(", \"listenedMs\": ").append(ev.listenedMs)
            sb.append(", \"isVideo\": ").append(ev.isVideo)
            sb.append(", \"playedAtMillis\": ").append(ev.playedAtMillis)
            sb.append("}")
            if (idx < payload.listeningEvents.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append("  ]\n")
        sb.append("}\n")
        return sb.toString()
    }

    @Suppress("UNCHECKED_CAST")
    fun decode(rawJson: String): VaultBackupPayload? = runCatching {
        val root = MiniJsonReader(rawJson).parseValue() as? Map<String, Any?> ?: return@runCatching null
        val schemaVersion = (root["schemaVersion"] as? Number)?.toInt() ?: return@runCatching null
        if (schemaVersion <= 0) return@runCatching null

        val prefMap = root["preferences"] as? Map<String, Any?> ?: emptyMap()
        val preferences = BackupPreferences(
            themeMode = prefMap["themeMode"] as? String ?: "OLED_DARK",
            accentColorArgb = (prefMap["accentColorArgb"] as? Number)?.toInt() ?: 0xFFFF3B4E.toInt(),
            backgroundStyle = prefMap["backgroundStyle"] as? String ?: "RIBBONS",
            useOriginalCoverAspect = prefMap["useOriginalCoverAspect"] as? Boolean ?: false,
            minMappedAudioDurationSec = (prefMap["minMappedAudioDurationSec"] as? Number)?.toInt() ?: 30,
            excludeNoisyFolders = prefMap["excludeNoisyFolders"] as? Boolean ?: true,
            audioFormat = prefMap["audioFormat"] as? String ?: "M4A",
            audioBitrateKbps = (prefMap["audioBitrateKbps"] as? Number)?.toInt() ?: 192,
            pinnedFolders = (prefMap["pinnedFolders"] as? List<Any?>)?.mapNotNull { it as? String }.orEmpty()
        )

        val playlists = (root["playlists"] as? List<Any?>).orEmpty().mapNotNull { entry ->
            val m = entry as? Map<String, Any?> ?: return@mapNotNull null
            val name = m["name"] as? String ?: return@mapNotNull null
            BackupPlaylist(
                name = name,
                isFavorites = m["isFavorites"] as? Boolean ?: false,
                sortMode = m["sortMode"] as? String ?: "CUSTOM",
                trackPaths = (m["trackPaths"] as? List<Any?>)?.mapNotNull { it as? String }.orEmpty(),
                sourceUrl = m["sourceUrl"] as? String,
                lastSyncedAtMillis = (m["lastSyncedAtMillis"] as? Number)?.toLong() ?: 0L
            )
        }

        val trackMeta = (root["trackMetadata"] as? List<Any?>).orEmpty().mapNotNull { entry ->
            val m = entry as? Map<String, Any?> ?: return@mapNotNull null
            val path = m["filePath"] as? String ?: return@mapNotNull null
            BackupTrackMetadata(
                filePath = path,
                cleanTitle = m["cleanTitle"] as? String,
                artist = m["artist"] as? String,
                album = m["album"] as? String,
                variantTag = m["variantTag"] as? String
            )
        }

        val lyrics = (root["lyrics"] as? List<Any?>).orEmpty().mapNotNull { entry ->
            val m = entry as? Map<String, Any?> ?: return@mapNotNull null
            val key = m["cacheKey"] as? String ?: return@mapNotNull null
            BackupLyricEntry(
                cacheKey = key,
                filePath = m["filePath"] as? String,
                plainLyrics = m["plainLyrics"] as? String ?: "",
                syncedLrc = m["syncedLrc"] as? String ?: "",
                source = m["source"] as? String ?: "MANUAL"
            )
        }

        val mappedFolders = (root["mappedFolders"] as? List<Any?>).orEmpty().mapNotNull { entry ->
            val m = entry as? Map<String, Any?> ?: return@mapNotNull null
            val dir = m["dirPath"] as? String ?: return@mapNotNull null
            val display = m["displayName"] as? String ?: return@mapNotNull null
            BackupMappedFolder(
                dirPath = dir,
                displayName = display,
                includeAudio = m["includeAudio"] as? Boolean ?: true,
                includeVideo = m["includeVideo"] as? Boolean ?: false
            )
        }

        val listeningEvents = (root["listeningEvents"] as? List<Any?>).orEmpty().mapNotNull { entry ->
            val m = entry as? Map<String, Any?> ?: return@mapNotNull null
            val trackKey = m["trackKey"] as? String ?: return@mapNotNull null
            val title = m["title"] as? String ?: return@mapNotNull null
            BackupListeningEvent(
                trackKey = trackKey,
                title = title,
                artist = m["artist"] as? String ?: "",
                album = m["album"] as? String,
                durationMs = (m["durationMs"] as? Number)?.toLong() ?: 0L,
                listenedMs = (m["listenedMs"] as? Number)?.toLong() ?: 0L,
                isVideo = m["isVideo"] as? Boolean ?: false,
                playedAtMillis = (m["playedAtMillis"] as? Number)?.toLong() ?: 0L
            )
        }

        VaultBackupPayload(
            schemaVersion = schemaVersion,
            exportedAtMillis = (root["exportedAtMillis"] as? Number)?.toLong() ?: 0L,
            appVersion = root["appVersion"] as? String ?: "0.4.0",
            playlists = playlists,
            trackMetadata = trackMeta,
            lyrics = lyrics,
            mappedFolders = mappedFolders,
            listeningEvents = listeningEvents,
            preferences = preferences
        )
    }.getOrNull()

    private fun qOrNull(value: String?): String = if (value == null) "null" else q(value)

    private fun q(raw: String): String {
        val sb = StringBuilder(raw.length + 2)
        sb.append('"')
        for (c in raw) {
            when (c) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c.code < 0x20) {
                    sb.append(String.format("\\u%04x", c.code))
                } else {
                    sb.append(c)
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    private class MiniJsonReader(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            val value = parseAnyValue()
            skipWs()
            if (pos != src.length) {
                throw IllegalArgumentException("Contenido JSON inesperado en posición $pos")
            }
            return value
        }

        private fun parseAnyValue(): Any? {
            skipWs()
            if (pos >= src.length) {
                throw IllegalArgumentException("JSON truncado inesperadamente")
            }
            return when (src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Carácter JSON inválido '${src[pos]}' en posición $pos")
            }
        }

        private fun <T> parseLiteral(expected: String, result: T): T {
            if (!src.startsWith(expected, pos)) {
                throw IllegalArgumentException("Literal JSON inválido en posición $pos")
            }
            pos += expected.length
            return result
        }

        private fun parseObject(): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            pos++ // '{'
            skipWs()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (pos < src.length) {
                skipWs()
                if (pos >= src.length || src[pos] != '"') {
                    throw IllegalArgumentException("Se esperaba clave JSON en posición $pos")
                }
                val key = parseString()
                skipWs()
                if (pos >= src.length || src[pos] != ':') {
                    throw IllegalArgumentException("Se esperaba ':' en posición $pos")
                }
                pos++
                map[key] = parseAnyValue()
                skipWs()
                if (pos >= src.length) {
                    throw IllegalArgumentException("Objeto JSON truncado sin '}'")
                }
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Se esperaba ',' o '}' en posición $pos")
                }
            }
            throw IllegalArgumentException("Objeto JSON truncado sin '}'")
        }

        private fun parseArray(): List<Any?> {
            val list = ArrayList<Any?>()
            pos++ // '['
            skipWs()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                list += parseAnyValue()
                skipWs()
                if (pos >= src.length) {
                    throw IllegalArgumentException("Arreglo JSON truncado sin ']'")
                }
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Se esperaba ',' o ']' en posición $pos")
                }
            }
            throw IllegalArgumentException("Arreglo JSON truncado sin ']'")
        }

        private fun parseString(): String {
            if (pos >= src.length || src[pos] != '"') {
                throw IllegalArgumentException("Se esperaba inicio de cadena en posición $pos")
            }
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' -> {
                        if (pos >= src.length) {
                            throw IllegalArgumentException("Escape JSON incompleto al final del archivo")
                        }
                        when (val esc = src[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'u' -> {
                                if (pos + 4 > src.length) {
                                    throw IllegalArgumentException("Escape unicode truncado en posición $pos")
                                }
                                val hex = src.substring(pos, pos + 4)
                                pos += 4
                                val codePoint = hex.toIntOrNull(16)
                                    ?: throw IllegalArgumentException("Escape unicode inválido: $hex")
                                sb.append(codePoint.toChar())
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("Cadena JSON sin comilla de cierre")
        }

        private fun parseNumber(): Number {
            val start = pos
            while (pos < src.length && src[pos] in "-0123456789.eE+") pos++
            if (pos == start) {
                throw IllegalArgumentException("Número JSON vacío en posición $pos")
            }
            val token = src.substring(start, pos)
            return token.toLongOrNull() ?: token.toDoubleOrNull()
                ?: throw IllegalArgumentException("Número JSON inválido: $token")
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }
    }
}
