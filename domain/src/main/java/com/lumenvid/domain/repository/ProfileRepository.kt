package com.lumenvid.domain.repository

import com.lumenvid.domain.model.Profile

interface ProfileRepository {
    suspend fun getProfile(id: String): Profile?
    suspend fun getActiveProfile(): Profile?
    suspend fun saveProfile(profile: Profile)
    suspend fun setActiveProfile(id: String)
    suspend fun deleteProfile(id: String)
    suspend fun getAllProfiles(): List<Profile>
}
