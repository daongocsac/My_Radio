package com.example.data.sync

import java.net.URI

object OfficialStreamExtractor {

    private val streamUrlRegex = Regex(
        pattern = """https?://[^\s"'<>\\]+?\.(?:m3u8|aac)(?:\?[^\s"'<>\\]*)?""",
        option = RegexOption.IGNORE_CASE,
    )

    private val escapedStreamUrlRegex = Regex(
        pattern = """https?:\\/\\/[^\s"'<>]+?\.(?:m3u8|aac)(?:\?[^\s"'<>]*)?""",
        option = RegexOption.IGNORE_CASE,
    )

    private val audioTagSrcRegex = Regex(
        pattern = """<(?:audio|source)[^>]+src=["']([^"']+)["']""",
        option = RegexOption.IGNORE_CASE,
    )

    private val jsonObjectRegex = Regex("""\{[^{}]*\}""")
    private val lastCheckOkRegex = Regex(""""lastcheckok"\s*:\s*1\b""")
    private val urlResolvedRegex = Regex(""""url_resolved"\s*:\s*"([^"]+)"""")
    private val urlFallbackRegex = Regex(""""url"\s*:\s*"([^"]+)"""")

    /**
     * Extracts candidate LIVE audio stream URLs from an official website HTML or JS config.
     * Excludes static/on-demand .mp3/.m4a files and podcast RSS enclosures.
     * Orders candidates by relevance to [matchHints] (comma-separated tokens).
     */
    fun extractCandidateUrls(
        rawContent: String,
        baseUrl: String,
        matchHints: String = "",
    ): List<String> {
        if (rawContent.isBlank()) return emptyList()

        val found = linkedSetOf<String>()

        // 1. HTML5 <audio src="..."> / <source src="..."> pointing to live streams
        audioTagSrcRegex.findAll(rawContent).forEach { match ->
            val candidate = normalizeUrl(match.groupValues[1], baseUrl)
            if (candidate != null && isLikelyLiveStreamUrl(candidate)) {
                found.add(candidate)
            }
        }

        // 2. Direct .m3u8 / .aac live stream URLs inside HTML/JS
        streamUrlRegex.findAll(rawContent).forEach { match ->
            normalizeUrl(match.value, baseUrl)?.let { found.add(it) }
        }

        // 3. JSON-escaped live stream URLs (https:\/\/...m3u8)
        escapedStreamUrlRegex.findAll(rawContent).forEach { match ->
            val unescaped = match.value.replace("\\/", "/")
            normalizeUrl(unescaped, baseUrl)?.let { found.add(it) }
        }

        val hints = matchHints
            .split(',')
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }

        return found
            .filter { isLikelyLiveStreamUrl(it) }
            .sortedByDescending { url -> scoreCandidate(url, hints) }
    }

    /**
     * Extracts live stream URLs from Radio-Browser API JSON array response,
     * excluding playlist wrappers and static .mp3/.m4a files.
     */
    fun extractFromRadioBrowserJson(jsonBody: String): List<String> {
        if (jsonBody.isBlank()) return emptyList()
        return jsonObjectRegex.findAll(jsonBody).mapNotNull { blockMatch ->
            val block = blockMatch.value
            if (!lastCheckOkRegex.containsMatchIn(block)) return@mapNotNull null
            val resolved = urlResolvedRegex.find(block)?.groupValues?.getOrNull(1)
                ?: urlFallbackRegex.find(block)?.groupValues?.getOrNull(1)
                ?: return@mapNotNull null
            val unescaped = resolved.replace("\\/", "/")
            if (unescaped.startsWith("http") && isLikelyLiveStreamUrl(unescaped)) {
                unescaped
            } else {
                null
            }
        }.sortedByDescending { it.contains(".m3u8", ignoreCase = true) }.toList()
    }

    internal fun isLikelyLiveStreamUrl(url: String): Boolean {
        val pathOnly = url.substringBefore('?').substringBefore('#').lowercase()
        if (pathOnly.endsWith(".mp3") || pathOnly.endsWith(".m4a") ||
            pathOnly.endsWith(".wav") || pathOnly.endsWith(".ogg") ||
            pathOnly.endsWith(".pls") || pathOnly.endsWith(".m3u") ||
            pathOnly.endsWith(".jpg") || pathOnly.endsWith(".png") ||
            pathOnly.endsWith(".svg") || pathOnly.endsWith(".css") ||
            pathOnly.endsWith(".js") || pathOnly.endsWith(".html")
        ) {
            return false
        }
        val lower = url.lowercase()
        return pathOnly.endsWith(".m3u8") ||
            lower.contains(".m3u8") ||
            pathOnly.endsWith(".aac") ||
            lower.contains("icecast") ||
            lower.contains("shoutcast") ||
            lower.contains("bbcmedia") ||
            lower.contains("revma.com") ||
            lower.contains("/live/")
    }

    private fun scoreCandidate(url: String, hints: List<String>): Int {
        val lower = url.lowercase()
        var score = 0
        if (lower.contains(".m3u8")) score += 100
        if (lower.contains(".aac") || lower.contains("revma.com")) score += 60
        if (lower.startsWith("https://")) score += 10
        hints.forEachIndexed { index, hint ->
            if (lower.contains(hint)) {
                score += 100 - (index * 5)
            }
        }
        return score
    }

    private fun normalizeUrl(raw: String, baseUrl: String): String? {
        val trimmed = raw.trim().trimEnd(',', ';', ')', ']')
        if (trimmed.isEmpty()) return null
        return when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> runCatching {
                val base = URI(baseUrl)
                "${base.scheme}://${base.host}$trimmed"
            }.getOrNull()
            else -> null
        }
    }
}
