package com.mediavault.core.library

/**
 * Filtro rápido de duración aplicable tanto a pistas de audio como a videos en la Bóveda.
 */
enum class DurationFilter(val label: String) {
    ALL("Todo"),
    UNDER_5M("< 5 min"),
    BETWEEN_5_20M("5–20 min"),
    OVER_20M("> 20 min");

    fun matches(durationMs: Long): Boolean {
        if (this == ALL) return true
        if (durationMs <= 0L) return false
        return when (this) {
            ALL -> true
            UNDER_5M -> durationMs < 300_000L
            BETWEEN_5_20M -> durationMs in 300_000L..1_200_000L
            OVER_20M -> durationMs > 1_200_000L
        }
    }
}

/**
 * Escudo anti-basura para carpetas externas vinculadas del teléfono:
 * evita que audios de WhatsApp, memes cortos, grabaciones o tonos de notificación contaminen la biblioteca.
 */
object MappedFolderNoiseFilter {

    private val noisyDirTokens: Set<String> = setOf(
        "whatsapp audio",
        "whatsapp voice notes",
        "whatsapp video",
        "whatsapp animated gifs",
        "telegram audio",
        "notifications",
        "ringtones",
        "alarms",
        "recordings",
        "call recordings",
        "call",
        "voice recorder",
        "soundrecorder",
        "miui",
        "android"
    )

    fun isNoisyDirectory(dirName: String, excludeNoisyFolders: Boolean): Boolean {
        if (!excludeNoisyFolders) return false
        val normalized = dirName.trim().lowercase()
        if (normalized.isEmpty() || normalized.startsWith(".")) return true
        return normalized in noisyDirTokens ||
            normalized.contains("whatsapp") ||
            normalized.contains("ringtone") ||
            normalized.contains("notification")
    }

    /**
     * Aplica el filtro de duración mínima únicamente a audios externos mapeados cuando su duración
     * ya fue indexada (> 0 ms), protegiendo siempre los archivos descargados dentro de la Bóveda.
     */
    fun passesDurationShield(
        durationMs: Long,
        minDurationSeconds: Int,
        isMappedExternal: Boolean,
        isAudio: Boolean
    ): Boolean {
        if (!isMappedExternal || !isAudio || minDurationSeconds <= 0) return true
        if (durationMs <= 0L) return true
        return durationMs >= minDurationSeconds * 1_000L
    }
}

/**
 * Operaciones puras para reordenamiento manual persistente de playlists virtuales (soporta 120+ pistas).
 */
object PlaylistOrderHelper {

    fun reorder(paths: List<String>, fromIndex: Int, toIndex: Int): List<String> {
        if (paths.size <= 1) return paths
        if (fromIndex !in paths.indices || toIndex !in paths.indices || fromIndex == toIndex) return paths
        val mutable = paths.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        return mutable
    }
}

/**
 * Instantánea ligera y compatible hacia adelante (`schemaVersion`) para la continuidad de sesión
 * ("Continuar donde quedaste"): pestaña activa, sub-vista de Bóveda y última pista/cola en pausa.
 */
data class SessionSnapshot(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val tabName: String = "HOME",
    val vaultSubTabName: String = "FOLDERS",
    val vaultOpenFolder: String? = null,
    val vaultOpenPlaylistId: Long? = null,
    val queueTrackPaths: List<String> = emptyList(),
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatModeName: String = "OFF"
) {
    fun encode(): String {
        val sb = StringBuilder(256)
        sb.append("v=").append(schemaVersion).append('\n')
        sb.append("tab=").append(sanitizeValue(tabName)).append('\n')
        sb.append("vtab=").append(sanitizeValue(vaultSubTabName)).append('\n')
        if (!vaultOpenFolder.isNullOrBlank()) {
            sb.append("vfolder=").append(sanitizeValue(vaultOpenFolder)).append('\n')
        }
        if (vaultOpenPlaylistId != null && vaultOpenPlaylistId > 0L) {
            sb.append("vplaylist=").append(vaultOpenPlaylistId).append('\n')
        }
        sb.append("idx=").append(currentIndex.coerceAtLeast(0)).append('\n')
        sb.append("pos=").append(positionMs.coerceAtLeast(0L)).append('\n')
        sb.append("shuf=").append(if (shuffleEnabled) "1" else "0").append('\n')
        sb.append("rep=").append(sanitizeValue(repeatModeName)).append('\n')
        for (path in queueTrackPaths.take(MAX_PERSISTED_QUEUE_ITEMS)) {
            if (path.isNotBlank()) {
                sb.append("q=").append(sanitizeValue(path)).append('\n')
            }
        }
        return sb.toString()
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1
        const val MAX_PERSISTED_QUEUE_ITEMS: Int = 250

        private fun sanitizeValue(raw: String): String =
            raw.replace('\r', ' ').replace('\n', ' ').trim()

        fun decode(raw: String?): SessionSnapshot? {
            if (raw.isNullOrBlank()) return null
            var version = CURRENT_SCHEMA_VERSION
            var tab = "HOME"
            var vTab = "FOLDERS"
            var vFolder: String? = null
            var vPlaylist: Long? = null
            var idx = 0
            var pos = 0L
            var shuf = false
            var rep = "OFF"
            val queue = mutableListOf<String>()

            for (line in raw.lineSequence()) {
                val eq = line.indexOf('=')
                if (eq <= 0) continue
                val key = line.substring(0, eq).trim()
                val value = line.substring(eq + 1).trim()
                when (key) {
                    "v" -> version = value.toIntOrNull() ?: CURRENT_SCHEMA_VERSION
                    "tab" -> if (value.isNotEmpty()) tab = value
                    "vtab" -> if (value.isNotEmpty()) vTab = value
                    "vfolder" -> vFolder = value.takeIf { it.isNotEmpty() }
                    "vplaylist" -> vPlaylist = value.toLongOrNull()?.takeIf { it > 0L }
                    "idx" -> idx = value.toIntOrNull()?.coerceAtLeast(0) ?: 0
                    "pos" -> pos = value.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                    "shuf" -> shuf = (value == "1" || value.equals("true", ignoreCase = true))
                    "rep" -> if (value.isNotEmpty()) rep = value
                    "q" -> if (value.isNotEmpty() && queue.size < MAX_PERSISTED_QUEUE_ITEMS) queue += value
                    // Claves desconocidas de versiones futuras se ignoran sin romper compatibilidad
                }
            }
            return SessionSnapshot(
                schemaVersion = version,
                tabName = tab,
                vaultSubTabName = vTab,
                vaultOpenFolder = vFolder,
                vaultOpenPlaylistId = vPlaylist,
                queueTrackPaths = queue,
                currentIndex = idx,
                positionMs = pos,
                shuffleEnabled = shuf,
                repeatModeName = rep
            )
        }
    }
}
