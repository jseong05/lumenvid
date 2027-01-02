package com.lumenvid.app.ui

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lumenvid.app.R
import com.lumenvid.domain.model.Profile
import com.lumenvid.domain.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * ARCH-03: UI state for the Profile Picker screen. Loading is only shown when no
 * data exists yet (first load / retry); an existing list stays visible while a
 * background reload runs.
 */
sealed interface ProfilePickerUiState {
    data object Loading : ProfilePickerUiState
    data class Success(val profiles: List<Profile>) : ProfilePickerUiState
    data class Error(@StringRes val messageRes: Int) : ProfilePickerUiState
}

/**
 * ARCH-01/02: Composables no longer touch ProfileRepository directly — all
 * profile operations go through this Hilt ViewModel and are exposed as StateFlow.
 * ARCH-04: every repository call is wrapped; CancellationException is always
 * rethrown (never swallowed — that would break structured concurrency), any other
 * failure maps to a user-facing Error state instead of crashing or vanishing.
 */
@HiltViewModel
class ProfilePickerViewModel @Inject constructor(
    private val repository: ProfileRepository,
    private val themeController: ThemeController
) : ViewModel() {

    private val _uiState = MutableStateFlow<ProfilePickerUiState>(ProfilePickerUiState.Loading)
    val uiState: StateFlow<ProfilePickerUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            if (_uiState.value !is ProfilePickerUiState.Success) {
                _uiState.value = ProfilePickerUiState.Loading
            }
            _uiState.value = try {
                ProfilePickerUiState.Success(repository.getAllProfiles())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to load profiles", e)
                ProfilePickerUiState.Error(R.string.error_generic)
            }
        }
    }

    /** DATA-06 wiring: navigation only happens through onSuccess. */
    fun activateProfile(id: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            val result = try {
                repository.setActiveProfile(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to activate profile $id", e)
                Result.failure(e)
            }
            result.onSuccess {
                applyProfileTheme(id)
                onSuccess()
            }.onFailure {
                _uiState.value = ProfilePickerUiState.Error(R.string.error_generic)
            }
        }
    }

    fun saveProfile(profile: Profile, onDone: () -> Unit) {
        viewModelScope.launch {
            try {
                repository.saveProfile(profile)
                load()
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to save profile", e)
                _uiState.value = ProfilePickerUiState.Error(R.string.error_generic)
            }
        }
    }

    fun deleteProfile(id: String) {
        viewModelScope.launch {
            try {
                repository.deleteProfile(id)
                load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to delete profile $id", e)
                _uiState.value = ProfilePickerUiState.Error(R.string.error_generic)
            }
        }
    }

    /** ARCH-06: align the global theme with the profile being opened (best-effort). */
    private suspend fun applyProfileTheme(profileId: String) {
        try {
            val dark = repository.readPreference(profileId, DARK_MODE_KEY, "") == "true"
            themeController.setDarkTheme(dark)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read theme preference for $profileId", e)
        }
    }

    private companion object {
        const val TAG = "ProfilePickerVM"
        const val DARK_MODE_KEY = "dark_mode"
    }
}
