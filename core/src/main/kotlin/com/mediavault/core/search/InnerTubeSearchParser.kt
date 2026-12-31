package com.mediavault.core.search

data class SearchResult(
    val videoId: String,
    val title: String,
    val channelName: String,
    val durationLabel: String,
    val thumbnailUrl: String,
    val url: String = "https://www.youtube.com/watch?v=$videoId",
    val isLive: Boolean = false
)

/**
 * Parser puro sin dependencias externas para respuestas JSON de YouTube InnerTube (/youtubei/v1/search).
 * Extrae videoRenderer evitando anuncios, canales y shorts vacíos.
 */
object InnerTubeSearchParser {

    fun parse(json: String, maxResults: Int = 20): List<SearchResult> {
        if (json.isBlank() || maxResults <= 0) return emptyList()
        val root = runCatching { CoreJsonParser(json).parseValue() }.getOrNull() ?: return emptyList()
        val results = ArrayList<SearchResult>(maxResults)
        val seenIds = HashSet<String>()

        fun traverse(node: Any?) {
            if (results.size >= maxResults || node == null) return
            when (node) {
                is Map<*, *> -> {
                    val renderer = node["videoRenderer"] as? Map<*, *>
                    if (renderer != null) {
                        extractVideoRenderer(renderer)?.let { item ->
                            if (seenIds.add(item.videoId)) {
                                results.add(item)
                            }
                        }
                        if (results.size >= maxResults) return
                    }
                    val lockup = node["lockupViewModel"] as? Map<*, *>
                    if (lockup != null) {
                        extractLockupViewModel(lockup)?.let { item ->
                            if (seenIds.add(item.videoId)) {
                                results.add(item)
                            }
                        }
                        if (results.size >= maxResults) return
                    }
                    for (value in node.values) {
                        if (results.size >= maxResults) break
                        traverse(value)
                    }
                }
                is List<*> -> {
                    for (elem in node) {
                        if (results.size >= maxResults) break
                        traverse(elem)
                    }
                }
            }
        }

        traverse(root)
        return results
    }

    /**
     * Parsea sugerencias de autocompletado de YouTube (`client=firefox&ds=yt`, formato JSON: `["query", ["s1", "s2", ...]]`).
     */
    fun parseSuggestions(json: String, maxSuggestions: Int = 8): List<String> {
        if (json.isBlank() || maxSuggestions <= 0) return emptyList()
        val root = runCatching { CoreJsonParser(json).parseValue() as? List<*> }.getOrNull() ?: return emptyList()
        val list = root.getOrNull(1) as? List<*> ?: return emptyList()
        return list.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
            .distinct()
            .take(maxSuggestions)
    }

    /**
     * Parsea videos relacionados de `/youtubei/v1/next` soportando tanto el formato moderno
     * `lockupViewModel` (YouTube 2025/2026) como el clásico `compactVideoRenderer`.
     */
    fun parseRelatedVideos(
        json: String,
        excludeVideoId: String? = null,
        maxResults: Int = 15
    ): List<SearchResult> {
        if (json.isBlank() || maxResults <= 0) return emptyList()
        val root = runCatching { CoreJsonParser(json).parseValue() }.getOrNull() ?: return emptyList()
        val results = ArrayList<SearchResult>(maxResults)
        val seenIds = HashSet<String>().apply {
            if (!excludeVideoId.isNullOrBlank()) add(excludeVideoId)
        }

        fun traverse(node: Any?) {
            if (results.size >= maxResults || node == null) return
            when (node) {
                is Map<*, *> -> {
                    val lockup = node["lockupViewModel"] as? Map<*, *>
                    if (lockup != null) {
                        extractLockupViewModel(lockup)?.let { item ->
                            if (seenIds.add(item.videoId)) results.add(item)
                        }
                        if (results.size >= maxResults) return
                    }
                    val compact = node["compactVideoRenderer"] as? Map<*, *>
                    if (compact != null) {
                        extractVideoRenderer(compact)?.let { item ->
                            if (seenIds.add(item.videoId)) results.add(item)
                        }
                        if (results.size >= maxResults) return
                    }
                    for (value in node.values) {
                        if (results.size >= maxResults) break
                        traverse(value)
                    }
                }
                is List<*> -> {
                    for (elem in node) {
                        if (results.size >= maxResults) break
                        traverse(elem)
                    }
                }
            }
        }

        traverse(root)
        return results
    }

    private fun extractLockupViewModel(lockup: Map<*, *>): SearchResult? {
        val contentType = (lockup["contentType"] as? String).orEmpty()
        if (contentType.isNotEmpty() && !contentType.contains("VIDEO", ignoreCase = true)) {
            return null
        }
        val videoId = (lockup["contentId"] as? String)?.trim()?.takeIf { it.length == 11 } ?: return null

        val metadata = (lockup["metadata"] as? Map<*, *>)?.get("lockupMetadataViewModel") as? Map<*, *>
            ?: return null
        val title = ((metadata["title"] as? Map<*, *>)?.get("content") as? String)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null

        val rows = ((metadata["metadata"] as? Map<*, *>)
            ?.get("contentMetadataViewModel") as? Map<*, *>)
            ?.get("metadataRows") as? List<*>
        val channel = rows
            ?.firstOrNull()
            ?.let { it as? Map<*, *> }
            ?.get("metadataParts")
            ?.let { it as? List<*> }
            ?.firstOrNull()
            ?.let { it as? Map<*, *> }
            ?.get("text")
            ?.let { it as? Map<*, *> }
            ?.get("content")
            ?.let { it as? String }
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "YouTube"

        val badgeText = findBadgeText(lockup["contentImage"]).orEmpty()
        val isLive = badgeText.equals("EN VIVO", ignoreCase = true) ||
            badgeText.equals("LIVE", ignoreCase = true) ||
            badgeText.equals("DIRECTO", ignoreCase = true)
        val duration = if (isLive) "" else badgeText
        val thumbUrl = findBestThumbnailUrl(lockup["contentImage"])
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

        return SearchResult(
            videoId = videoId,
            title = title,
            channelName = channel,
            durationLabel = duration,
            thumbnailUrl = thumbUrl,
            isLive = isLive
        )
    }

    private fun findBadgeText(node: Any?): String? {
        val durationRegex = Regex("""^\d{1,2}:\d{2}(?::\d{2})?$""")
        var fallbackLive: String? = null
        var firstNonNoise: String? = null

        fun scan(cur: Any?) {
            when (cur) {
                is Map<*, *> -> {
                    val badge = cur["thumbnailBadgeViewModel"] as? Map<*, *>
                    if (badge != null) {
                        val txt = (badge["text"] as? String)?.trim()
                        val style = (badge["badgeStyle"] as? String).orEmpty()
                        if (!txt.isNullOrEmpty()) {
                            if (durationRegex.matches(txt)) {
                                firstNonNoise = txt
                                return
                            }
                            if (style.contains("LIVE", ignoreCase = true) ||
                                txt.equals("LIVE", ignoreCase = true) ||
                                txt.equals("EN VIVO", ignoreCase = true) ||
                                txt.equals("DIRECTO", ignoreCase = true)
                            ) {
                                fallbackLive = txt
                            }
                        }
                    }
                    for (v in cur.values) {
                        if (firstNonNoise != null) return
                        scan(v)
                    }
                }
                is List<*> -> {
                    for (e in cur) {
                        if (firstNonNoise != null) return
                        scan(e)
                    }
                }
            }
        }
        scan(node)
        return firstNonNoise ?: fallbackLive
    }

    private fun findBestThumbnailUrl(node: Any?): String? {
        when (node) {
            is Map<*, *> -> {
                val sources = node["sources"] as? List<*>
                if (sources != null) {
                    val url = sources.mapNotNull { (it as? Map<*, *>)?.get("url") as? String }
                        .lastOrNull { it.startsWith("http") }
                    if (url != null) return url
                }
                for (v in node.values) {
                    findBestThumbnailUrl(v)?.let { return it }
                }
            }
            is List<*> -> {
                for (e in node) {
                    findBestThumbnailUrl(e)?.let { return it }
                }
            }
        }
        return null
    }

    private fun extractVideoRenderer(renderer: Map<*, *>): SearchResult? {
        val videoId = (renderer["videoId"] as? String)?.trim()?.takeIf { it.length == 11 } ?: return null
        val title = extractText(renderer["title"])?.takeIf { it.isNotBlank() } ?: return null
        val channel = extractText(renderer["ownerText"])
            ?: extractText(renderer["longBylineText"])
            ?: extractText(renderer["shortBylineText"])
            ?: "YouTube"
        val duration = extractText(renderer["lengthText"]).orEmpty()
        val isLive = duration.isBlank() && hasLiveBadge(renderer)

        val thumbs = ((renderer["thumbnail"] as? Map<*, *>)?.get("thumbnails") as? List<*>)
            ?.mapNotNull { it as? Map<*, *> }
            .orEmpty()
        val thumbUrl = (thumbs.lastOrNull()?.get("url") as? String)
            ?.trim()
            ?.takeIf { it.startsWith("http") }
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

        return SearchResult(
            videoId = videoId,
            title = title,
            channelName = channel,
            durationLabel = if (isLive) "" else duration,
            thumbnailUrl = thumbUrl,
            isLive = isLive
        )
    }

    private fun hasLiveBadge(renderer: Map<*, *>): Boolean {
        val badges = renderer["badges"] as? List<*>
        if (badges != null) {
            for (entry in badges) {
                val metadataBadge = (entry as? Map<*, *>)?.get("metadataBadgeRenderer") as? Map<*, *> ?: continue
                val style = (metadataBadge["style"] as? String).orEmpty()
                val label = (metadataBadge["label"] as? String).orEmpty()
                if (style.contains("LIVE", ignoreCase = true) ||
                    label.equals("LIVE", ignoreCase = true) ||
                    label.equals("EN VIVO", ignoreCase = true) ||
                    label.equals("DIRECTO", ignoreCase = true)
                ) return true
            }
        }
        val overlays = renderer["thumbnailOverlays"] as? List<*>
        if (overlays != null) {
            for (entry in overlays) {
                val ts = (entry as? Map<*, *>)?.get("thumbnailOverlayTimeStatusRenderer") as? Map<*, *> ?: continue
                val style = (ts["style"] as? String).orEmpty()
                if (style.equals("LIVE", ignoreCase = true)) return true
            }
        }
        return false
    }

    private fun extractText(node: Any?): String? {
        val map = node as? Map<*, *> ?: return null
        (map["simpleText"] as? String)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        val runs = map["runs"] as? List<*> ?: return null
        val joined = runs.mapNotNull { (it as? Map<*, *>)?.get("text") as? String }.joinToString("").trim()
        return joined.takeIf { it.isNotEmpty() }
    }
}

internal class CoreJsonParser(private val src: String) {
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
        idx++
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
            result[key] = parseValue()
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
        idx++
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
        idx++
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
                                src.substring(idx, idx + 4).toIntOrNull(16)?.let { sb.append(it.toChar()) }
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
        } else null
    }

    private fun parseNumber(): Number? {
        val start = idx
        if (idx < src.length && src[idx] == '-') idx++
        while (idx < src.length && (src[idx].isDigit() || src[idx] in ".eE+-")) idx++
        val token = src.substring(start, idx)
        return token.toLongOrNull() ?: token.toDoubleOrNull()
    }

    private fun skipWs() {
        while (idx < src.length && src[idx].isWhitespace()) idx++
    }
}
