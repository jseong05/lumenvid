package com.lumenvid.domain.model

/**
 * PROFILE-01/02: shared profile-name validation rules.
 * Policy: trimmed, non-blank, max 24 chars, case-insensitively unique among
 * existing profiles (the edited profile's own name is excluded by the caller).
 */
object ProfileNameValidator {
    const val MAX_LENGTH = 24

    enum class Error { BLANK, TOO_LONG, DUPLICATE }

    fun validate(rawName: String, existingNames: Collection<String> = emptyList()): Error? {
        val name = rawName.trim()
        if (name.isEmpty()) return Error.BLANK
        if (name.length > MAX_LENGTH) return Error.TOO_LONG
        val normalized = name.lowercase()
        if (existingNames.any { it.trim().lowercase() == normalized }) return Error.DUPLICATE
        return null
    }
}
