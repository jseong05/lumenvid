package com.lumenvid.data.repository

import android.content.Context
import com.lumenvid.data.db.ProfileDao
import com.lumenvid.data.db.ProfileEntity
import com.lumenvid.data.datastore.ProfileDataStore
import com.lumenvid.domain.model.Profile
import com.lumenvid.domain.repository.ProfileRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProfileRepositoryImpl @Inject constructor(
    private val profileDao: ProfileDao,
    @ApplicationContext private val context: Context,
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

    override suspend fun setActiveProfile(id: String) {
        profileDao.getAll().forEach { profileDao.update(it.copy(isActive = false)) }
        profileDao.getById(id)?.let { profileDao.update(it.copy(isActive = true)) }
        profileDataStore.saveString(ACTIVE_KEY_SCOPE, "active_profile_id", id)
    }

    override suspend fun deleteProfile(id: String) {
        profileDao.delete(id)
        profileDataStore.clearNamespace(id)
    }

    override suspend fun getAllProfiles(): List<Profile> {
        return profileDao.getAll().map { it.toDomain() }
    }

    override suspend fun savePreference(profileId: String, key: String, value: String) {
        profileDataStore.saveString(profileId, key, value)
    }

    override suspend fun readPreference(profileId: String, key: String, default: String = ""): String {
        return profileDataStore.readString(profileId, key, default)
    }

    private companion object {
        const val ACTIVE_KEY_SCOPE = "app_global"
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
