package com.lumenvid.data.repository

import com.lumenvid.data.backup.ProfileBackupCodec
import com.lumenvid.data.backup.ProfileBackupEntry
import com.lumenvid.data.backup.ProfileBackupFile
import com.lumenvid.data.datastore.ProfileDataStore
import com.lumenvid.data.db.ProfileDao
import com.lumenvid.data.db.ProfileEntity
import com.lumenvid.domain.model.ProfileNameValidator
import com.lumenvid.domain.repository.ProfileBackupRepository
import com.lumenvid.domain.repository.RestoreFailure
import com.lumenvid.domain.repository.RestoreResult
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Phase 3 Part 2: export one profile (metadata + preferences) as versioned JSON
 * and restore profiles from such a document.
 *
 * Security: pinHash is NEVER exported (the backup model has no field for it) —
 * restored profiles always arrive PIN-free.
 *
 * Conflict policy on restore: name conflicts (case-insensitive) get an
 * auto-suffix "Name (2)", "Name (3)", ... (respecting the 24-char limit); an
 * existing ID forces a fresh UUID. Nothing is overwritten or auto-activated.
 */
@Singleton
class ProfileBackupRepositoryImpl @Inject constructor(
    private val profileDao: ProfileDao,
    private val profileDataStore: ProfileDataStore
) : ProfileBackupRepository {

    override suspend fun createBackupJson(profileId: String): String {
        val entity = profileDao.getById(profileId)
            ?: throw NoSuchElementException("Profile $profileId not found")
        val preferences = profileDataStore.readNamespace(profileId)
        val backup = ProfileBackupFile(
            schemaVersion = ProfileBackupFile.SCHEMA_VERSION,
            exportedAtEpochMs = System.currentTimeMillis(),
            profiles = listOf(
                ProfileBackupEntry(
                    id = entity.id,
                    name = entity.name,
                    createdAtEpochMs = entity.createdAt,
                    colorKey = entity.colorKey,
                    iconKey = entity.iconKey,
                    preferences = preferences
                )
            )
        )
        return ProfileBackupCodec.encode(backup)
    }

    override suspend fun restoreBackup(jsonText: String): RestoreResult {
        val file = ProfileBackupCodec.decodeOrNull(jsonText)
            ?: return RestoreResult.Failure(RestoreFailure.MALFORMED_JSON)
        if (file.schemaVersion != ProfileBackupFile.SCHEMA_VERSION) {
            return RestoreResult.Failure(RestoreFailure.UNSUPPORTED_SCHEMA_VERSION)
        }
        if (file.profiles.isEmpty()) {
            return RestoreResult.Failure(RestoreFailure.EMPTY_BACKUP)
        }

        val existingNames = profileDao.getAll()
            .mapTo(mutableSetOf<String>()) { it.name.trim().lowercase() }

        var imported = 0
        for (entry in file.profiles) {
            val trimmedName = entry.name.trim()
            // Format-only validation; duplicates are handled by suffixing below.
            if (ProfileNameValidator.validate(trimmedName) != null) {
                return RestoreResult.Failure(RestoreFailure.INVALID_PROFILE_NAME)
            }
            val uniqueName = uniqueNameFor(trimmedName, existingNames)
            val targetId = if (profileDao.getById(entry.id) == null) {
                entry.id // free -> keep stable identity across devices
            } else {
                UUID.randomUUID().toString() // taken -> never overwrite
            }

            profileDao.insert(
                ProfileEntity(
                    id = targetId,
                    name = uniqueName,
                    createdAt = entry.createdAtEpochMs,
                    pinHash = null, // PIN never travels in backups
                    isActive = false,
                    colorKey = entry.colorKey,
                    iconKey = entry.iconKey
                )
            )
            entry.preferences.forEach { (key, value) ->
                profileDataStore.saveString(targetId, key, value)
            }
            existingNames += uniqueName.lowercase()
            imported += 1
        }
        return RestoreResult.Success(imported)
    }

    private fun uniqueNameFor(base: String, takenLowercase: Set<String>): String {
        if (base.lowercase() !in takenLowercase) return base
        var counter = 2
        while (true) {
            val suffix = " ($counter)"
            val candidate = base.take(ProfileNameValidator.MAX_LENGTH - suffix.length) + suffix
            if (candidate.lowercase() !in takenLowercase) return candidate
            counter++
        }
    }
}
