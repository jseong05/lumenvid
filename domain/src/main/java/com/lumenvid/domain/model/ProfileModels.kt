package com.lumenvid.domain.model

/**
 * Phase 7: per-profile experience mode, stored in per-profile DataStore
 * preferences (NOT Room — zero migration needed). STUDY surfaces the Pomodoro
 * timer + daily watch limit on Home; GENERAL and MUSIC get a minimal dashboard.
 */
enum class ProfileMode {
    GENERAL,
    STUDY,
    MUSIC;

    companion object {
        const val DEFAULT_NAME = "GENERAL"

        /** Lenient parse: null/blank/unknown -> [GENERAL], case-insensitive. */
        fun fromStored(raw: String?): ProfileMode {
            val cleaned = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == cleaned } ?: GENERAL
        }
    }
}
