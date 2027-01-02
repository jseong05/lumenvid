package com.lumenvid.data.repository

import com.lumenvid.data.db.ProfileDao
import com.lumenvid.domain.repository.PinVerifyResult
import com.lumenvid.domain.repository.ProfileLockRepository
import com.lumenvid.domain.security.PinHasher
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * PROFILE-04 implementation. Storage: the existing profiles.pinHash column
 * (salted PBKDF2 hash via PinHasher — no schema change, no plaintext).
 * Lock/unlock state and brute-force throttling are in-memory session state:
 * every profile is locked again after app restart, and 5 consecutive wrong
 * attempts trigger a 30 s cooldown during which verification is rejected
 * instantly without touching the hasher.
 */
@Singleton
class ProfileLockRepositoryImpl @Inject constructor(
    private val profileDao: ProfileDao
) : ProfileLockRepository {

    private class LockSession {
        @Volatile var unlocked: Boolean = false
        @Volatile var failedAttempts: Int = 0
        @Volatile var lockedOutUntil: Long = 0L
    }

    private val sessions = java.util.concurrent.ConcurrentHashMap<String, LockSession>()

    override suspend fun hasPin(profileId: String): Boolean {
        return !profileDao.getById(profileId)?.pinHash.isNullOrBlank()
    }

    override suspend fun setPin(profileId: String, pin: String): Result<Unit> {
        if (!PinHasher.isValidPinFormat(pin)) {
            return Result.failure(IllegalArgumentException("PIN must be ${PinHasher.PIN_MIN_LENGTH}-${PinHasher.PIN_MAX_LENGTH} digits"))
        }
        val entity = profileDao.getById(profileId)
            ?: return Result.failure(NoSuchElementException("Profile $profileId not found"))
        if (!entity.pinHash.isNullOrBlank()) {
            return Result.failure(IllegalStateException("PIN already set; use changePin"))
        }
        val encoded = withContext(Dispatchers.Default) { PinHasher.hashPin(pin).encode() }
        profileDao.insert(entity.copy(pinHash = encoded))
        sessions.getOrPut(profileId) { LockSession() }.unlocked = true
        return Result.success(Unit)
    }

    override suspend fun changePin(
        profileId: String,
        currentPin: String,
        newPin: String
    ): PinVerifyResult {
        if (!PinHasher.isValidPinFormat(newPin)) {
            // Rejected BEFORE verification so a bad new PIN never burns an attempt.
            return PinVerifyResult.InvalidNewPin
        }
        return when (val verified = verifyPin(profileId, currentPin)) {
            is PinVerifyResult.Success -> {
                val entity = profileDao.getById(profileId)
                    ?: return PinVerifyResult.NoPinSet
                val encoded = withContext(Dispatchers.Default) { PinHasher.hashPin(newPin).encode() }
                profileDao.insert(entity.copy(pinHash = encoded))
                PinVerifyResult.Success
            }
            else -> verified
        }
    }

    override suspend fun removePin(profileId: String, currentPin: String): PinVerifyResult {
        return when (val verified = verifyPin(profileId, currentPin)) {
            is PinVerifyResult.Success -> {
                val entity = profileDao.getById(profileId)
                    ?: return PinVerifyResult.NoPinSet
                profileDao.insert(entity.copy(pinHash = null))
                PinVerifyResult.Success
            }
            else -> verified
        }
    }

    override suspend fun verifyPin(profileId: String, pin: String): PinVerifyResult {
        val session = sessions.getOrPut(profileId) { LockSession() }
        val now = System.currentTimeMillis()
        if (now < session.lockedOutUntil) {
            return PinVerifyResult.LockedOut(retryAfterMs = session.lockedOutUntil - now)
        }

        val entity = profileDao.getById(profileId)
        val storedHash = entity?.pinHash
        if (entity == null || storedHash.isNullOrBlank()) {
            return PinVerifyResult.NoPinSet
        }

        val matches = withContext(Dispatchers.Default) {
            PinHasher.verifyPin(pin, storedHash)
        }
        return if (matches) {
            session.unlocked = true
            session.failedAttempts = 0
            session.lockedOutUntil = 0L
            PinVerifyResult.Success
        } else {
            session.failedAttempts += 1
            if (session.failedAttempts >= MAX_ATTEMPTS) {
                session.lockedOutUntil = now + COOLDOWN_MS
                session.failedAttempts = 0
                PinVerifyResult.LockedOut(retryAfterMs = COOLDOWN_MS)
            } else {
                PinVerifyResult.WrongPin(attemptsRemaining = MAX_ATTEMPTS - session.failedAttempts)
            }
        }
    }

    override fun isUnlocked(profileId: String): Boolean =
        sessions[profileId]?.unlocked == true

    override fun unlock(profileId: String) {
        sessions.getOrPut(profileId) { LockSession() }.unlocked = true
    }

    override fun relock(profileId: String) {
        sessions[profileId]?.unlocked = false
    }

    override fun clearSession(profileId: String) {
        sessions.remove(profileId)
    }

    private companion object {
        const val MAX_ATTEMPTS = 5
        const val COOLDOWN_MS = 30_000L
    }
}
