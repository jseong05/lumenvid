package com.lumenvid.data.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Phase 3 Part 2: versioned backup document. SECURITY: there is deliberately NO
 * pinHash field here — PIN authentication never leaves the device, so a stolen
 * backup file cannot be brute-forced into any profile.
 */
@Serializable
data class ProfileBackupFile(
    val schemaVersion: Int = SCHEMA_VERSION,
    val exportedAtEpochMs: Long = 0L,
    val profiles: List<ProfileBackupEntry> = emptyList()
) {
    companion object {
        const val SCHEMA_VERSION = 1
    }
}

@Serializable
data class ProfileBackupEntry(
    val id: String,
    val name: String,
    val createdAtEpochMs: Long,
    val colorKey: String = "violet",
    val iconKey: String = "person",
    val preferences: Map<String, String> = emptyMap()
)

/**
 * JSON (de)serialization for backup documents. Unknown keys are ignored so
 * future schema additions stay forward-compatible for restore.
 */
object ProfileBackupCodec {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(file: ProfileBackupFile): String = json.encodeToString(ProfileBackupFile.serializer(), file)

    fun decode(text: String): ProfileBackupFile = json.decodeFromString(ProfileBackupFile.serializer(), text)

    /** Convenience wrapper mapping decode failures to a non-throwing result. */
    fun decodeOrNull(text: String): ProfileBackupFile? = try {
        decode(text)
    } catch (e: SerializationException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }
}
