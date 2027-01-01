package com.medkeep.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.work.WorkManager
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Device-local privacy preferences + Android Keystore-wrapped 256-bit E2EE vault key.
 * Strictly local: the raw key never leaves the device unencrypted.
 */
object LocalVaultKeyStore {
    private const val PREFS = "medkeep_vault_prefs"
    // Keep the original storage key so upgrading never turns backup on.
    private const val KEY_CLOUD_PAUSED = "offline_only_mode"
    private const val KEY_E2EE_ENABLED = "e2ee_enabled"
    private const val KEY_WRAPPED_DEK = "wrapped_dek_b64"
    private const val KEY_WRAPPED_IV = "wrapped_iv_b64"
    private const val KEY_FINGERPRINT = "dek_fingerprint"
    private const val KEYSTORE_ALIAS = "medkeep_vault_master_key"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"

    fun isCloudSyncPaused(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_CLOUD_PAUSED, false)

    fun setCloudSyncPaused(context: Context, paused: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_CLOUD_PAUSED, paused)
            .apply()
        if (paused) {
            runCatching { WorkManager.getInstance(context).cancelUniqueWork("medkeep_cloud_sync") }
        }
    }

    fun isEncryptionEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_E2EE_ENABLED, true)

    fun setEncryptionEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_E2EE_ENABLED, enabled)
            .apply()
    }

    @Synchronized
    fun getOrCreateKey(context: Context): ByteArray {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ctB64 = prefs.getString(KEY_WRAPPED_DEK, null)
        val ivB64 = prefs.getString(KEY_WRAPPED_IV, null)
        if (!ctB64.isNullOrBlank() && !ivB64.isNullOrBlank()) {
            return unwrapWithKeystore(Base64.decode(ivB64, Base64.NO_WRAP), Base64.decode(ctB64, Base64.NO_WRAP))
        }
        val newKey = VaultCryptoEngine.generateKey()
        storeKey(context, newKey)
        return newKey
    }

    @Synchronized
    fun storeKey(context: Context, rawKey: ByteArray) {
        val master = getOrCreateMasterKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, master)
        }
        val wrapped = cipher.doFinal(rawKey)
        val fp = VaultCryptoEngine.computeFingerprint(rawKey)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_WRAPPED_DEK, Base64.encodeToString(wrapped, Base64.NO_WRAP))
            .putString(KEY_WRAPPED_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString(KEY_FINGERPRINT, fp)
            .apply()
    }

    fun getFingerprint(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_FINGERPRINT, null)
        if (!existing.isNullOrBlank()) return existing
        return VaultCryptoEngine.computeFingerprint(getOrCreateKey(context))
    }

    fun verifyFingerprint(context: Context, expectedFingerprint: String): Boolean =
        VaultCryptoEngine.fingerprintsMatch(getFingerprint(context), expectedFingerprint)

    fun exportKeyBundle(context: Context, passphrase: String): String =
        VaultCryptoEngine.exportRecoveryBundle(getOrCreateKey(context), passphrase)

    fun importKeyBundle(context: Context, bundleJson: String, passphrase: String): String {
        val key = VaultCryptoEngine.importRecoveryBundle(bundleJson, passphrase)
        storeKey(context, key)
        return VaultCryptoEngine.computeFingerprint(key)
    }

    fun encryptIfEnabled(context: Context, value: String): String =
        if (isEncryptionEnabled(context) && value.isNotEmpty()) {
            VaultCryptoEngine.encryptText(value, getOrCreateKey(context))
        } else value

    fun decryptIfEncrypted(context: Context, value: String): String =
        if (VaultCryptoEngine.isEncrypted(value)) {
            runCatching { VaultCryptoEngine.decryptText(value, getOrCreateKey(context)) }
                .getOrElse { "[Encrypted — recovery key required]" }
        } else value

    /** Cryptographic shred: deletes the Android Keystore master key and stored wrapped DEK. */
    @Synchronized
    fun shredKey(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_WRAPPED_DEK)
            .remove(KEY_WRAPPED_IV)
            .remove(KEY_FINGERPRINT)
            .apply()
        runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (ks.containsAlias(KEYSTORE_ALIAS)) ks.deleteEntry(KEYSTORE_ALIAS)
        }
    }

    /** Encrypts device-only secrets (e.g. OAuth session tokens) directly with the Android Keystore master key. */
    fun encryptDeviceSecret(plaintext: String): String {
        if (plaintext.isEmpty() || plaintext.startsWith("ks:v1:")) return plaintext
        val master = getOrCreateMasterKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, master) }
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return "ks:v1:${Base64.encodeToString(cipher.iv, Base64.NO_WRAP)}:${Base64.encodeToString(ct, Base64.NO_WRAP)}"
    }

    fun decryptDeviceSecret(stored: String): String {
        if (stored.isEmpty()) return ""
        if (!stored.startsWith("ks:v1:")) return stored
        return runCatching {
            val parts = stored.removePrefix("ks:v1:").split(":")
            if (parts.size != 2) return ""
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ct = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(128, iv))
            }
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrDefault("")
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun unwrapWithKeystore(iv: ByteArray, ct: ByteArray): ByteArray {
        val master = getOrCreateMasterKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, master, GCMParameterSpec(128, iv))
        }
        return cipher.doFinal(ct)
    }
}
