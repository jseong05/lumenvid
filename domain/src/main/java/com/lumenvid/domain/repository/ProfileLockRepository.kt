package com.lumenvid.domain.repository

/**
 * PROFILE-04: result of a PIN verification attempt. LockedOut carries the
 * remaining cooldown so UIs can show a countdown instead of spinning on the
 * same wrong PIN (in-memory brute-force throttling lives behind this contract).
 */
sealed interface PinVerifyResult {
    data object Success : PinVerifyResult
    data class WrongPin(val attemptsRemaining: Int) : PinVerifyResult
    data class LockedOut(val retryAfterMs: Long) : PinVerifyResult

    /** changePin only: the NEW pin failed format validation (no attempt burned). */
    data object InvalidNewPin : PinVerifyResult
    data object NoPinSet : PinVerifyResult
}

/**
 * Per-profile PIN lock. PIN material only ever exists as a salted hash
 * (see PinHasher); the unlocked/unlocked-state and the brute-force cooldown are
 * in-memory session state, so every profile is locked again after app restart.
 */
interface ProfileLockRepository {

    suspend fun hasPin(profileId: String): Boolean

    /** Sets a PIN. Fails if the format is invalid or a PIN is already set
     *  (use [changePin] for that). */
    suspend fun setPin(profileId: String, pin: String): Result<Unit>

    /** Verifies the current PIN (throttled), then swaps in the new one. */
    suspend fun changePin(profileId: String, currentPin: String, newPin: String): PinVerifyResult

    /** Verifies the current PIN (throttled), then removes the PIN. */
    suspend fun removePin(profileId: String, currentPin: String): PinVerifyResult

    /** Throttled verification; on Success the profile is unlocked for the session. */
    suspend fun verifyPin(profileId: String, pin: String): PinVerifyResult

    fun isUnlocked(profileId: String): Boolean

    /** Marks the profile unlocked WITHOUT verifying (never used for PIN paths). */
    fun unlock(profileId: String)

    /** Manual re-lock (optional UI action). */
    fun relock(profileId: String)

    /** Drops the in-memory session (call when a profile is deleted). */
    fun clearSession(profileId: String)
}
