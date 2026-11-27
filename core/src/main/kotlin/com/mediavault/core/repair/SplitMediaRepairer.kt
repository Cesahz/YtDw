package com.mediavault.core.repair

import java.io.File

data class RepairSummary(
    val mergedCount: Int,
    val errorCount: Int,
    val errors: List<String> = emptyList()
)

fun interface MediaMuxer {
    /**
     * Une [videoFile] y [audioFile] en [outputFile] usando remux (-c copy).
     * Devuelve null si tuvo exito, o un mensaje de error si fallo.
     */
    fun mux(videoFile: File, audioFile: File, outputFile: File): String?
}

/**
 * Escanea en O(F) el arbol de videos buscando pares huerfanos `.f<id>.<ext>`
 * y los une de forma segura: solo elimina los originales si el .mp4 final existe y pesa > 0 bytes.
 */
class SplitMediaRepairer(private val muxer: MediaMuxer) {

    private data class MediaPair(var video: File? = null, var audio: File? = null)

    fun repair(videosRoot: File): RepairSummary {
        if (!videosRoot.isDirectory) {
            return RepairSummary(mergedCount = 0, errorCount = 0)
        }

        val grouped = LinkedHashMap<Pair<File, String>, MediaPair>()
        videosRoot.walkTopDown().forEach { file ->
            if (!file.isFile) return@forEach
            val match = SPLIT_PATTERN.matchEntire(file.name) ?: return@forEach
            val base = match.groupValues[1]
            val ext = match.groupValues[3].lowercase()
            val key = (file.parentFile ?: videosRoot) to base
            val pair = grouped.getOrPut(key) { MediaPair() }

            when {
                ext == "mp4" || (ext in VIDEO_EXTS && pair.video == null) -> pair.video = file
                ext in AUDIO_EXTS -> pair.audio = file
            }
        }

        var merged = 0
        var errorCount = 0
        val errors = mutableListOf<String>()

        for ((key, pair) in grouped) {
            val video = pair.video ?: continue
            val audio = pair.audio ?: continue
            val (dir, base) = key
            val output = File(dir, "$base.mp4")

            if (output.exists() && output.length() > 0L) continue

            val err = muxer.mux(video, audio, output)
            if (err == null && output.isFile && output.length() > 0L) {
                video.delete()
                audio.delete()
                merged++
            } else {
                output.delete()
                errorCount++
                errors += "${base}.mp4: ${err ?: "archivo de salida vacio"}"
            }
        }

        return RepairSummary(mergedCount = merged, errorCount = errorCount, errors = errors)
    }

    companion object {
        private val SPLIT_PATTERN = Regex(
            """^(.+)\.f(\d+)\.(mp4|webm|mkv|m4a|opus)$""",
            RegexOption.IGNORE_CASE
        )
        private val VIDEO_EXTS = setOf("mp4", "webm", "mkv")
        private val AUDIO_EXTS = setOf("m4a", "opus", "webm")
    }
}
