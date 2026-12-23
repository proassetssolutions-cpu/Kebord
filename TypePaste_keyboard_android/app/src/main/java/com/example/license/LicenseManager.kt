package com.example.license

import android.app.Application
import android.content.Context
import android.provider.Settings
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import java.util.zip.CRC32

object LicenseManager {

    /** Raw Ed25519 public key (32 bytes, hex) — private key lives ONLY in the issuer app. */
    private const val PUBLIC_KEY_HEX = "0310d989d9e888f2eec873907fd939cd1806aadcd338f5ad162b73829c06972c"

    private const val VERSION: Byte = 0x01
    private const val PREFS = "smart_license"
    private const val KEY_ACTIVATED = "activated"
    private const val KEY_REQUEST = "request_code"
    private const val KEY_FALLBACK_ID = "fallback_device_id"

    private const val B32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    private const val HEX = "0123456789abcdef"

    fun prefs(context: Context): android.content.SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isActivated(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ACTIVATED, false)

    /** Used by tests (Robolectric) so the lock screen never blocks automated UI tests. */
    fun activateForTests(context: Context) {
        prefs(context).edit().putBoolean(KEY_ACTIVATED, true).apply()
    }

    /** Stable, device-bound request code (cached so it never changes for this install). */
    fun requestCode(context: Context): String {
        val p = prefs(context)
        p.getString(KEY_REQUEST, null)?.let { return it }
        val code = formatCode(base32Encode(buildPayload(deviceHash(context))), 5)
        p.edit().putString(KEY_REQUEST, code).apply()
        return code
    }

    /**
     * Verifies the user-entered activation code against this device's request code.
     * Returns true (and persists activation) on success.
     */
    fun tryActivate(context: Context, rawInput: String): Boolean {
        val normalized = normalize(rawInput)
        if (normalized.isEmpty()) return false
        val signature = try {
            base32Decode(normalized)
        } catch (e: Exception) {
            return false
        }
        if (signature.size != 64) return false
        val stored = prefs(context).getString(KEY_REQUEST, null) ?: return false
        val payload = try {
            base32Decode(normalize(stored))
        } catch (e: Exception) {
            return false
        }
        if (!verifyActivation(payload, signature, PUBLIC_KEY_HEX)) return false
        prefs(context).edit().putBoolean(KEY_ACTIVATED, true).apply()
        return true
    }

    // ---------------------------------------------------------------- crypto

    /** payload = version(1) || deviceHash(8) || crc32(4)  → 13 bytes */
    fun buildPayload(deviceHash: ByteArray): ByteArray {
        require(deviceHash.size == 8) { "deviceHash must be8 bytes" }
        val head = byteArrayOf(VERSION) + deviceHash
        return head + crc32(head)
    }

    fun crc32(data: ByteArray): ByteArray {
        val crc = CRC32()
        crc.update(data)
        val v = crc.value
        return byteArrayOf(
            ((v ushr 24) and 0xFF).toByte(),
            ((v ushr 16) and 0xFF).toByte(),
            ((v ushr 8) and 0xFF).toByte(),
            (v and 0xFF).toByte()
        )
    }

    fun verifyActivation(payload: ByteArray, signature: ByteArray, publicKeyHex: String): Boolean {
        if (signature.size != 64) return false
        if (payload.size != 13) return false
        return try {
            val pub = Ed25519PublicKeyParameters(hexDecode(publicKeyHex), 0)
            val signer = Ed25519Signer()
            signer.init(false, pub)
            signer.update(payload, 0, payload.size)
            signer.verifySignature(signature)
        } catch (e: Exception) {
            false
        }
    }

    /** Keeps only valid RFC4648 Base32 characters (case-insensitive). */
    fun normalize(raw: String): String = buildString(raw.length) {
        for (c in raw.uppercase(Locale.ROOT)) {
            if (c in 'A'..'Z' || c in '2'..'7') append(c)
        }
    }

    fun base32Encode(data: ByteArray): String {
        val sb = StringBuilder()
        var buffer = 0
        var bitsLeft = 0
        for (b in data) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                sb.append(B32[(buffer shr (bitsLeft - 5)) and 0x1F])
                bitsLeft -= 5
            }
        }
        if (bitsLeft > 0) {
            sb.append(B32[(buffer shl (5 - bitsLeft)) and 0x1F])
        }
        return sb.toString()
    }

    fun base32Decode(input: String): ByteArray {
        require(input.isNotEmpty()) { "empty base32" }
        val out = ArrayList<Byte>(input.length)
        var buffer = 0
        var bitsLeft = 0
        for (c in input) {
            val idx = B32.indexOf(c)
            require(idx >= 0) { "invalid base32 char: $c" }
            buffer = (buffer shl 5) or idx
            bitsLeft += 5
            if (bitsLeft >= 8) {
                out.add(((buffer shr (bitsLeft - 8)) and 0xFF).toByte())
                bitsLeft -= 8
            }
        }
        return out.toByteArray()
    }

    fun formatCode(base32: String, groupSize: Int): String =
        base32.chunked(groupSize).joinToString("-")

    fun hexDecode(hex: String): ByteArray {
        require(hex.length % 2 == 0) { "odd hex length" }
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) {
            val hi = Character.digit(hex[i * 2], 16)
            val lo = Character.digit(hex[i * 2 + 1], 16)
            require(hi >= 0 && lo >= 0) { "invalid hex" }
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    fun hexEncode(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            sb.append(HEX[v shr 4]).append(HEX[v and 0xF])
        }
        return sb.toString()
    }

    private fun deviceHash(context: Context): ByteArray {
        var id = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        if (id.isNullOrEmpty()) {
            val p = prefs(context)
            id = p.getString(KEY_FALLBACK_ID, null) ?: UUID.randomUUID().toString().also {
                p.edit().putString(KEY_FALLBACK_ID, it).apply()
            }
        }
        val md = MessageDigest.getInstance("SHA-256")
        md.update((id + "|" + context.packageName).toByteArray(Charsets.UTF_8))
        return md.digest().copyOf(8)
    }
}

