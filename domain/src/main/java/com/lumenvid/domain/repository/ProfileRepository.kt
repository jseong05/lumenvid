package com.lumenvid.domain.repository

import com.lumenvid.domain.model.Profile

interface ProfileRepository {
    suspend fun getProfile(id: String): Profile?
    suspend fun getActiveProfile(): Profile?
    suspend fun saveProfile(profile: Profile)

    /**
     * DATA-06: returns Result.failure instead of silently succeeding when [id]
     * does not exist.
     */
    suspend fun setActiveProfile(id: String): Result<Unit>
    suspend fun deleteProfile(id: String)
    suspend fun getAllProfiles(): List<Profile>
    suspend fun savePreference(profileId: String, key: String, value: String)

    // Note: no default parameter values on interface methods — Kotlin forbids them
    // on overrides, so keeping defaults out of the contract avoids that whole class
    // of compile errors (Step 1 hardening).
    suspend fun readPreference(profileId: String, key: String, default: String): String
}
