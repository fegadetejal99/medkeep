package com.medkeep.app.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultCryptoEngineTest {

    @Test
    fun encryptDecryptTextRoundTrip() {
        val key = VaultCryptoEngine.generateKey()
        val secret = "Penicillin allergy — avoid Amoxicillin 500mg"
        val ct = VaultCryptoEngine.encryptText(secret, key)
        assertTrue(VaultCryptoEngine.isEncrypted(ct))
        assertNotEquals(secret, ct)
        assertFalse(ct.contains("Penicillin"))
        assertEquals(secret, VaultCryptoEngine.decryptText(ct, key))
    }

    @Test(expected = SecurityException::class)
    fun decryptWithWrongKeyFailsClosed() {
        val k1 = VaultCryptoEngine.generateKey()
        val k2 = VaultCryptoEngine.generateKey()
        val ct = VaultCryptoEngine.encryptText("Sensitive diagnosis", k1)
        VaultCryptoEngine.decryptText(ct, k2)
    }

    @Test(expected = SecurityException::class)
    fun tamperedCiphertextFailsClosed() {
        val key = VaultCryptoEngine.generateKey()
        val ct = VaultCryptoEngine.encryptText("BP 145/92", key)
        val flipped = ct.dropLast(2) + if (ct.endsWith("A=")) "B=" else "A="
        VaultCryptoEngine.decryptText(flipped, key)
    }

    @Test
    fun fingerprintMatchesDeterministically() {
        val key = VaultCryptoEngine.generateKey()
        val fp1 = VaultCryptoEngine.computeFingerprint(key)
        val fp2 = VaultCryptoEngine.computeFingerprint(key)
        assertEquals(fp1, fp2)
        assertTrue(VaultCryptoEngine.fingerprintsMatch(fp1, fp2.lowercase().replace("-", "")))
        val otherFp = VaultCryptoEngine.computeFingerprint(VaultCryptoEngine.generateKey())
        assertFalse(VaultCryptoEngine.fingerprintsMatch(fp1, otherFp))
    }

    @Test
    fun binaryAttachmentRoundTrip() {
        val key = VaultCryptoEngine.generateKey()
        val pdfBytes = "%PDF-1.4 dummy lab report bytes".toByteArray()
        val enc = VaultCryptoEngine.encryptBytes(pdfBytes, key)
        assertFalse(enc.contentEquals(pdfBytes))
        assertArrayEquals(pdfBytes, VaultCryptoEngine.decryptBytes(enc, key))
    }

    @Test
    fun recoveryBundleExportAndImport() {
        val key = VaultCryptoEngine.generateKey()
        val fp = VaultCryptoEngine.computeFingerprint(key)
        val bundle = VaultCryptoEngine.exportRecoveryBundle(key, "FamilyVault#2026")
        assertTrue(bundle.contains(fp))
        val imported = VaultCryptoEngine.importRecoveryBundle(bundle, "FamilyVault#2026")
        assertArrayEquals(key, imported)
        assertEquals(fp, VaultCryptoEngine.computeFingerprint(imported))
    }

    @Test(expected = SecurityException::class)
    fun recoveryBundleWrongPassphraseFails() {
        val key = VaultCryptoEngine.generateKey()
        val bundle = VaultCryptoEngine.exportRecoveryBundle(key, "CorrectHorse1!")
        VaultCryptoEngine.importRecoveryBundle(bundle, "WrongPass123")
    }

    @Test
    fun multipleEncryptionsUseUniqueIvs() {
        val key = VaultCryptoEngine.generateKey()
        val ct1 = VaultCryptoEngine.encryptText("Metformin 500mg", key)
        val ct2 = VaultCryptoEngine.encryptText("Metformin 500mg", key)
        assertNotEquals(ct1, ct2)
        assertEquals("Metformin 500mg", VaultCryptoEngine.decryptText(ct1, key))
        assertEquals("Metformin 500mg", VaultCryptoEngine.decryptText(ct2, key))
    }
}
