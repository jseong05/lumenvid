package com.lumenvid.app.ui.study

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lumenvid.domain.repository.ProfileContentRepository
import com.lumenvid.domain.study.DailyLimitStatus
import com.lumenvid.domain.study.DailyWatchLimit
import com.lumenvid.domain.study.StudyTimer
import com.lumenvid.domain.study.StudyTimerState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class StudyUiState(
    val timer: StudyTimerState = StudyTimer.create(StudyTimer.PRESET_FOCUS_25, StudyTimer.PRESET_BREAK_5)!!,
    /** 0 = limit off. */
    val dailyLimitMinutes: Int = 0,
    val watchedMinutesToday: Int = 0,
    val limitInput: String = "",
    val limitSavedMessage: Boolean = false
) {
    val limitStatus: DailyLimitStatus
        get() = DailyWatchLimit.status(watchedMinutesToday * 60, dailyLimitMinutes)
}

/**
 * Phase 6 (UI-02): per-profile study timer (Pomodoro presets 25/5, 50/10,
 * custom) + daily watch limit. Strictly scoped to the profileId from the
 * nav entry's SavedStateHandle.
 */
@HiltViewModel
class StudyViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val contentRepository: ProfileContentRepository
) : ViewModel() {

    val profileId: String = savedStateHandle.get<String>(PROFILE_ID_KEY).orEmpty()

    private val _uiState = MutableStateFlow(StudyUiState())
    val uiState: StateFlow<StudyUiState> = _uiState.asStateFlow()

    init {
        refreshUsage()
        // 1 s ticker; StudyTimer.tick() no-ops while paused.
        viewModelScope.launch {
            while (isActive) {
                delay(1_000)
                _uiState.value = _uiState.value.copy(
                    timer = StudyTimer.tick(_uiState.value.timer)
                )
            }
        }
    }

    fun selectPreset(focusMinutes: Int, breakMinutes: Int) {
        StudyTimer.create(focusMinutes, breakMinutes)?.let { created ->
            _uiState.value = _uiState.value.copy(timer = created)
        }
    }

    fun toggleTimer() {
        _uiState.value = _uiState.value.copy(
            timer = StudyTimer.toggleRunning(_uiState.value.timer)
        )
    }

    fun resetTimer() {
        _uiState.value = _uiState.value.copy(
            timer = StudyTimer.reset(_uiState.value.timer)
        )
    }

    fun onLimitInputChange(value: String) {
        _uiState.value = _uiState.value.copy(limitInput = value, limitSavedMessage = false)
    }

    /** Saves the per-profile daily watch limit; 0 = off. */
    fun saveDailyLimit() {
        val minutes = _uiState.value.limitInput.trim().toIntOrNull()?.coerceAtLeast(0) ?: 0
        viewModelScope.launch {
            try {
                contentRepository.setDailyWatchLimitMinutes(profileId, minutes)
                _uiState.value = _uiState.value.copy(limitSavedMessage = true)
                refreshUsage()
            } catch (_: Exception) {
                // non-fatal
            }
        }
    }

    fun refreshUsage() {
        viewModelScope.launch {
            try {
                val limit = contentRepository.getDailyWatchLimitMinutes(profileId)
                val seconds = contentRepository.getWatchSecondsToday(
                    profileId,
                    DailyWatchLimit.dayKey(System.currentTimeMillis())
                )
                _uiState.value = _uiState.value.copy(
                    dailyLimitMinutes = limit,
                    watchedMinutesToday = seconds / 60
                )
            } catch (_: Exception) {
                // non-fatal
            }
        }
    }

    private companion object {
        const val PROFILE_ID_KEY = "profileId"
    }
}
