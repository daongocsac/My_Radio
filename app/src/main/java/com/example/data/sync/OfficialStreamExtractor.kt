package com.example.data.sync

import java.net.URI

object OfficialStreamExtractor {

    private val streamUrlRegex = Regex(
        pattern = """https?://[^\s"'<>\\]+?\.(?:m3u8|mp3|aac|pls|m3u)(?:\?[^\s"'<>\\]*)?""",
        option = RegexOption.IGNORE_CASE,
    )

    private val escapedStreamUrlRegex = Regex(
        pattern = """https?:\\/\\/[^\s"'<>]+?\.(?:m3u8|mp3|aac)(?:\?[^\s"'<>]*)?""",
        option = RegexOption.IGNORE_CASE,
    )

    private val rssEnclosureRegex = Regex(
        pattern = """<enclosure[^>]+url=["']([^"']+\.(?:mp3|m4a|aac)(?:\?[^"']*)?)["']""",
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
     * Extracts candidate audio stream URLs from an official website HTML, JS config, or RSS feed.
     * Orders candidates by relevance to [matchHints] (comma-separated tokens).
     */
    fun extractCandidateUrls(
        rawContent: String,
        baseUrl: String,
        matchHints: String = "",
    ): List<String> {
        if (rawContent.isBlank()) return emptyList()

        val found = linkedSetOf<String>()

        // 1. RSS / Podcast enclosure URLs (e.g., VOA Tiếng Việt, RFI, BBC feeds)
        rssEnclosureRegex.findAll(rawContent).forEach { match ->
            normalizeUrl(match.groupValues[1], baseUrl)?.let { found.add(it) }
        }

        // 2. HTML5 <audio src="..."> / <source src="...">
        audioTagSrcRegex.findAll(rawContent).forEach { match ->
            val candidate = normalizeUrl(match.groupValues[1], baseUrl)
            if (candidate != null && isLikelyAudioUrl(candidate)) {
                found.add(candidate)
            }
        }

        // 3. Direct .m3u8 / .mp3 / .aac URLs inside HTML/JS
        streamUrlRegex.findAll(rawContent).forEach { match ->
            normalizeUrl(match.value, baseUrl)?.let { found.add(it) }
        }

        // 4. JSON-escaped URLs (https:\/\/...)
        escapedStreamUrlRegex.findAll(rawContent).forEach { match ->
            val unescaped = match.value.replace("\\/", "/")
            normalizeUrl(unescaped, baseUrl)?.let { found.add(it) }
        }

        val hints = matchHints
            .split(',')
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }

        return found
            .filter { isLikelyAudioUrl(it) }
            .sortedByDescending { url -> scoreCandidate(url, hints) }
    }

    /**
     * Extracts live stream URLs from Radio-Browser API JSON array response.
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
            val lower = unescaped.lowercase()
            if (unescaped.startsWith("http") &&
                !lower.endsWith(".pls") &&
                !lower.endsWith(".m3u")
            ) {
                unescaped
            } else {
                null
            }
        }.toList()
    }

    internal fun isLikelyAudioUrl(url: String): Boolean {
        val lower = url.lowercase()
        if (lower.endsWith(".jpg") || lower.endsWith(".png") || lower.endsWith(".svg") ||
            lower.endsWith(".css") || lower.endsWith(".js")
        ) {
            return false
        }
        return lower.contains(".m3u8") ||
            lower.contains(".mp3") ||
            lower.contains(".aac") ||
            lower.contains(".m4a") ||
            lower.contains("stream") ||
            lower.contains("radio") ||
            lower.contains("icecast") ||
            lower.contains("shoutcast")
    }

    private fun scoreCandidate(url: String, hints: List<String>): Int {
        val lower = url.lowercase()
        var score = 0
        if (lower.contains(".m3u8")) score += 40
        if (lower.contains(".mp3")) score += 30
        if (lower.contains(".aac")) score += 25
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
