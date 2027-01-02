package com.lumenvid.domain.playback

/**
 * Phase 5: A-B loop state, shared by the YouTube (WebView/JS) and local
 * (Media3) players. Pure Kotlin — no player dependencies, unit-testable on CI.
 *
 * Invariants:
 *  - b must be strictly greater than a once both are set.
 *  - Moving A past an existing B releases B (keeps the invariant automatic).
 *  - Setting B without an A is allowed (A can be set afterwards).
 *  - Setting B at or before an existing A is rejected (state unchanged).
 */
data class AbLoopState(
    val aSeconds: Long? = null,
    val bSeconds: Long? = null
) {

    /** True when both anchors exist and the loop is armed. */
    val isActive: Boolean get() = aSeconds != null && bSeconds != null

    /**
     * Sets (or moves) anchor A at [seconds]. A negative value is ignored.
     * If the move invalidates an existing B (b <= a), B is released.
     */
    fun withA(seconds: Long): AbLoopState {
        if (seconds < 0) return this
        val stillValidB = bSeconds?.takeIf { it > seconds }
        return copy(aSeconds = seconds, bSeconds = stillValidB)
    }

    /**
     * Sets anchor B at [seconds]. With no A set, B is stored alone; with an A
     * present, B at or before A is rejected (validate b > a).
     */
    fun withB(seconds: Long): AbLoopState {
        if (seconds < 0) return this
        val a = aSeconds ?: return copy(bSeconds = seconds)
        if (seconds <= a) return this
        return copy(bSeconds = seconds)
    }

    /** Releases both anchors. */
    fun clear(): AbLoopState = AbLoopState()

    /** True when playback reached B and must seek back to A. */
    fun shouldLoop(currentSeconds: Long): Boolean {
        val b = bSeconds ?: return false
        return isActive && currentSeconds >= b
    }
}

/**
 * Playback speed presets shared by both players. Clamped to 0.5x..2.0x so a
 * stray value from persistence/UI can never break a player.
 */
object PlaybackSpeed {

    const val MIN = 0.5f
    const val MAX = 2.0f
    const val DEFAULT = 1.0f

    val PRESETS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

    fun clamp(value: Float): Float = value.coerceIn(MIN, MAX)

    /** Cycles to the next preset (wraps around); clamps unknown values first. */
    fun next(current: Float): Float {
        val clamped = clamp(current)
        val index = PRESETS.indexOfFirst { it == clamped }
        return if (index == -1) {
            PRESETS.first()
        } else {
            PRESETS[(index + 1) % PRESETS.size]
        }
    }

    /** Cycles to the previous preset (wraps around). */
    fun previous(current: Float): Float {
        val clamped = clamp(current)
        val index = PRESETS.indexOfFirst { it == clamped }
        return if (index == -1) {
            PRESETS.last()
        } else {
            PRESETS[(index - 1 + PRESETS.size) % PRESETS.size]
        }
    }
}
