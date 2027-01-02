package com.lumenvid.data.repository

import android.util.Log
import com.lumenvid.data.db.ProfileDao
import com.lumenvid.data.db.ProfileEntity
import com.lumenvid.data.datastore.ProfileDataStore
import com.lumenvid.domain.model.Profile
import com.lumenvid.domain.repository.ProfileRepository
import kotlin.coroutines.cancellation.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProfileRepositoryImpl @Inject constructor(
    private val profileDao: ProfileDao,
    private val profileDataStore: ProfileDataStore
) : ProfileRepository {

    override suspend fun getProfile(id: String): Profile? {
        return profileDao.getById(id)?.toDomain()
    }

    override suspend fun getActiveProfile(): Profile? {
        return profileDao.getActive()?.toDomain()
    }

    override suspend fun saveProfile(profile: Profile) {
        profileDao.insert(profile.toEntity())
    }

    /**
     * DATA-03: Room `isActive` is the single source of truth for the active profile;
     * the redundant DataStore `app_global:active_profile_id` duplicate was removed
     * (it was write-only, never read). Consistency is guaranteed by the @Transaction
     * in ProfileDao, not by cross-store syncing.
     * DATA-06: activating an unknown profile fails explicitly instead of silently
     * deactivating everything and activating nothing.
     */
    override suspend fun setActiveProfile(id: String): Result<Unit> {
        if (profileDao.getById(id) == null) {
            return Result.failure(
                IllegalArgumentException("Cannot activate profile $id: does not exist")
            )
        }
        profileDao.setActiveProfile(id)
        return Result.success(Unit)
    }

    /**
     * DATA-04: deleting the active profile promotes the most recent remaining one
     * (inside a Room transaction in ProfileDao).
     * DATA-05: DataStore cleanup is best-effort. On failure we log and continue so the
     * authoritative Room delete is neither rolled back nor crashes the app; the worst
     * case is orphaned DataStore keys that can never be read again because the
     * profile row is gone.
     */
    override suspend fun deleteProfile(id: String) {
        profileDao.deleteAndPromoteActive(id)
        try {
            profileDataStore.clearNamespace(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // DATA-05: cleanup must never crash the app after the authoritative Room
            // delete succeeded; best-effort only. DataStore's edit{} is atomic, so a
            // failure here cannot leave the preferences file half-written (corrupt).
            Log.w(TAG, "Failed to clear preferences for deleted profile $id", e)
        }
    }

    override suspend fun getAllProfiles(): List<Profile> {
        return profileDao.getAll().map { it.toDomain() }
    }

    override suspend fun savePreference(profileId: String, key: String, value: String) {
        profileDataStore.saveString(profileId, key, value)
    }

    override suspend fun readPreference(profileId: String, key: String, default: String): String {
        return profileDataStore.readString(profileId, key, default)
    }

    private companion object {
        const val TAG = "ProfileRepositoryImpl"
    }
}

private fun ProfileEntity.toDomain(): Profile =
    Profile(
        id = id,
        name = name,
        createdAt = createdAt,
        pinHash = pinHash,
        isActive = isActive,
        colorKey = colorKey,
        iconKey = iconKey
    )

private fun Profile.toEntity(): ProfileEntity =
    ProfileEntity(
        id = id,
        name = name,
        createdAt = createdAt,
        pinHash = pinHash,
        isActive = isActive,
        colorKey = colorKey,
        iconKey = iconKey
    )
