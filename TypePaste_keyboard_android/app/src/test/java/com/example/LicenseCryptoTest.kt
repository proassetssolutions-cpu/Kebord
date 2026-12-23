package com.example

import com.example.license.LicenseManager
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature

/**
 * Pure-JVM tests for the offline licensing crypto. These run in CI
 * (testDebugUnitTest) and prove the verify path works end-to-end.
 */
class LicenseCryptoTest {

    @Test
    fun payloadLayoutIsVersionDeviceHashAndCrc() {
        val deviceHash = ByteArray(8) { it.toByte() }
        val payload = LicenseManager.buildPayload(deviceHash)
        assertEquals(13, payload.size)
        assertEquals(0x01, payload[0].toInt())
        assertArrayEquals(deviceHash, payload.copyOfRange(1, 9))
        val crc = LicenseManager.crc32(payload.copyOfRange(0, 9))
        assertArrayEquals(crc, payload.copyOfRange(9, 13))
    }

    @Test
    fun base32RoundTrip() {
        val data = ByteArray(13) { (it * 7).toByte() }
        val encoded = LicenseManager.base32Encode(data)
        assertEquals(21, encoded.length)
        assertArrayEquals(data, LicenseManager.base32Decode(encoded))
    }

    @Test
    fun formatAndNormalizeCodes() {
        val code = LicenseManager.formatCode("ABCDEFGHIJKLMNOPQRSTUVWXYZ234567", 5)
        //32 chars → chunks: ABCDE FGHIJ KLMNO PQRST UVWXY Z2345 67
        assertEquals("ABCDE-FGHIJ-KLMNO-PQRST-UVWXY-Z2345-67", code)
        assertEquals("ABCD234567", LicenseManager.normalize(" ab-cd 234567! "))
        // invalid Base32 characters (0,1,8,9 and symbols) are dropped
        assertEquals("ABCDEFGH", LicenseManager.normalize("ABCD0189EFGH"))
    }

    @Test
    fun ed25519RoundTripVerifiesOnlyWithMatchingKey() {
        val kpg = KeyPairGenerator.getInstance("Ed25519")
        val kp = kpg.generateKeyPair()
        val pubEncoded = kp.public.encoded
        val pubRaw = pubEncoded.copyOfRange(pubEncoded.size - 32, pubEncoded.size)
        val payload = LicenseManager.buildPayload(ByteArray(8) { 9 })

        val jvmSig = Signature.getInstance("Ed25519")
        jvmSig.initSign(kp.private)
        jvmSig.update(payload)
        val signature = jvmSig.sign()

        val pubHex = LicenseManager.hexEncode(pubRaw)
        assertTrue(LicenseManager.verifyActivation(payload, signature, pubHex))

        // A different key must NOT verify the signature.
        val otherKp = kpg.generateKeyPair()
        val otherEncoded = otherKp.public.encoded
        val otherHex = LicenseManager.hexEncode(
            otherEncoded.copyOfRange(otherEncoded.size - 32, otherEncoded.size)
        )
        assertFalse(LicenseManager.verifyActivation(payload, signature, otherHex))

        // A tampered payload must NOT verify.
        val tampered = payload.copyOf().also { it[1] = (it[1] + 1).toByte() }
        assertFalse(LicenseManager.verifyActivation(tampered, signature, pubHex))

        // Wrong signature size must fail fast.
        assertFalse(LicenseManager.verifyActivation(payload, ByteArray(8), pubHex))
    }

    @Test
    fun hexHelpersRoundTrip() {
        val bytes = ByteArray(32) { it.toByte() }
        val hex = LicenseManager.hexEncode(bytes)
        assertEquals(64, hex.length)
        assertArrayEquals(bytes, LicenseManager.hexDecode(hex))
    }
}
