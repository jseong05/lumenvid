package com.lumenvid.domain.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Phase 3 Part 2 / PROFILE-04: PIN hashing contract. Pure JVM (javax.crypto).
 */
class PinHasherTest {

    @Test
    fun `same pin hashed twice produces different salts and hashes`() {
        val first = PinHasher.hashPin("1234")
        val second = PinHasher.hashPin("1234")

        assertNotEquals(first.saltHex, second.saltHex)
        assertNotEquals(first.hashHex, second.hashHex)
    }

    @Test
    fun `correct pin verifies wrong pin does not`() {
        val encoded = PinHasher.hashPin("4321").encode()

        assertTrue(PinHasher.verifyPin("4321", encoded))
        assertFalse(PinHasher.verifyPin("4322", encoded))
        assertFalse(PinHasher.verifyPin("43210", encoded))
    }

    @Test
    fun `verify against corrupted or foreign hashes returns false without crashing`() {
        val valid = PinHasher.hashPin("9999").encode()

        assertFalse(PinHasher.verifyPin("9999", "garbage"))
        assertFalse(PinHasher.verifyPin("9999", "md5:1:aa:bb"))
        assertFalse(PinHasher.verifyPin("9999", "pbkdf2sha256:abc:zz:not-hex"))
        assertFalse(PinHasher.verifyPin("9999", "pbkdf2sha256:0:aa:bb"))
        assertFalse(PinHasher.verifyPin("9999", valid.dropLast(2)))
    }

    @Test
    fun `pin format validation - length bounds`() {
        assertFalse(PinHasher.isValidPinFormat(""))       // empty
        assertFalse(PinHasher.isValidPinFormat("123"))    // too short
        assertTrue(PinHasher.isValidPinFormat("1234"))    // min
        assertTrue(PinHasher.isValidPinFormat("123456"))  // max
        assertFalse(PinHasher.isValidPinFormat("1234567")) // too long
    }

    @Test
    fun `pin format validation - ascii digits only`() {
        assertTrue(PinHasher.isValidPinFormat("0420"))
        assertFalse(PinHasher.isValidPinFormat("12a4"))
        assertFalse(PinHasher.isValidPinFormat("12 4"))
        assertFalse(PinHasher.isValidPinFormat("1234-"))
        // Full-width digits must NOT pass (isDigit() alone would accept them).
        assertFalse(PinHasher.isValidPinFormat("１２３４"))
    }

    @Test
    fun `hashPin rejects invalid format with IllegalArgumentException`() {
        assertHashRejected("")
        assertHashRejected("12")
        assertHashRejected("12ab")
        assertHashRejected("12345678")
        assertHashRejected("１２３４")
    }

    private fun assertHashRejected(pin: String) {
        try {
            PinHasher.hashPin(pin)
            fail("expected IllegalArgumentException for \"$pin\"")
        } catch (expected: IllegalArgumentException) {
            // pass
        }
    }

    @Test
    fun `encoded hash round-trips its fields`() {
        val hashed = PinHasher.hashPin("2468")
        val encoded = hashed.encode()

        assertTrue(encoded.startsWith(PinHasher.FORMAT_ID + ":"))
        val parts = encoded.split(":")
        assertEquals(4, parts.size)
        assertEquals(PinHasher.FORMAT_ID, parts[0])
        assertEquals(hashed.iterations.toString(), parts[1])
        assertEquals(hashed.saltHex, parts[2])
        assertEquals(hashed.hashHex, parts[3])
    }

    @Test
    fun `hashes use configured iteration count and fresh 16-byte hex salts`() {
        val hashed = PinHasher.hashPin("1357")

        assertEquals(60_000, hashed.iterations)
        assertEquals(32, hashed.saltHex.length) // 16 bytes -> 32 hex chars
        assertEquals(64, hashed.hashHex.length) // 256 bits -> 64 hex chars
    }
}
