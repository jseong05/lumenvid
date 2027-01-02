package com.lumenvid.app.ui

import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lumenvid.app.R
import com.lumenvid.app.backup.BackupFileStore
import com.lumenvid.domain.model.Profile
import com.lumenvid.domain.model.ProfileMode
import com.lumenvid.domain.repository.PinVerifyResult
import com.lumenvid.domain.repository.ProfileBackupRepository
import com.lumenvid.domain.repository.ProfileContentRepository
import com.lumenvid.domain.repository.ProfileLockRepository
import com.lumenvid.domain.repository.ProfileRepository
import com.lumenvid.domain.security.PinHasher
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
 * PROFILE-04: PIN gate shown between "activate profile" and actually entering
 * it. errorArg carries the attempts-remaining or seconds value for the message.
 */
data class PinGateUi(
    val profileId: String,
    val profileName: String,
    @StringRes val errorRes: Int? = null,
    val errorArg: Int? = null,
    val cooldownToken: Long = 0L,
    val cooldownRemainingSec: Int = 0
)

/**
 * ARCH-01/02: Composables no longer touch repositories directly — all profile
 * operations go through this Hilt ViewModel and are exposed as StateFlow.
 * ARCH-04: every repository call is wrapped; CancellationException is always
 * rethrown (never swallowed — that would break structured concurrency), any other
 * failure maps to a user-facing Error state instead of crashing or vanishing.
 */
@HiltViewModel
class ProfilePickerViewModel @Inject constructor(
    private val repository: ProfileRepository,
    private val lockRepository: ProfileLockRepository,
    private val backupRepository: ProfileBackupRepository,
    private val backupFileStore: BackupFileStore,
    private val contentRepository: ProfileContentRepository,
    private val themeController: ThemeController
) : ViewModel() {

    private val _uiState = MutableStateFlow<ProfilePickerUiState>(ProfilePickerUiState.Loading)
    val uiState: StateFlow<ProfilePickerUiState> = _uiState.asStateFlow()

    private val _pinGate = MutableStateFlow<PinGateUi?>(null)
    val pinGate: StateFlow<PinGateUi?> = _pinGate.asStateFlow()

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

    /**
     * PROFILE-04: activation succeeds first (marking active is harmless), then a
     * PIN-protected profile that is not unlocked yet opens the PIN gate instead
     * of navigating. [onReady] runs only when the profile may actually be entered.
     */
    fun onProfileSelected(id: String, onReady: () -> Unit) {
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
                if (lockRepository.hasPin(id) && !lockRepository.isUnlocked(id)) {
                    _pinGate.value = PinGateUi(
                        profileId = id,
                        profileName = repository.getProfile(id)?.name.orEmpty()
                    )
                } else {
                    enterProfile(id, onReady)
                }
            }.onFailure {
                _uiState.value = ProfilePickerUiState.Error(R.string.error_generic)
            }
        }
    }

    /**
     * Null-safe gate update: PinGateUi? is the StateFlow's type, so a raw
     * `update { it.copy(...) }` would call copy on a nullable receiver. A gate
     * that was dismissed (null) makes the update a clean no-op — never `!!`.
     */
    private fun updateGate(transform: (PinGateUi) -> PinGateUi) {
        _pinGate.update { current -> current?.let(transform) }
    }

    fun submitPin(pin: String, onReady: () -> Unit) {
        val gate = _pinGate.value ?: return
        if (!PinHasher.isValidPinFormat(pin)) {
            updateGate { it.copy(errorRes = R.string.pin_invalid_format, errorArg = null) }
            return
        }
        viewModelScope.launch {
            when (val result = lockRepository.verifyPin(gate.profileId, pin)) {
                is PinVerifyResult.Success -> {
                    _pinGate.value = null
                    enterProfile(gate.profileId, onReady)
                }
                is PinVerifyResult.WrongPin -> updateGate {
                    it.copy(errorRes = R.string.pin_wrong, errorArg = result.attemptsRemaining)
                }
                is PinVerifyResult.LockedOut -> updateGate {
                    it.copy(
                        errorRes = R.string.pin_locked_out,
                        errorArg = (result.retryAfterMs / 1000).toInt() + 1,
                        cooldownToken = System.currentTimeMillis(),
                        cooldownRemainingSec = (result.retryAfterMs / 1000).toInt() + 1
                    )
                }
                // PIN was removed meanwhile -> nothing to gate.
                PinVerifyResult.NoPinSet -> {
                    _pinGate.value = null
                    enterProfile(gate.profileId, onReady)
                }
                PinVerifyResult.InvalidNewPin -> Unit // unreachable in verify path
            }
        }
    }

    fun dismissPinGate() {
        _pinGate.value = null
    }

    fun saveProfile(profile: Profile, onDone: () -> Unit) {
        saveProfileWithMode(profile, ProfileMode.GENERAL, onDone)
    }

    /** Phase 8: saves the profile AND its mode (per-profile DataStore) atomically-ish. */
    fun saveProfileWithMode(profile: Profile, mode: ProfileMode, onDone: () -> Unit) {
        viewModelScope.launch {
            try {
                repository.saveProfile(profile)
                contentRepository.setProfileMode(profile.id, mode)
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

    /** Phase 8: one-shot mode lookup for the Create/Edit dialog. */
    fun loadProfileMode(profileId: String, onResult: (ProfileMode) -> Unit) {
        viewModelScope.launch {
            onResult(
                try {
                    contentRepository.getProfileMode(profileId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "loadProfileMode failed", e)
                    ProfileMode.GENERAL
                }
            )
        }
    }

    fun deleteProfile(id: String) {
        viewModelScope.launch {
            try {
                repository.deleteProfile(id)
                lockRepository.clearSession(id)
                load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to delete profile $id", e)
                _uiState.value = ProfilePickerUiState.Error(R.string.error_generic)
            }
        }
    }

    /** Delete dialog option: export a backup first, only then delete. If the
     *  export fails the profile is NOT deleted (fail-safe). */
    fun exportThenDelete(id: String, uri: Uri) {
        viewModelScope.launch {
            try {
                val json = backupRepository.createBackupJson(id)
                if (!backupFileStore.write(uri, json)) {
                    _uiState.value = ProfilePickerUiState.Error(R.string.backup_export_failed)
                    return@launch
                }
                repository.deleteProfile(id)
                lockRepository.clearSession(id)
                load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Export-then-delete failed for $id", e)
                _uiState.value = ProfilePickerUiState.Error(R.string.backup_export_failed)
            }
        }
    }

    private suspend fun enterProfile(id: String, onReady: () -> Unit) {
        applyProfileTheme(id)
        onReady()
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
