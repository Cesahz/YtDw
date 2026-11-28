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

    private fun extractVideoRenderer(renderer: Map<*, *>): SearchResult? {
        val videoId = (renderer["videoId"] as? String)?.trim()?.takeIf { it.length == 11 } ?: return null
        val title = extractText(renderer["title"])?.takeIf { it.isNotBlank() } ?: return null
        val channel = extractText(renderer["ownerText"])
            ?: extractText(renderer["longBylineText"])
            ?: extractText(renderer["shortBylineText"])
            ?: "YouTube"
        val duration = extractText(renderer["lengthText"]).orEmpty()
        val isLive = duration.isBlank()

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
            durationLabel = if (isLive) "EN VIVO" else duration,
            thumbnailUrl = thumbUrl,
            isLive = isLive
        )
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
