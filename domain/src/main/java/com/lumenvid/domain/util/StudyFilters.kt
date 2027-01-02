package com.lumenvid.domain.util

/**
 * Phase 4: pure helpers for the study-focused experience.
 */
object DurationParser {

    /** Matches ISO-8601 durations as used by YouTube: PT4M13S, PT1H2M3S, P1DT2H, PT90S. */
    private val pattern = Regex(
        """^P(?:(\d+)D)?T?(?:(\d+)H)?(?:(\d+)M)?(?:(\d+(?:\.\d+)?)S)?$"""
    )

    /** @return total seconds, or null for null/blank/unparseable input. */
    fun parseIso8601Seconds(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val match = pattern.matchEntire(raw.trim()) ?: return null
        val (days, hours, minutes, seconds) = match.destructured
        if (days.isEmpty() && hours.isEmpty() && minutes.isEmpty() && seconds.isEmpty()) {
            return null // a bare "P" or "PT" carries no duration
        }
        val d = days.toLongOrNull() ?: 0L
        val h = hours.toLongOrNull() ?: 0L
        val m = minutes.toLongOrNull() ?: 0L
        val s = (seconds.toDoubleOrNull() ?: 0.0).toLong() // fractional seconds floored
        return ((d * 24 + h) * 60 + m) * 60 + s
    }
}

/**
 * The "Indirect Shorts filter". HONEST LABEL: this is a HEURISTIC, not a
 * guarantee — a video counts as a likely Short when the title is tagged
 * "#shorts" (case-insensitive) OR the known duration is <= 60 s. Without a
 * duration only the title heuristic applies.
 */
object ShortsFilter {

    const val MAX_SHORT_SECONDS = 60L

    fun isLikelyShort(title: String, durationSeconds: Long?): Boolean {
        if (title.contains("#shorts", ignoreCase = true)) return true
        val duration = durationSeconds ?: return false
        return duration in 0..MAX_SHORT_SECONDS
    }
}
