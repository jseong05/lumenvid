package com.lumenvid.data.remote

import com.lumenvid.domain.model.YouTubeError
import com.lumenvid.domain.model.YouTubePage
import com.lumenvid.domain.model.YouTubeResult
import com.lumenvid.domain.model.YouTubeVideo
import com.lumenvid.domain.repository.YouTubeApiKeyProvider
import com.lumenvid.domain.repository.YouTubeRepository
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Phase 4: official YouTube Data API v3 client over HttpURLConnection (zero
 * extra dependencies). COMPLIANCE: official API only — no scraping, no stream
 * extraction, no ad blocking, no offline downloading.
 *
 * Quota note: one search costs ~100 units; the follow-up videos.list for
 * durations costs 1 unit per call (single batched call per page).
 */
@Singleton
class YouTubeRepositoryImpl @Inject constructor(
    private val apiKeyProvider: YouTubeApiKeyProvider
) : YouTubeRepository {

    override suspend fun searchVideos(query: String, pageToken: String?): YouTubeResult {
        val apiKey = try {
            apiKeyProvider.getApiKey().trim()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return YouTubeResult.Failure(YouTubeError.NetworkError(e.message))
        }
        if (apiKey.isEmpty()) {
            // Clean, user-presentable state — never a crash.
            return YouTubeResult.Failure(YouTubeError.MissingApiKey)
        }
        if (query.isBlank()) {
            return YouTubeResult.Success(YouTubePage(emptyList(), null))
        }

        return try {
            withContext(Dispatchers.IO) {
                val searchUrl = buildString {
                    append("https://www.googleapis.com/youtube/v3/search")
                    append("?part=snippet&type=video&maxResults=25")
                    append("&q=").append(urlEncode(query))
                    append("&key=").append(urlEncode(apiKey))
                    if (!pageToken.isNullOrBlank()) {
                        append("&pageToken=").append(urlEncode(pageToken))
                    }
                }
                val (searchCode, searchBody) = httpGet(searchUrl)
                if (searchCode != HTTP_OK) {
                    return@withContext YouTubeResult.Failure(mapHttpError(searchCode, searchBody))
                }
                val page = YouTubeJsonParser.parseSearchResponse(searchBody)

                // Batched duration lookup; duration-less results are still shown.
                val durations = fetchDurations(apiKey, page.videos)

                YouTubeResult.Success(
                    YouTubePage(
                        videos = page.videos.map { video ->
                            video.copy(durationSeconds = durations[video.videoId])
                        },
                        nextPageToken = page.nextPageToken
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            YouTubeResult.Failure(YouTubeError.NetworkError(e.message))
        } catch (e: Exception) {
            YouTubeResult.Failure(YouTubeError.ApiError(code = -1, message = e.message))
        }
    }

    private suspend fun fetchDurations(
        apiKey: String,
        videos: List<YouTubeVideo>
    ): Map<String, Long> {
        val ids = videos.map { it.videoId }.take(MAX_DURATION_LOOKUP)
        if (ids.isEmpty()) return emptyMap()
        return try {
            val url = buildString {
                append("https://www.googleapis.com/youtube/v3/videos")
                append("?part=contentDetails&id=").append(urlEncode(ids.joinToString(",")))
                append("&key=").append(urlEncode(apiKey))
            }
            val (code, body) = httpGet(url)
            if (code == HTTP_OK) {
                YouTubeJsonParser.parseVideoDurations(body)
            } else {
                emptyMap()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyMap() // durations are best-effort
        }
    }

    private fun mapHttpError(code: Int, body: String): YouTubeError {
        val parsed = YouTubeJsonParser.parseError(body)
        val reason = parsed?.second
        val message = parsed?.third
        return when {
            code == 403 && reason in QUOTA_REASONS -> YouTubeError.QuotaExceeded
            code == 400 && reason == "keyInvalid" ->
                YouTubeError.ApiError(400, "Invalid YouTube API key")
            else -> YouTubeError.ApiError(code, message ?: reason)
        }
    }

    private fun urlEncode(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8")

    /** Blocking HTTP GET; runs on Dispatchers.IO via the caller. */
    private fun httpGet(url: String): Pair<Int, String> {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            requestMethod = "GET"
        }
        try {
            val code = connection.responseCode
            val stream = if (code in HTTP_OK..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            return code to body
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val HTTP_OK = 200
        const val MAX_DURATION_LOOKUP = 25
        val QUOTA_REASONS = setOf("quotaExceeded", "dailyLimitExceeded", "rateLimitExceeded")
    }
}
