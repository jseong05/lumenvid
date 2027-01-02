package com.lumenvid.app.ui

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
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
 * ARCH-03: UI state for the Home screen. ProfileNotFound is a distinct state so
 * stale/deleted route arguments get a recoverable UI instead of a crash (ARCH-05).
 */
sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Success(val profile: Profile, val isDark: Boolean) : HomeUiState
    data object ProfileNotFound : HomeUiState
    data class Error(@StringRes val messageRes: Int) : HomeUiState
}

/**
 * ARCH-01/02: Home screen operations via Hilt ViewModel + StateFlow. The route
 * argument "home/{profileId}" arrives through SavedStateHandle (hilt-navigation).
 * ARCH-04: DB/DataStore failures are caught (CancellationException rethrown) and
 * surfaced as Error / reverted optimistic updates — never a crash, never silent.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val repository: ProfileRepository,
    private val themeController: ThemeController
) : ViewModel() {

    /** ARCH-05: missing/blank route arg degrades to ProfileNotFound, never crashes. */
    val profileId: String = savedStateHandle.get<String>(PROFILE_ID_KEY).orEmpty()

    private val _uiState = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    /** UI-01: selected tab survives rotation AND process death via SavedStateHandle. */
    val selectedTab: StateFlow<Int> = savedStateHandle.getStateFlow(SELECTED_TAB_KEY, 0)

    init {
        load()
    }

    fun selectTab(index: Int) {
        savedStateHandle[SELECTED_TAB_KEY] = index
    }

    fun load() {
        viewModelScope.launch {
            if (profileId.isBlank()) {
                _uiState.value = HomeUiState.ProfileNotFound
                return@launch
            }
            _uiState.value = try {
                val profile = repository.getProfile(profileId)
                if (profile == null) {
                    HomeUiState.ProfileNotFound
                } else {
                    val dark = repository.readPreference(profileId, DARK_MODE_KEY, "") == "true"
                    // ARCH-06: HomeViewModel owns theme sync so the global theme is
                    // correct right after load (also covers process-death restore).
                    themeController.setDarkTheme(dark)
                    HomeUiState.Success(profile, dark)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to load profile $profileId", e)
                HomeUiState.Error(R.string.error_generic)
            }
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        val current = _uiState.value
        if (current !is HomeUiState.Success || current.isDark == enabled) return
        // Optimistic update: the switch responds instantly...
        _uiState.value = current.copy(isDark = enabled)
        themeController.setDarkTheme(enabled)
        viewModelScope.launch {
            try {
                repository.savePreference(profileId, DARK_MODE_KEY, enabled.toString())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to persist dark mode for $profileId", e)
                // ...ARCH-04: on persistence failure revert instead of crashing or
                // silently pretending the setting was saved. Revert only if the user
                // has not toggled again in the meantime.
                val now = _uiState.value
                if (now is HomeUiState.Success && now.isDark == enabled) {
                    _uiState.value = now.copy(isDark = !enabled)
                    themeController.setDarkTheme(!enabled)
                }
            }
        }
    }

    private companion object {
        const val TAG = "HomeVM"
        const val PROFILE_ID_KEY = "profileId"
        const val SELECTED_TAB_KEY = "selected_tab"
        const val DARK_MODE_KEY = "dark_mode"
    }
}
