package com.lumenvid.domain.util

import java.net.URI
import java.net.URISyntaxException

/**
 * Pure JVM helper: extract the 11-char YouTube video id from a pasted URL or a
 * bare id, so the embedded IFrame player (and PIP) can be opened with NO Data
 * API key. Anything empty, malformed, or not from a trusted YouTube host
 * returns null — never throws.
 *
 * Supported shapes:
 *  - https://www.youtube.com/watch?v=<id> (extra query params tolerated)
 *  - https://youtu.be/<id>
 *  - https://www.youtube.com/embed/<id> and https://www.youtube.com/shorts/<id>
 *  - a bare 11-char id ([A-Za-z0-9_-]{11})
 */
object YouTubeUrlParser {

    private val videoId = Regex("[A-Za-z0-9_-]{11}")

    private val trustedHosts = setOf(
        "youtube.com",
        "m.youtube.com",
        "music.youtube.com",
        "youtube-nocookie.com",
        "youtu.be"
    )

    /** @return the 11-char video id, or null when the input is invalid / non-YouTube. */
    fun extractVideoId(raw: String): String? {
        val input = raw.trim()
        if (input.isEmpty()) return null

        // Fast path: a bare video id. Ids can never contain '/':?&=. so anything
        // matching the regex here is a plain id, not a URL fragment.
        if (videoId.matches(input)) return input

        // Otherwise it must parse as an http(s) URL; tolerate a missing scheme
        // (browsers/copies often strip it) but reject other schemes outright.
        val normalized = when {
            input.startsWith("http://", ignoreCase = true) ||
                input.startsWith("https://", ignoreCase = true) -> input
            !input.contains("://") -> "https://$input"
            else -> return null
        }
        val uri = try {
            URI(normalized)
        } catch (_: URISyntaxException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }

        val host = uri.host
            ?.lowercase()
            ?.removePrefix("www.")
            ?.removePrefix("m.")
            ?: return null
        if (host !in trustedHosts) return null

        val path = uri.path ?: return null
        return when {
            host == "youtu.be" -> pathSegment(path, 0)
            path == "/watch" -> queryParam(uri.query, "v")?.takeIf(videoId::matches)
            path.startsWith("/embed/") -> pathSegment(path, 1)
            path.startsWith("/shorts/") -> pathSegment(path, 1)
            else -> null
        }
    }

    private fun pathSegment(path: String, index: Int): String? =
        path.trim('/').split('/').getOrNull(index)?.takeIf(videoId::matches)

    private fun queryParam(query: String?, name: String): String? {
        if (query.isNullOrEmpty()) return null
        return query.split('&')
            .firstOrNull { it.substringBefore('=') == name }
            ?.substringAfter('=', "")
            ?.takeUnless { it.isEmpty() }
    }
}
