package com.lumenvid.domain.study

/**
 * Phase 6: pure Pomodoro-style study timer state machine (no Android, no
 * coroutines — the UI drives [tick] once per second while running).
 *
 * HONEST BEHAVIOR: when a phase completes the timer AUTO-PAUSES at the start
 * of the next phase, so the user consciously starts the break / next focus.
 * This keeps the machine trivially testable and avoids silent background
 * ticking.
 */
enum class StudyPhase { FOCUS, BREAK }

data class StudyTimerState(
    val focusMinutes: Int,
    val breakMinutes: Int,
    val phase: StudyPhase = StudyPhase.FOCUS,
    /** Seconds left in the current phase. */
    val remainingSeconds: Int,
    val running: Boolean = false,
    /** Fully completed FOCUS phases (a break is NOT a completed focus). */
    val completedFocusSessions: Int = 0
)

object StudyTimer {

    const val PRESET_FOCUS_25 = 25
    const val PRESET_BREAK_5 = 5
    const val PRESET_FOCUS_50 = 50
    const val PRESET_BREAK_10 = 10

    /** Factory + custom-preset entry point. Null for non-positive lengths. */
    fun create(focusMinutes: Int, breakMinutes: Int): StudyTimerState? {
        if (focusMinutes <= 0 || breakMinutes <= 0) return null
        return StudyTimerState(
            focusMinutes = focusMinutes,
            breakMinutes = breakMinutes,
            remainingSeconds = focusMinutes * 60
        )
    }

    fun toggleRunning(state: StudyTimerState): StudyTimerState =
        state.copy(running = !state.running)

    /** One second elapsed. No-op while paused; flips phase when it hits zero. */
    fun tick(state: StudyTimerState): StudyTimerState {
        if (!state.running) return state
        val next = state.remainingSeconds - 1
        return when {
            state.phase == StudyPhase.FOCUS && next > 0 ->
                state.copy(remainingSeconds = next)
            state.phase == StudyPhase.FOCUS ->
                state.copy(
                    phase = StudyPhase.BREAK,
                    remainingSeconds = state.breakMinutes * 60,
                    completedFocusSessions = state.completedFocusSessions + 1,
                    running = false
                )
            state.phase == StudyPhase.BREAK && next > 0 ->
                state.copy(remainingSeconds = next)
            else -> // BREAK finished -> fresh FOCUS
                state.copy(
                    phase = StudyPhase.FOCUS,
                    remainingSeconds = state.focusMinutes * 60,
                    running = false
                )
        }
    }

    /** Back to a full FOCUS phase, paused, sessions kept (they really happened). */
    fun reset(state: StudyTimerState): StudyTimerState = state.copy(
        phase = StudyPhase.FOCUS,
        remainingSeconds = state.focusMinutes * 60,
        running = false
    )

    /** m:ss, or h:mm:ss at/above one hour. Never negative. */
    fun formatClock(totalSeconds: Int): String {
        val s = totalSeconds.coerceAtLeast(0)
        val hours = s / 3600
        val minutes = (s % 3600) / 60
        val seconds = s % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }
}
