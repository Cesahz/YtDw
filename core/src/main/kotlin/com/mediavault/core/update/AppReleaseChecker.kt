package com.mediavault.core.update

/**
 * Representación de versión SemVer 2.0 para comparar lanzamientos de la aplicación.
 * Soporta prefijo 'v' y sufijos pre-release (-alpha.1, -beta.2, -rc.1).
 */
data class SemanticVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: String? = null
) : Comparable<SemanticVersion> {

    override fun compareTo(other: SemanticVersion): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)

        val a = preRelease?.takeIf { it.isNotBlank() }
        val b = other.preRelease?.takeIf { it.isNotBlank() }
        if (a == null && b == null) return 0
        if (a == null) return 1
        if (b == null) return -1

        val aParts = a.split('.')
        val bParts = b.split('.')
        val maxLen = maxOf(aParts.size, bParts.size)
        for (i in 0 until maxLen) {
            if (i >= aParts.size) return -1
            if (i >= bParts.size) return 1
            val p1 = aParts[i]
            val p2 = bParts[i]
            val n1 = p1.toIntOrNull()
            val n2 = p2.toIntOrNull()
            val cmp = when {
                n1 != null && n2 != null -> n1.compareTo(n2)
                n1 != null -> -1
                n2 != null -> 1
                else -> p1.compareTo(p2, ignoreCase = true)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    override fun toString(): String = buildString {
        append("$major.$minor.$patch")
        if (!preRelease.isNullOrBlank()) {
            append("-$preRelease")
        }
    }

    companion object {
        private val SEMVER_REGEX = Regex("""^[vV]?(\d+)\.(\d+)(?:\.(\d+))?(?:-([0-9A-Za-z.-]+))?(?:\+.*)?$""")

        fun parse(raw: String): SemanticVersion? {
            val match = SEMVER_REGEX.matchEntire(raw.trim()) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: return null
            val patch = match.groupValues[3].toIntOrNull() ?: 0
            val pre = match.groupValues[4].takeIf { it.isNotBlank() }
            return SemanticVersion(major, minor, patch, pre)
        }
    }
}

data class DeltaPatchInfo(
    val fromTag: String,
    val fileName: String,
    val downloadUrl: String,
    val sizeBytes: Long
)

data class AppReleaseInfo(
    val tagName: String,
    val version: SemanticVersion,
    val title: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val checksumsUrl: String?,
    val htmlUrl: String,
    val isPrerelease: Boolean,
    val deltaPatches: List<DeltaPatchInfo> = emptyList()
) {
    fun findDeltaForInstalledVersion(installedVersionRaw: String): DeltaPatchInfo? {
        val installed = SemanticVersion.parse(installedVersionRaw) ?: return null
        return deltaPatches.firstOrNull { delta ->
            val fromVer = SemanticVersion.parse(delta.fromTag)
            fromVer != null && fromVer == installed
        }
    }
}

/**
 * Parser determinístico sin dependencias externas para payloads JSON de GitHub Releases API.
 */
object GitHubReleaseParser {

    fun isUpdateAvailable(currentVersionRaw: String, release: AppReleaseInfo): Boolean {
        val current = SemanticVersion.parse(currentVersionRaw) ?: return false
        return release.version > current
    }

    fun isValidRepoSlug(slug: String): Boolean {
        val trimmed = slug.trim()
        return Regex("""^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$""").matches(trimmed)
    }

    fun parseSingleRelease(json: String, preferFoss: Boolean = false): AppReleaseInfo? {
        val obj = JsonMiniParser(json).parseValue() as? Map<*, *> ?: return null
        return mapToRelease(obj, preferFoss = preferFoss)
    }

    fun parseReleaseList(
        json: String,
        includePrereleases: Boolean,
        preferFoss: Boolean = false
    ): AppReleaseInfo? {
        val list = JsonMiniParser(json).parseValue() as? List<*> ?: return null
        val candidates = list.mapNotNull { item ->
            val obj = item as? Map<*, *> ?: return@mapNotNull null
            if (obj["draft"] == true) return@mapNotNull null
            val release = mapToRelease(obj, preferFoss = preferFoss) ?: return@mapNotNull null
            if (!includePrereleases && release.isPrerelease) return@mapNotNull null
            release
        }
        return candidates.maxByOrNull { it.version }
    }

    /**
     * Parser de respaldo para `https://github.com/<owner>/<repo>/releases.atom` (sin límite de API 60/h).
     * Permite detectar actualizaciones y construir los enlaces directos del APK firmado cuando
     * `api.github.com` devuelve HTTP 403 / 429.
     */
    fun parseAtomFeed(
        xml: String,
        repoSlug: String,
        includePrereleases: Boolean,
        preferFoss: Boolean = false
    ): AppReleaseInfo? {
        val cleanSlug = repoSlug.trim()
        if (!isValidRepoSlug(cleanSlug)) return null
        val entryRegex = Regex("""<entry>([\s\S]*?)</entry>""")
        val tagRegex = Regex("""/releases/tag/([^"<\s]+)""")
        val titleRegex = Regex("""<title[^>]*>([\s\S]*?)</title>""")
        val contentRegex = Regex("""<content[^>]*>([\s\S]*?)</content>""")

        val candidates = entryRegex.findAll(xml).mapNotNull { match ->
            val entry = match.groupValues[1]
            val tag = tagRegex.find(entry)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
                ?: return@mapNotNull null
            val version = SemanticVersion.parse(tag) ?: return@mapNotNull null
            val isPre = version.preRelease != null
            if (!includePrereleases && isPre) return@mapNotNull null

            val rawTitle = titleRegex.find(entry)?.groupValues?.get(1)?.trim().orEmpty()
            val title = decodeXmlEntities(rawTitle).ifBlank { "YtDw $tag" }
            val rawContent = contentRegex.find(entry)?.groupValues?.get(1)?.trim().orEmpty()
            val cleanNotes = decodeXmlEntities(rawContent)
                .replace(Regex("""<[^>]+>"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
                .take(400)

            val apkName = if (preferFoss) "YtDw-$tag-foss-arm64-v8a.apk" else "YtDw-$tag-arm64-v8a.apk"
            AppReleaseInfo(
                tagName = tag,
                version = version,
                title = title,
                releaseNotes = cleanNotes,
                apkDownloadUrl = "https://github.com/$cleanSlug/releases/download/$tag/$apkName",
                apkFileName = apkName,
                apkSizeBytes = 0L,
                checksumsUrl = "https://github.com/$cleanSlug/releases/download/$tag/SHA256SUMS.txt",
                htmlUrl = "https://github.com/$cleanSlug/releases/tag/$tag",
                isPrerelease = isPre
            )
        }.toList()

        return candidates.maxByOrNull { it.version }
    }

    private fun decodeXmlEntities(raw: String): String = raw
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")

    private fun mapToRelease(obj: Map<*, *>, preferFoss: Boolean = false): AppReleaseInfo? {
        val tag = (obj["tag_name"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val version = SemanticVersion.parse(tag) ?: return null
        val title = (obj["name"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: tag
        val body = (obj["body"] as? String)?.trim().orEmpty()
        val htmlUrl = (obj["html_url"] as? String)?.trim().orEmpty()
        val isPrerelease = (obj["prerelease"] as? Boolean) ?: (version.preRelease != null)

        val assets = (obj["assets"] as? List<*>)?.mapNotNull { it as? Map<*, *> }.orEmpty()
        val allApkAssets = assets.filter { asset ->
            val name = (asset["name"] as? String).orEmpty()
            name.endsWith(".apk", ignoreCase = true)
        }
        val apkAssets = if (preferFoss) {
            allApkAssets.filter { asset ->
                ((asset["name"] as? String).orEmpty()).contains("-foss", ignoreCase = true)
            }
        } else {
            allApkAssets.filter { asset ->
                !((asset["name"] as? String).orEmpty()).contains("-foss", ignoreCase = true)
            }
        }
        val chosenApk = apkAssets.firstOrNull {
            ((it["name"] as? String).orEmpty()).contains("arm64", ignoreCase = true)
        } ?: apkAssets.firstOrNull() ?: return null

        val apkName = (chosenApk["name"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val apkUrl = (chosenApk["browser_download_url"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val apkSize = (chosenApk["size"] as? Number)?.toLong() ?: 0L

        val checksumsAsset = assets.firstOrNull { asset ->
            val name = (asset["name"] as? String).orEmpty()
            name.equals("SHA256SUMS.txt", ignoreCase = true) || name.equals("SHA2-256SUMS", ignoreCase = true)
        }
        val checksumsUrl = (checksumsAsset?.get("browser_download_url") as? String)?.trim()?.takeIf { it.isNotEmpty() }

        val deltaRegex = if (preferFoss) {
            Regex("""^YtDw-foss-delta-from-([vV]?[0-9A-Za-z._-]+)-to-[vV]?[0-9A-Za-z._-]+\.ydelta$""")
        } else {
            Regex("""^YtDw-delta-from-([vV]?[0-9A-Za-z._-]+)-to-[vV]?[0-9A-Za-z._-]+\.ydelta$""")
        }
        val deltas = assets.mapNotNull { asset ->
            val name = (asset["name"] as? String)?.trim().orEmpty()
            val match = deltaRegex.matchEntire(name) ?: return@mapNotNull null
            val url = (asset["browser_download_url"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val size = (asset["size"] as? Number)?.toLong() ?: 0L
            DeltaPatchInfo(
                fromTag = match.groupValues[1],
                fileName = name,
                downloadUrl = url,
                sizeBytes = size
            )
        }

        return AppReleaseInfo(
            tagName = tag,
            version = version,
            title = title,
            releaseNotes = body,
            apkDownloadUrl = apkUrl,
            apkFileName = apkName,
            apkSizeBytes = apkSize,
            checksumsUrl = checksumsUrl,
            htmlUrl = htmlUrl,
            isPrerelease = isPrerelease,
            deltaPatches = deltas
        )
    }
}

private class JsonMiniParser(private val src: String) {
    private var idx = 0

    fun parseValue(): Any? {
        skipWs()
        if (idx >= src.length) return null
        return when (src[idx]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> parseLiteral("true", true)
            'f' -> parseLiteral("false", false)
            'n' -> parseLiteral("null", null)
            else -> parseNumber()
        }
    }

    private fun parseObject(): Map<String, Any?> {
        idx++ // '{'
        val result = LinkedHashMap<String, Any?>()
        skipWs()
        if (idx < src.length && src[idx] == '}') {
            idx++
            return result
        }
        while (idx < src.length) {
            skipWs()
            if (idx >= src.length || src[idx] != '"') break
            val key = parseString()
            skipWs()
            if (idx >= src.length || src[idx] != ':') break
            idx++
            val value = parseValue()
            result[key] = value
            skipWs()
            if (idx < src.length && src[idx] == ',') {
                idx++
            } else if (idx < src.length && src[idx] == '}') {
                idx++
                break
            } else {
                break
            }
        }
        return result
    }

    private fun parseArray(): List<Any?> {
        idx++ // '['
        val list = ArrayList<Any?>()
        skipWs()
        if (idx < src.length && src[idx] == ']') {
            idx++
            return list
        }
        while (idx < src.length) {
            list.add(parseValue())
            skipWs()
            if (idx < src.length && src[idx] == ',') {
                idx++
            } else if (idx < src.length && src[idx] == ']') {
                idx++
                break
            } else {
                break
            }
        }
        return list
    }

    private fun parseString(): String {
        idx++ // '"'
        val sb = StringBuilder()
        while (idx < src.length) {
            val ch = src[idx++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (idx >= src.length) break
                    when (val esc = src[idx++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (idx + 4 <= src.length) {
                                val hex = src.substring(idx, idx + 4)
                                hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
                                idx += 4
                            }
                        }
                        else -> sb.append(esc)
                    }
                }
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun parseLiteral(expected: String, value: Any?): Any? {
        return if (src.startsWith(expected, idx)) {
            idx += expected.length
            value
        } else {
            null
        }
    }

    private fun parseNumber(): Number? {
        val start = idx
        if (idx < src.length && src[idx] == '-') idx++
        while (idx < src.length && (src[idx].isDigit() || src[idx] in ".eE+-")) {
            idx++
        }
        val token = src.substring(start, idx)
        return token.toLongOrNull() ?: token.toDoubleOrNull()
    }

    private fun skipWs() {
        while (idx < src.length && src[idx].isWhitespace()) idx++
    }
}
