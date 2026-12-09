package com.mediavault.core.engine

/**
 * Extrae de forma pura y determinista la ruta final en disco emitida por `yt-dlp`
 * durante descarga y post-procesamiento, incluyendo `[MoveFiles]` cuando se usa `-P temp:`
 * y la plantilla estructurada `[MV_PP]`.
 */
object YtDlpOutputParser {

    const val POSTPROCESS_PREFIX = "[MV_PP]"
    const val POSTPROCESS_TEMPLATE = "postprocess:$POSTPROCESS_PREFIX|%(progress.status)s|%(info.filepath)s"

    fun extractOutputPath(line: String): String? {
        if (line.startsWith("$POSTPROCESS_PREFIX|")) {
            val parts = line.split('|', limit = 3)
            if (parts.size == 3) {
                val candidate = parts[2].trim()
                if (candidate.isNotEmpty() && candidate != "NA" && candidate != "None") {
                    return candidate
                }
            }
            return null
        }

        val movePrefix = "[MoveFiles] Moving file \""
        val moveIdx = line.indexOf(movePrefix)
        if (moveIdx >= 0) {
            val sep = "\" to \""
            val sepIdx = line.lastIndexOf(sep)
            val end = line.lastIndexOf('"')
            if (sepIdx > moveIdx && end > sepIdx + sep.length) {
                return line.substring(sepIdx + sep.length, end).trim().takeIf { it.isNotEmpty() }
            }
        }

        val mergerPrefix = "[Merger] Merging formats into \""
        val mergerIdx = line.indexOf(mergerPrefix)
        if (mergerIdx >= 0) {
            val start = mergerIdx + mergerPrefix.length
            val end = line.lastIndexOf('"')
            if (end > start) return line.substring(start, end).trim().takeIf { it.isNotEmpty() }
        }

        val extractPrefix = "[ExtractAudio] Destination: "
        val extractIdx = line.indexOf(extractPrefix)
        if (extractIdx >= 0) {
            return line.substring(extractIdx + extractPrefix.length).trim().takeIf { it.isNotEmpty() }
        }

        val metadataPrefix = "[Metadata] Adding metadata to \""
        val metadataIdx = line.indexOf(metadataPrefix)
        if (metadataIdx >= 0) {
            val start = metadataIdx + metadataPrefix.length
            val end = line.lastIndexOf('"')
            if (end > start) return line.substring(start, end).trim().takeIf { it.isNotEmpty() }
        }

        val fixupPrefix = "[FixupM4a] Correcting container of \""
        val fixupIdx = line.indexOf(fixupPrefix)
        if (fixupIdx >= 0) {
            val start = fixupIdx + fixupPrefix.length
            val end = line.lastIndexOf('"')
            if (end > start) return line.substring(start, end).trim().takeIf { it.isNotEmpty() }
        }

        val alreadyPrefix = "[download] "
        val alreadySuffix = " has already been downloaded"
        val alreadyIdx = line.indexOf(alreadyPrefix)
        if (alreadyIdx >= 0 && line.endsWith(alreadySuffix)) {
            val start = alreadyIdx + alreadyPrefix.length
            val end = line.length - alreadySuffix.length
            if (end > start) return line.substring(start, end).trim().takeIf { it.isNotEmpty() }
        }

        val dlPrefix = "[download] Destination: "
        val dlIdx = line.indexOf(dlPrefix)
        if (dlIdx >= 0) {
            return line.substring(dlIdx + dlPrefix.length).trim().takeIf { it.isNotEmpty() }
        }

        return null
    }

    /**
     * Si la última ruta capturada aún apunta dentro de `tempDir` (p. ej. antes de `[MoveFiles]`),
     * proyecta la ruta relativa exacta hacia `homeDir` para recuperar el archivo final sin heurísticas.
     */
    fun remapTempPathToHome(capturedPath: String, tempDir: String, homeDir: String): String? {
        val normCaptured = capturedPath.replace('\\', '/')
        val normTemp = tempDir.replace('\\', '/').trimEnd('/') + "/"
        val normHome = homeDir.replace('\\', '/').trimEnd('/')
        if (!normCaptured.startsWith(normTemp, ignoreCase = true)) return null
        val relative = normCaptured.substring(normTemp.length).trimStart('/')
        if (relative.isEmpty()) return null
        return "$normHome/$relative"
    }
}
