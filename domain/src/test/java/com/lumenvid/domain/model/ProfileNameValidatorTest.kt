package com.lumenvid.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * TEST-01: profile-name validation contract (PROFILE-01/02 rules).
 * Pure JVM — :domain stays free of Android and coroutine dependencies.
 */
class ProfileNameValidatorTest {

    @Test
    fun `blank and whitespace-only names are rejected`() {
        assertEquals(ProfileNameValidator.Error.BLANK, ProfileNameValidator.validate(""))
        assertEquals(ProfileNameValidator.Error.BLANK, ProfileNameValidator.validate("   "))
        assertEquals(ProfileNameValidator.Error.BLANK, ProfileNameValidator.validate("\t\n "))
    }

    @Test
    fun `surrounding whitespace is trimmed before validation`() {
        assertNull(ProfileNameValidator.validate("  Lumen  ", emptyList()))
        assertNull(ProfileNameValidator.validate("\tLumen\n", emptyList()))
    }

    @Test
    fun `24 characters are allowed and 25 are rejected`() {
        assertNull(ProfileNameValidator.validate("a".repeat(24)))
        assertEquals(
            ProfileNameValidator.Error.TOO_LONG,
            ProfileNameValidator.validate("a".repeat(25))
        )
    }

    @Test
    fun `length is measured on the trimmed value`() {
        // CI FIX: the old assertion was wrong — "a"*24 + " " trims to 24 chars,
        // which is VALID, so the validator correctly returned null. Proper cases:
        // exactly 24 chars after trimming -> valid (28 raw chars)
        assertNull(ProfileNameValidator.validate("  " + "a".repeat(24) + "  "))
        // 25 chars after trimming (27 raw chars) -> too long
        assertEquals(
            ProfileNameValidator.Error.TOO_LONG,
            ProfileNameValidator.validate("a".repeat(25) + "  ")
        )
    }

    @Test
    fun `duplicate detection is case-insensitive and ignores surrounding whitespace`() {
        val existing = listOf("Alice", "  BOB  ")
        assertEquals(
            ProfileNameValidator.Error.DUPLICATE,
            ProfileNameValidator.validate("alice", existing)
        )
        assertEquals(
            ProfileNameValidator.Error.DUPLICATE,
            ProfileNameValidator.validate("ALICE  ", existing)
        )
        assertEquals(
            ProfileNameValidator.Error.DUPLICATE,
            ProfileNameValidator.validate("bob", existing)
        )
        assertEquals(
            ProfileNameValidator.Error.DUPLICATE,
            ProfileNameValidator.validate("  BoB", existing)
        )
    }

    @Test
    fun `editing a profile is exempt when the caller excludes its own name`() {
        // PROFILE-02 contract: the dialog passes existing names WITHOUT the profile
        // being edited, so saving an unchanged name must pass...
        assertNull(ProfileNameValidator.validate("Alice", emptyList()))
        // ...while the same name colliding with ANOTHER profile is still rejected.
        assertEquals(
            ProfileNameValidator.Error.DUPLICATE,
            ProfileNameValidator.validate("Alice", listOf("Alice"))
        )
    }

    @Test
    fun `distinct names pass with no error`() {
        assertNull(ProfileNameValidator.validate("Lumen", listOf("Alice", "Bob")))
        assertNull(ProfileNameValidator.validate("한글이름", listOf("Alice")))
    }
}
