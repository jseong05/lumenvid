package com.lumenvid.domain.model

/**
 * Phase 4: YouTube Data API v3 models (domain-pure, no Android types).
 * durationSeconds is null when the API did not return contentDetails.
 */
data class YouTubeVideo(
    val videoId: String,
    val channelId: String? = null,
    val title: String,
    val channelTitle: String,
    val thumbnailUrl: String,
    val durationSeconds: Long? = null
)

data class YouTubePage(
    val videos: List<YouTubeVideo>,
    val nextPageToken: String? = null
)

/**
 * Explicit, user-presentable failure states. Never crashes; MissingApiKey gets
 * its own state so the UI can show a friendly setup prompt.
 */
sealed interface YouTubeError {
    data object MissingApiKey : YouTubeError
    data object QuotaExceeded : YouTubeError
    data class NetworkError(val detail: String? = null) : YouTubeError
    data class ApiError(val code: Int, val message: String? = null) : YouTubeError
}

sealed interface YouTubeResult {
    data class Success(val page: YouTubePage) : YouTubeResult
    data class Failure(val error: YouTubeError) : YouTubeResult
}
