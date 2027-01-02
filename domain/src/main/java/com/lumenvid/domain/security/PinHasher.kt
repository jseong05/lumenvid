package com.lumenvid.domain.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * PROFILE-04: salted PIN hashing. Pure Kotlin/JVM (javax.crypto), works on the
 * JVM unit tests and on Android (API 26+) unchanged.
 *
 * Security contract:
 *  - NO plaintext PIN is ever stored or logged — only [HashedPin]/encoded strings
 *    leave this object, and nothing in it logs.
 *  - Per-PIN random 16-byte salt from SecureRandom ( uniqueness even for
 *    identical PINs across profiles).
 *  - PBKDF2WithHmacSHA256, 60k iterations (a 4-6 digit PIN has a tiny keyspace,
 *    so the real defense is the in-memory brute-force throttle in
 *    ProfileLockRepository; iterations just raise offline cost).
 *  - Verification compares digests with MessageDigest.isEqual (constant-time).
 */
object PinHasher {

    const val PIN_MIN_LENGTH = 4
    const val PIN_MAX_LENGTH = 6
    const val ALGORITHM = "PBKDF2WithHmacSHA256"
    const val FORMAT_ID = "pbkdf2sha256"

    private const val SALT_BYTES = 16
    private const val ITERATIONS = 60_000
    private const val KEY_LENGTH_BITS = 256
    private const val SEPARATOR = ":"

    data class HashedPin(
        val saltHex: String,
        val hashHex: String,
        val iterations: Int
    ) {
        fun encode(): String = "$FORMAT_ID$SEPARATOR$iterations$SEPARATOR$saltHex$SEPARATOR$hashHex"
    }

    /** Strict ASCII digits only, length 4-6. isDigit() alone would accept
     *  non-ASCII digit characters (e.g. Arabic-Indic), so check the range. */
    fun isValidPinFormat(pin: String): Boolean =
        pin.length in PIN_MIN_LENGTH..PIN_MAX_LENGTH && pin.all { it in '0'..'9' }

    /** Hashes [pin] with a fresh random salt. Throws IllegalArgumentException for
     *  invalid PIN format (defense in depth — UI validates first, too). */
    fun hashPin(pin: String, random: SecureRandom = SecureRandom()): HashedPin {
        require(isValidPinFormat(pin)) { "PIN must be $PIN_MIN_LENGTH-$PIN_MAX_LENGTH ASCII digits" }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val hash = derive(pin, salt, ITERATIONS)
        return HashedPin(salt.toHex(), hash.toHex(), ITERATIONS)
    }

    /** Verifies [pin] against an encoded hash produced by [HashedPin.encode].
     *  Returns false (never throws) for malformed/corrupted stored hashes. */
    fun verifyPin(pin: String, encodedHash: String): Boolean {
        if (!isValidPinFormat(pin)) return false
        val parts = encodedHash.split(SEPARATOR)
        if (parts.size != 4 || parts[0] != FORMAT_ID) return false
        val iterations = parts[1].toIntOrNull() ?: return false
        if (iterations <= 0) return false
        val salt = parts[2].hexToBytes() ?: return false
        val expected = parts[3].hexToBytes() ?: return false
        val computed = try {
            derive(pin, salt, iterations)
        } catch (_: IllegalArgumentException) {
            return false
        }
        return MessageDigest.isEqual(computed, expected)
    }

    private fun derive(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance(ALGORITHM)
        return try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToBytes(): ByteArray? {
        if (length % 2 != 0 || isEmpty()) return null
        return try {
            chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        } catch (_: NumberFormatException) {
            null
        }
    }
}
