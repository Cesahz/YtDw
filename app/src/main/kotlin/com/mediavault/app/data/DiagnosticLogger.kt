package com.mediavault.app.data

import android.content.Context
import android.os.Build
import com.mediavault.app.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Registro rotativo local de diagnóstico (~200 KB máx.) sin telemetría ni datos personales.
 * Permite exportar un archivo `.txt` limpio desde Acerca de YtDw para reportar fallos técnicos.
 */
class DiagnosticLogger(private val context: Context) {

    private val lock = Any()
    private val logFile: File by lazy {
        File(File(context.filesDir, "logs").apply { mkdirs() }, "ytdw_diagnostics.log")
    }

    fun log(category: String, message: String, throwable: Throwable? = null) {
        synchronized(lock) {
            runCatching {
                val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val cleanMsg = message.replace('\n', ' ').trim().take(500)
                val errDetail = throwable?.let { " | ${it::class.java.simpleName}: ${it.message?.take(240)}" }.orEmpty()
                logFile.appendText("[$ts] [v${BuildConfig.VERSION_NAME}] [$category] $cleanMsg$errDetail\n", Charsets.UTF_8)
                trimIfOversized()
            }
        }
    }

    fun entryCount(): Int = synchronized(lock) {
        if (!logFile.isFile) return 0
        runCatching { logFile.readLines(Charsets.UTF_8).count { it.isNotBlank() } }.getOrDefault(0)
    }

    fun clear(): Boolean = synchronized(lock) {
        runCatching {
            if (logFile.isFile) {
                logFile.writeText("", Charsets.UTF_8)
            }
            true
        }.getOrDefault(false)
    }

    fun buildExportFile(ytdlpVersion: String): File {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val out = File(exportsDir, "ytdw_diagnostic_report.txt")
        val header = buildString {
            appendLine("=== Reporte de diagnóstico YtDw ===")
            appendLine("Aplicación: YtDw v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Motor yt-dlp: $ytdlpVersion")
            appendLine("Android: API ${Build.VERSION.SDK_INT} (release ${Build.VERSION.RELEASE})")
            appendLine("Generado: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
            appendLine("Nota: Este reporte no contiene historial de búsqueda ni datos personales.")
            appendLine("===================================")
            appendLine()
        }
        val body = synchronized(lock) {
            if (logFile.isFile) {
                runCatching { logFile.readText(Charsets.UTF_8) }.getOrDefault("")
            } else {
                ""
            }
        }
        out.writeText(
            header + body.ifBlank { "(Sin errores técnicos registrados hasta el momento.)\n" },
            Charsets.UTF_8
        )
        return out
    }

    private fun trimIfOversized() {
        if (!logFile.isFile) return
        val lines = runCatching { logFile.readLines(Charsets.UTF_8) }.getOrDefault(emptyList())
        if (lines.size > MAX_LOG_LINES) {
            val kept = lines.takeLast(MAX_LOG_LINES)
            logFile.writeText(kept.joinToString("\n") + "\n", Charsets.UTF_8)
        }
        if (logFile.length() > MAX_LOG_BYTES) {
            val currentLines = runCatching { logFile.readLines(Charsets.UTF_8) }.getOrDefault(emptyList())
            if (currentLines.size > 40) {
                val kept = currentLines.takeLast(currentLines.size / 2)
                logFile.writeText(kept.joinToString("\n") + "\n", Charsets.UTF_8)
            }
        }
    }

    companion object {
        private const val MAX_LOG_BYTES = 200L * 1024L
        private const val MAX_LOG_LINES = 200
    }
}
