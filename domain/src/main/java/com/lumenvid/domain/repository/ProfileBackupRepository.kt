package com.lumenvid.domain.repository

/**
 * Phase 3 Part 2: local-first profile backup. The serialized form is a
 * versioned JSON document (see :data ProfileBackupCodec). PIN hashes are
 * intentionally NEVER exported — authentication stays on the device.
 */
interface ProfileBackupRepository {

    /**
     * Builds the backup JSON for one profile (metadata + preferences).
     * Throws NoSuchElementException if the profile does not exist.
     */
    suspend fun createBackupJson(profileId: String): String

    /**
     * Validates and restores profiles from a backup document. Name conflicts
     * are resolved by auto-suffixing ("Name (2)"), ID conflicts by generating a
     * fresh ID; nothing is ever overwritten or activated automatically.
     */
    suspend fun restoreBackup(jsonText: String): RestoreResult
}

sealed interface RestoreResult {
    data class Success(val importedProfiles: Int) : RestoreResult
    data class Failure(val reason: RestoreFailure) : RestoreResult
}

enum class RestoreFailure {
    MALFORMED_JSON,
    UNSUPPORTED_SCHEMA_VERSION,
    EMPTY_BACKUP,
    INVALID_PROFILE_NAME
}
