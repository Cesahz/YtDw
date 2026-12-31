package com.mediavault.core.storage

import com.mediavault.core.model.MediaMode

/**
 * Contrato de organizacion fisica de la biblioteca en almacenamiento interno.
 *
 * Estructura discreta:
 * <rootDir>/
 *   audio/
 *     sueltos/
 *     <carpeta_o_playlist>/
 *   video/
 *     sueltos/
 *     <carpeta_o_playlist>/
 *   .meta/
 *     archive_audio.txt
 *     archive_video.txt
 *   .tmp/
 */
class VaultPathPolicy(
    rootDir: String,
    val singlesFolderName: String = DEFAULT_SINGLES_FOLDER
) {
    val rootDir: String = rootDir.trimEnd('/', '\\')

    init {
        require(this.rootDir.isNotBlank()) { "rootDir no puede estar vacio" }
        require(singlesFolderName.isNotBlank()) { "singlesFolderName no puede estar vacio" }
    }

    fun mediaRoot(mode: MediaMode): String = when (mode) {
        MediaMode.AUDIO -> "$rootDir/audio"
        MediaMode.VIDEO -> "$rootDir/video"
    }

    fun clipsRoot(mode: MediaMode): String = when (mode) {
        MediaMode.AUDIO -> "$rootDir/clips/audio"
        MediaMode.VIDEO -> "$rootDir/clips/video"
    }

    fun metaDir(): String = "$rootDir/.meta"

    fun coversDir(): String = "${metaDir()}/covers"

    fun tempDir(): String = "$rootDir/.tmp"

    /**
     * Historiales estrictamente separados: descargar un video como audio
     * nunca bloquea descargarlo despues como video.
     */
    fun archiveFile(mode: MediaMode): String = when (mode) {
        MediaMode.AUDIO -> "${metaDir()}/archive_audio.txt"
        MediaMode.VIDEO -> "${metaDir()}/archive_video.txt"
    }

    /**
     * Resuelve la carpeta destino final para una descarga.
     * Si [customFolder] es null o invalido tras sanitizar, usa [singlesFolderName].
     */
    fun resolveFolder(mode: MediaMode, customFolder: String?): String {
        val safeName = sanitizeFolderName(customFolder) ?: singlesFolderName
        return "${mediaRoot(mode)}/$safeName"
    }

    /**
     * Construye la plantilla de salida de yt-dlp respetando:
     * - Si el usuario eligio carpeta personalizada: siempre guarda ahi.
     * - Si no eligio carpeta: usa titulo de playlist si existe, o [singlesFolderName].
     * - Prefija indice 01 - , 02 - cuando pertenece a una playlist.
     */
    fun buildOutputTemplate(mode: MediaMode, customFolder: String?): String {
        val base = mediaRoot(mode)
        val safeCustom = sanitizeFolderName(customFolder)
        val folderSegment = safeCustom ?: "%(playlist_title|$singlesFolderName)s"
        return "$base/$folderSegment/%(playlist_index&{:02d} - |)s%(title)s.%(ext)s"
    }

    /**
     * Plantilla de salida dedicada para clips recortados bajo `clips/audio/` o `clips/video/`.
     */
    fun buildClipOutputTemplate(
        mode: MediaMode,
        customTitle: String?,
        rangeTag: String? = null
    ): String {
        val base = clipsRoot(mode)
        val safeTitle = sanitizeFolderName(customTitle)
        return if (safeTitle != null) {
            "$base/$safeTitle.%(ext)s"
        } else if (!rangeTag.isNullOrBlank()) {
            val safeRange = sanitizeFolderName(rangeTag) ?: "clip"
            "$base/%(title)s [clip $safeRange].%(ext)s"
        } else {
            "$base/%(title)s [clip].%(ext)s"
        }
    }

    companion object {
        const val DEFAULT_ROOT_FOLDER_NAME = "YtDw"
        const val LEGACY_ROOT_FOLDER_NAME = "media"
        const val DEFAULT_SINGLES_FOLDER = "General"
        const val CLIPS_FOLDER_NAME = "Clips"
        private const val MAX_FOLDER_LEN = 64
        private val ILLEGAL_CHARS = Regex("""[\\/:*?"<>|\u0000-\u001F]""")
        private val MULTI_SPACE = Regex("""\s+""")

        /**
         * Sanitiza un nombre de carpeta o playlist contra caracteres ilegales
         * en Android/FAT/exFAT y previene path traversal ("..").
         */
        fun sanitizeFolderName(raw: String?): String? {
            if (raw.isNullOrBlank()) return null
            val cleaned = raw
                .replace(ILLEGAL_CHARS, " ")
                .replace("..", " ")
                .replace(MULTI_SPACE, " ")
                .trim()
                .trim('.')
                .trim()

            if (cleaned.isBlank()) return null
            return if (cleaned.length > MAX_FOLDER_LEN) {
                cleaned.substring(0, MAX_FOLDER_LEN).trimEnd('.', ' ')
            } else {
                cleaned
            }
        }
    }
}

/**
 * Genera el contenido estandar UTF-8 de una playlist .m3u8 con rutas relativas
 * dentro de la misma carpeta, compatible con reproductores Android (Musicolet, VLC, Poweramp, etc.).
 */
object PlaylistM3u8Builder {

    fun build(relativeTrackFilenames: List<String>): String {
        val sb = StringBuilder()
        sb.appendLine("#EXTM3U")
        for (name in relativeTrackFilenames) {
            val trimmed = name.trim()
            if (trimmed.isNotEmpty() && !trimmed.startsWith("#")) {
                sb.appendLine(trimmed)
            }
        }
        return sb.toString()
    }
}
