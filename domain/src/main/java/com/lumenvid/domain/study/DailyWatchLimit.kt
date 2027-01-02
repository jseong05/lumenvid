package com.lumenvid.domain.study

import java.time.Instant

/**
 * Phase 6: pure daily watch-limit math (PROFILE-05 friendly — the caller passes
 * the per-profile watched seconds; this object holds no state).
 *
 * GENTLE by design: the UI shows a soft suggestion when [DailyLimitStatus.limitReached]
 * is true; playback is never force-stopped.
 */
data class DailyLimitStatus(
    val limitMinutes: Int,
    val watchedMinutes: Int,
    /** Null = the limit is disabled (limitMinutes <= 0). */
    val remainingMinutes: Int?
) {
    val enabled: Boolean get() = limitMinutes > 0
    val limitReached: Boolean get() = enabled && watchedMinutes >= limitMinutes
}

object DailyWatchLimit {

    /**
     * UTC day key ("2027-01-02"). UTC keeps the key stable across device
     * timezone changes and is trivial to unit-test; the exact "day" boundary is
     * a heuristic for a gentle limit, not an accounting requirement.
     */
    fun dayKey(epochMillis: Long): String = Instant.ofEpochMilli(epochMillis).toString().take(10)

    /** limitMinutes <= 0 disables the feature entirely. */
    fun status(watchedSecondsToday: Int, limitMinutes: Int): DailyLimitStatus {
        val watchedMinutes = (watchedSecondsToday.coerceAtLeast(0)) / 60
        return if (limitMinutes <= 0) {
            DailyLimitStatus(
                limitMinutes = limitMinutes,
                watchedMinutes = watchedMinutes,
                remainingMinutes = null
            )
        } else {
            DailyLimitStatus(
                limitMinutes = limitMinutes,
                watchedMinutes = watchedMinutes,
                remainingMinutes = (limitMinutes - watchedMinutes).coerceAtLeast(0)
            )
        }
    }
}
