package com.lumenvid.app.ui

import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lumenvid.app.R
import com.lumenvid.app.backup.BackupFileStore
import com.lumenvid.domain.model.Profile
import com.lumenvid.domain.model.ProfileMode
import com.lumenvid.domain.repository.PinVerifyResult
import com.lumenvid.domain.repository.ProfileContentRepository
import com.lumenvid.domain.repository.YouTubeApiKeyProvider
import com.lumenvid.domain.repository.ProfileBackupRepository
import com.lumenvid.domain.repository.ProfileLockRepository
import com.lumenvid.domain.repository.ProfileRepository
import com.lumenvid.domain.repository.RestoreResult
import com.lumenvid.domain.security.PinHasher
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
    private val lockRepository: ProfileLockRepository,
    private val backupRepository: ProfileBackupRepository,
    private val backupFileStore: BackupFileStore,
    private val contentRepository: ProfileContentRepository,
    private val youTubeApiKeyProvider: YouTubeApiKeyProvider,
    private val themeController: ThemeController
) : ViewModel() {

    /** ARCH-05: missing/blank route arg degrades to ProfileNotFound, never crashes. */
    val profileId: String = savedStateHandle.get<String>(PROFILE_ID_KEY).orEmpty()

    private val _uiState = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    /** UI-01: selected tab survives rotation AND process death via SavedStateHandle. */
    val selectedTab: StateFlow<Int> = savedStateHandle.getStateFlow(SELECTED_TAB_KEY, 0)

    /** Transient PIN/backup feedback for the Settings tab (auto-cleared by UI). */
    private val _actionMessage = MutableStateFlow<UiMessage?>(null)
    val actionMessage: StateFlow<UiMessage?> = _actionMessage.asStateFlow()

    // ---- Phase 7: profile mode (per-profile DataStore) ----
    // MUST be declared BEFORE the init block below: Kotlin runs initializers in
    // declaration order, and with Dispatchers.Main.immediate the coroutine
    // launched by loadProfileMode() can start executing inline during
    // construction — assigning a not-yet-initialized _profileMode caused an NPE
    // crash on entering Home (device-confirmed).
    private val _profileMode = MutableStateFlow(ProfileMode.GENERAL)
    val profileMode: StateFlow<ProfileMode> = _profileMode.asStateFlow()

    init {
        load()
        loadProfileMode()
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

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    // ---- Phase 4: YouTube API key (per-device, never logged/exported) ----

    /** null = not loaded yet, true = key stored, false = no key. */
    private val _apiKeyPresent = MutableStateFlow<Boolean?>(null)
    val apiKeyPresent: StateFlow<Boolean?> = _apiKeyPresent.asStateFlow()

    fun loadApiKeyState() {
        viewModelScope.launch {
            _apiKeyPresent.value = try {
                youTubeApiKeyProvider.getApiKey().isNotBlank()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "loadApiKeyState failed", e)
                false
            }
        }
    }

    fun saveApiKey(key: String) {
        val trimmed = key.trim()
        viewModelScope.launch {
            try {
                if (trimmed.isEmpty()) {
                    youTubeApiKeyProvider.clearApiKey()
                    _actionMessage.value = UiMessage(R.string.api_key_cleared)
                } else {
                    youTubeApiKeyProvider.saveApiKey(trimmed)
                    _actionMessage.value = UiMessage(R.string.api_key_saved)
                }
                _apiKeyPresent.value = trimmed.isNotEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "saveApiKey failed", e)
                _actionMessage.value = UiMessage(R.string.error_generic)
            }
        }
    }

    fun clearApiKey() {
        viewModelScope.launch {
            try {
                youTubeApiKeyProvider.clearApiKey()
                _apiKeyPresent.value = false
                _actionMessage.value = UiMessage(R.string.api_key_cleared)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "clearApiKey failed", e)
                _actionMessage.value = UiMessage(R.string.error_generic)
            }
        }
    }

    // ---- Phase 7: profile mode (per-profile DataStore) ----

    fun loadProfileMode() {
        viewModelScope.launch {
            try {
                _profileMode.value = contentRepository.getProfileMode(profileId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "loadProfileMode failed", e)
                _profileMode.value = ProfileMode.GENERAL
            }
        }
    }

    fun setProfileMode(mode: ProfileMode) {
        _profileMode.value = mode
        viewModelScope.launch {
            try {
                contentRepository.setProfileMode(profileId, mode)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "setProfileMode failed", e)
                _actionMessage.value = UiMessage(R.string.error_generic)
            }
        }
    }

    // ---- Phase 4: study preferences (per-profile) ----

    private val _recommendationsEnabled = MutableStateFlow(false)
    val recommendationsEnabled: StateFlow<Boolean> = _recommendationsEnabled.asStateFlow()

    private val _shortsFilterEnabled = MutableStateFlow(false)
    val shortsFilterEnabled: StateFlow<Boolean> = _shortsFilterEnabled.asStateFlow()

    fun loadStudyPreferences() {
        viewModelScope.launch {
            try {
                _recommendationsEnabled.value =
                    contentRepository.isRecommendationsEnabled(profileId)
                _shortsFilterEnabled.value = contentRepository.isShortsFilterEnabled(profileId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "loadStudyPreferences failed", e)
            }
        }
    }

    fun setRecommendationsEnabled(enabled: Boolean) {
        _recommendationsEnabled.value = enabled
        viewModelScope.launch {
            try {
                contentRepository.setRecommendationsEnabled(profileId, enabled)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "setRecommendationsEnabled failed", e)
                _actionMessage.value = UiMessage(R.string.error_generic)
            }
        }
    }

    fun setShortsFilterEnabled(enabled: Boolean) {
        _shortsFilterEnabled.value = enabled
        viewModelScope.launch {
            try {
                contentRepository.setShortsFilterEnabled(profileId, enabled)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "setShortsFilterEnabled failed", e)
                _actionMessage.value = UiMessage(R.string.error_generic)
            }
        }
    }

    // ---- PROFILE-04: PIN management (Settings tab) ----

    /** Validates format + confirmation locally, then persists the hash. */
    fun setPin(pin: String, confirm: String) {
        if (!validateNewPin(pin, confirm)) return
        viewModelScope.launch {
            val result = try {
                lockRepository.setPin(profileId, pin)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "setPin failed", e)
                null
            }
            when {
                result == null -> _actionMessage.value = UiMessage(R.string.pin_error)
                result.isSuccess -> {
                    load()
                    _actionMessage.value = UiMessage(R.string.pin_set_success)
                }
                else -> _actionMessage.value = UiMessage(R.string.pin_error)
            }
        }
    }

    fun changePin(currentPin: String, newPin: String, confirm: String) {
        if (!validateNewPin(newPin, confirm)) return
        viewModelScope.launch {
            val result = try {
                lockRepository.changePin(profileId, currentPin, newPin)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "changePin failed", e)
                null
            }
            handlePinResult(result)
        }
    }

    fun removePin(currentPin: String) {
        viewModelScope.launch {
            val result = try {
                lockRepository.removePin(profileId, currentPin)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "removePin failed", e)
                null
            }
            if (result is PinVerifyResult.Success) {
                load()
                _actionMessage.value = UiMessage(R.string.pin_removed)
            } else {
                handlePinResult(result)
            }
        }
    }

    private fun validateNewPin(pin: String, confirm: String): Boolean {
        if (!PinHasher.isValidPinFormat(pin)) {
            _actionMessage.value = UiMessage(R.string.pin_invalid_format)
            return false
        }
        if (pin != confirm) {
            _actionMessage.value = UiMessage(R.string.pin_mismatch)
            return false
        }
        return true
    }

    private suspend fun handlePinResult(result: PinVerifyResult?) {
        _actionMessage.value = when (result) {
            PinVerifyResult.Success -> UiMessage(R.string.pin_changed)
            is PinVerifyResult.WrongPin ->
                UiMessage(R.string.pin_wrong, result.attemptsRemaining)
            is PinVerifyResult.LockedOut ->
                UiMessage(R.string.pin_locked_out, (result.retryAfterMs / 1000).toInt() + 1)
            PinVerifyResult.InvalidNewPin -> UiMessage(R.string.pin_invalid_format)
            PinVerifyResult.NoPinSet -> UiMessage(R.string.pin_error)
            null -> UiMessage(R.string.pin_error)
        }
    }

    // ---- Phase 3 Part 2: profile backup export/import (SAF) ----

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val json = backupRepository.createBackupJson(profileId)
                _actionMessage.value =
                    if (backupFileStore.write(uri, json)) {
                        UiMessage(R.string.backup_export_success)
                    } else {
                        UiMessage(R.string.backup_export_failed)
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "exportBackup failed", e)
                _actionMessage.value = UiMessage(R.string.backup_export_failed)
            }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            val text = backupFileStore.read(uri)
            if (text == null) {
                _actionMessage.value = UiMessage(R.string.backup_import_failed)
                return@launch
            }
            val result = try {
                backupRepository.restoreBackup(text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "importBackup failed", e)
                null
            }
            _actionMessage.value = when (result) {
                is RestoreResult.Success ->
                    UiMessage(R.string.backup_import_success, result.importedProfiles)
                is RestoreResult.Failure -> UiMessage(R.string.backup_import_failed)
                null -> UiMessage(R.string.backup_import_failed)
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
