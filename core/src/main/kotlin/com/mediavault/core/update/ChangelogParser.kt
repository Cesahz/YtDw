package com.mediavault.core.update

data class ChangelogSection(
    val heading: String,
    val items: List<String>
)

data class ChangelogEntry(
    val versionTag: String,
    val semVer: SemanticVersion,
    val title: String,
    val summary: String,
    val sections: List<ChangelogSection>
)

/**
 * Parsea notas de versión en Markdown (`docs/releases/vX.Y.Z.md`) en tarjetas estructuradas
 * ordenadas de la versión más reciente a la más antigua.
 */
object ChangelogParser {

    fun parseSingle(fileName: String, markdown: String): ChangelogEntry? {
        val baseTag = fileName.removeSuffix(".md").trim()
        val semVer = SemanticVersion.parse(baseTag) ?: return null

        var title = "YtDw $baseTag"
        val summaryLines = mutableListOf<String>()
        val sections = mutableListOf<ChangelogSection>()
        var currentHeading: String? = null
        val currentItems = mutableListOf<String>()

        fun flushSection() {
            val h = currentHeading ?: return
            if (currentItems.isNotEmpty()) {
                sections += ChangelogSection(h, currentItems.toList())
                currentItems.clear()
            }
        }

        for (raw in markdown.lineSequence()) {
            val line = raw.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("# ") -> {
                    title = cleanMarkdown(line.removePrefix("# "))
                }
                line.startsWith("## ") -> {
                    flushSection()
                    currentHeading = cleanMarkdown(line.removePrefix("## "))
                }
                line.startsWith("- ") || line.startsWith("* ") -> {
                    val text = cleanMarkdown(line.drop(2))
                    if (text.isNotEmpty()) {
                        if (currentHeading == null) currentHeading = "Cambios"
                        currentItems += text
                    }
                }
                Regex("""^\d+\.\s+.*""").matches(line) -> {
                    val text = cleanMarkdown(line.replaceFirst(Regex("""^\d+\.\s+"""), ""))
                    if (text.isNotEmpty()) {
                        if (currentHeading == null) currentHeading = "Detalles"
                        currentItems += text
                    }
                }
                currentHeading == null -> {
                    summaryLines += cleanMarkdown(line)
                }
            }
        }
        flushSection()

        return ChangelogEntry(
            versionTag = if (baseTag.startsWith("v", ignoreCase = true)) baseTag else "v$baseTag",
            semVer = semVer,
            title = title,
            summary = summaryLines.joinToString(" "),
            sections = sections
        )
    }

    fun parseAll(filesByName: Map<String, String>): List<ChangelogEntry> {
        return filesByName.entries
            .mapNotNull { (name, content) -> parseSingle(name, content) }
            .sortedByDescending { it.semVer }
    }

    private fun cleanMarkdown(raw: String): String =
        raw.replace("**", "")
            .replace("__", "")
            .replace("`", "")
            .replace("*", "")
            .trim()
}
