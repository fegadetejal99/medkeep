package com.medkeep.app.security

import org.json.JSONObject
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure JVM zero-knowledge AES-256-GCM encryption + SHA-256 key fingerprint engine.
 * Encrypted string format: "enc:v1:<base64-iv>:<base64-ciphertext-with-gcm-tag>"
 * Nobody without the 256-bit key (verified via SHA-256 fingerprint) can decrypt stored data.
 */
object VaultCryptoEngine {
    const val PREFIX = "enc:v1:"
    private const val ALGORITHM = "AES/GCM/NoPadding"
    private const val KEY_BYTES = 32 // 256-bit
    private const val IV_BYTES = 12 // 96-bit GCM nonce
    private const val TAG_BITS = 128
    private const val PBKDF2_ITERATIONS = 210_000
    private val MAGIC_BYTES = byteArrayOf('M'.code.toByte(), 'K'.code.toByte(), 'E'.code.toByte(), 1)

    private val random = SecureRandom()

    fun generateKey(): ByteArray = ByteArray(KEY_BYTES).also { random.nextBytes(it) }

    fun generateSalt(): ByteArray = ByteArray(16).also { random.nextBytes(it) }

    fun deriveKeyFromPassphrase(passphrase: String, salt: ByteArray, iterations: Int = PBKDF2_ITERATIONS): ByteArray {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, KEY_BYTES * 8)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    fun computeFullFingerprintHex(keyBytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(keyBytes)
        return digest.joinToString("") { "%02X".format(it) }
    }

    /** Human-readable 128-bit SHA-256 hash fingerprint formatted in 8 groups of 4 hex chars. */
    fun computeFingerprint(keyBytes: ByteArray): String =
        computeFullFingerprintHex(keyBytes).take(32).chunked(4).joinToString("-")

    fun fingerprintsMatch(a: String, b: String): Boolean {
        val normA = a.replace("-", "").trim().uppercase().toByteArray(Charsets.UTF_8)
        val normB = b.replace("-", "").trim().uppercase().toByteArray(Charsets.UTF_8)
        return normA.isNotEmpty() && MessageDigest.isEqual(normA, normB)
    }

    fun isEncrypted(value: String): Boolean = value.startsWith(PREFIX)

    fun encryptText(plaintext: String, keyBytes: ByteArray): String {
        if (plaintext.isEmpty() || isEncrypted(plaintext)) return plaintext
        require(keyBytes.size == KEY_BYTES) { "Expected 256-bit key" }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance(ALGORITHM).apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(TAG_BITS, iv))
        }
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val enc = Base64.getEncoder()
        return "$PREFIX${enc.encodeToString(iv)}:${enc.encodeToString(ct)}"
    }

    fun decryptText(value: String, keyBytes: ByteArray): String {
        if (!isEncrypted(value)) return value
        require(keyBytes.size == KEY_BYTES) { "Expected 256-bit key" }
        val parts = value.removePrefix(PREFIX).split(":")
        if (parts.size != 2) throw SecurityException("Malformed encrypted payload")
        return try {
            val dec = Base64.getDecoder()
            val iv = dec.decode(parts[0])
            val ct = dec.decode(parts[1])
            val cipher = Cipher.getInstance(ALGORITHM).apply {
                init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(TAG_BITS, iv))
            }
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (e: Exception) {
            throw SecurityException("Decryption failed: invalid key or tampered data", e)
        }
    }

    fun encryptBytes(plainBytes: ByteArray, keyBytes: ByteArray): ByteArray {
        require(keyBytes.size == KEY_BYTES) { "Expected 256-bit key" }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance(ALGORITHM).apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(TAG_BITS, iv))
        }
        val ct = cipher.doFinal(plainBytes)
        return ByteBuffer.allocate(MAGIC_BYTES.size + iv.size + ct.size)
            .put(MAGIC_BYTES)
            .put(iv)
            .put(ct)
            .array()
    }

    fun decryptBytes(payload: ByteArray, keyBytes: ByteArray): ByteArray {
        require(keyBytes.size == KEY_BYTES) { "Expected 256-bit key" }
        if (payload.size < MAGIC_BYTES.size + IV_BYTES + 16) return payload
        for (i in MAGIC_BYTES.indices) if (payload[i] != MAGIC_BYTES[i]) return payload
        return try {
            val iv = payload.copyOfRange(MAGIC_BYTES.size, MAGIC_BYTES.size + IV_BYTES)
            val ct = payload.copyOfRange(MAGIC_BYTES.size + IV_BYTES, payload.size)
            val cipher = Cipher.getInstance(ALGORITHM).apply {
                init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(TAG_BITS, iv))
            }
            cipher.doFinal(ct)
        } catch (e: Exception) {
            throw SecurityException("Encrypted attachment verification failed", e)
        }
    }

    fun encryptJsonFields(obj: JSONObject, fields: List<String>, keyBytes: ByteArray): JSONObject {
        val copy = JSONObject(obj.toString())
        for (field in fields) {
            if (copy.has(field) && !copy.isNull(field)) {
                val raw = copy.optString(field, "")
                if (raw.isNotEmpty()) copy.put(field, encryptText(raw, keyBytes))
            }
        }
        return copy
    }

    fun decryptJsonFields(obj: JSONObject, fields: List<String>, keyBytes: ByteArray): JSONObject {
        val copy = JSONObject(obj.toString())
        for (field in fields) {
            if (copy.has(field) && !copy.isNull(field)) {
                val raw = copy.optString(field, "")
                if (isEncrypted(raw)) copy.put(field, decryptText(raw, keyBytes))
            }
        }
        return copy
    }

    fun exportRecoveryBundle(keyBytes: ByteArray, passphrase: String): String {
        require(passphrase.length >= 8) { "Passphrase must be at least 8 characters" }
        val salt = generateSalt()
        val kek = deriveKeyFromPassphrase(passphrase, salt, PBKDF2_ITERATIONS)
        val wrapped = encryptBytes(keyBytes, kek)
        val enc = Base64.getEncoder()
        val fp = computeFingerprint(keyBytes)
        return buildString {
            appendLine("{")
            appendLine("  \"version\": 1,")
            appendLine("  \"kdf\": \"PBKDF2WithHmacSHA256\",")
            appendLine("  \"iterations\": $PBKDF2_ITERATIONS,")
            appendLine("  \"salt\": \"${enc.encodeToString(salt)}\",")
            appendLine("  \"wrapped_key\": \"${enc.encodeToString(wrapped)}\",")
            appendLine("  \"fingerprint\": \"$fp\"")
            append("}")
        }
    }

    fun importRecoveryBundle(bundleJson: String, passphrase: String): ByteArray {
        fun strField(name: String): String =
            Regex(""""$name"\s*:\s*"([^"]+)"""").find(bundleJson)?.groupValues?.get(1)
                ?: throw SecurityException("Recovery bundle missing field: $name")
        val iterations = Regex(""""iterations"\s*:\s*(\d+)""").find(bundleJson)?.groupValues?.get(1)?.toIntOrNull()
            ?: PBKDF2_ITERATIONS
        val dec = Base64.getDecoder()
        val salt = dec.decode(strField("salt"))
        val wrapped = dec.decode(strField("wrapped_key"))
        val expectedFp = strField("fingerprint")
        val kek = deriveKeyFromPassphrase(passphrase, salt, iterations)
        val keyBytes = decryptBytes(wrapped, kek)
        val actualFp = computeFingerprint(keyBytes)
        if (!fingerprintsMatch(expectedFp, actualFp)) {
            throw SecurityException("Key fingerprint mismatch — wrong passphrase or corrupted recovery bundle")
        }
        return keyBytes
    }
}
