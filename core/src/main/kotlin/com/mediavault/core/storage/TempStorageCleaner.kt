package com.mediavault.core.storage

import java.io.File

data class CleanupSummary(
    val deletedFiles: Int,
    val freedBytes: Long
)

/**
 * Política pura de limpieza de residuos temporales (`.tmp/`, APKs antiguos de actualización)
 * sin dependencias de Android.
 */
object TempStorageCleaner {

    /**
     * Elimina archivos dentro de [dir] cuya antigüedad supere [maxAgeMillis] (0 = borrar todo).
     * Respeta archivos ocultos de control como `.nomedia`.
     */
    fun cleanDirectory(
        dir: File,
        nowMillis: Long = System.currentTimeMillis(),
        maxAgeMillis: Long = 0L
    ): CleanupSummary {
        if (!dir.isDirectory) return CleanupSummary(0, 0L)
        var count = 0
        var bytes = 0L

        fun walk(node: File) {
            val children = node.listFiles() ?: return
            for (child in children) {
                if (child.name == ".nomedia") continue
                if (child.isDirectory) {
                    walk(child)
                    val remaining = child.listFiles()
                    if (remaining == null || remaining.isEmpty()) {
                        child.delete()
                    }
                } else if (child.isFile) {
                    val age = (nowMillis - child.lastModified()).coerceAtLeast(0L)
                    if (maxAgeMillis <= 0L || age >= maxAgeMillis) {
                        val size = child.length()
                        if (child.delete()) {
                            count++
                            bytes += size
                        }
                    }
                }
            }
        }

        walk(dir)
        return CleanupSummary(count, bytes)
    }

    fun calculateSizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return if (dir.name == ".nomedia") 0L else dir.length()
        var total = 0L
        dir.listFiles()?.forEach { child ->
            total += calculateSizeBytes(child)
        }
        return total
    }
}
