package com.lumenvid.domain.playback

/**
 * Phase 7: pure bookkeeping for the local player queue (no Android types — the
 * MediaController holds the real playlist; this tracks the UI-side index math
 * and guards prev/next bounds). URIs are plain strings here.
 */
data class LocalQueueState(
    val uris: List<String> = emptyList(),
    /** -1 = nothing active (empty queue). */
    val activeIndex: Int = -1
)

object LocalQueue {

    /** Appends URIs. An empty queue starts playback at index 0. */
    fun append(state: LocalQueueState, newUris: List<String>): LocalQueueState {
        if (newUris.isEmpty()) return state
        val merged = state.uris + newUris
        return if (state.uris.isEmpty()) {
            state.copy(uris = merged, activeIndex = 0)
        } else {
            state.copy(uris = merged)
        }
    }

    /**
     * Removes [index]. Active index shifts when the removed item is before the
     * active one; removing the active item keeps the position (now holding the
     * next track) clamped to the new size. Out-of-bounds is a no-op.
     */
    fun remove(state: LocalQueueState, index: Int): LocalQueueState {
        if (index < 0 || index >= state.uris.size) return state
        val remaining = state.uris.filterIndexed { i, _ -> i != index }
        val active = when {
            remaining.isEmpty() -> -1
            index < state.activeIndex -> state.activeIndex - 1
            index == state.activeIndex -> index.coerceAtMost(remaining.size - 1)
            else -> state.activeIndex
        }
        return state.copy(uris = remaining, activeIndex = active)
    }

    /** Bounds-checked jump; out-of-range index is a no-op. */
    fun setActive(state: LocalQueueState, index: Int): LocalQueueState {
        if (index < 0 || index >= state.uris.size) return state
        return state.copy(activeIndex = index)
    }

    /** Previous track index, or null when already at (or before) the start. */
    fun previous(state: LocalQueueState): Int? {
        if (state.activeIndex <= 0) return null
        return state.activeIndex - 1
    }

    /** Next track index, or null when at the end / queue empty. */
    fun next(state: LocalQueueState): Int? {
        if (state.activeIndex < 0) return null
        val next = state.activeIndex + 1
        return if (next < state.uris.size) next else null
    }
}
