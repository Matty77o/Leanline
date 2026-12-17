package uk.matty77o.leanline.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PortableBackupCryptoTest {
    @Test fun encryptedBackupRoundTripsWithPassphrase() {
        val plain = """{"app":"Leanline","format":1,"profile":{"targetWeightKg":70}}""".toByteArray()
        val encrypted = PortableBackupCrypto.encrypt(plain, "correct horse battery")
        assertTrue(PortableBackupCrypto.isPortable(encrypted))
        assertArrayEquals(plain, PortableBackupCrypto.decrypt(encrypted, "correct horse battery"))
    }

    @Test(expected = javax.crypto.AEADBadTagException::class)
    fun wrongPassphraseCannotDecryptBackup() {
        val encrypted = PortableBackupCrypto.encrypt("private data".toByteArray(), "correct horse battery")
        PortableBackupCrypto.decrypt(encrypted, "incorrect horse battery")
    }

    @Test fun tamperedCiphertextIsRejected() {
        val encrypted = PortableBackupCrypto.encrypt("private data".toByteArray(), "correct horse battery")
        encrypted[encrypted.lastIndex] = (encrypted.last().toInt() xor 0x01).toByte()
        try {
            PortableBackupCrypto.decrypt(encrypted, "correct horse battery")
            throw AssertionError("Tampered backup should not decrypt")
        } catch (_: javax.crypto.AEADBadTagException) {
            // Expected: GCM authentication detects changes to the encrypted payload.
        }
    }

    @Test fun truncatedPortableEnvelopeIsRejected() {
        val encrypted = PortableBackupCrypto.encrypt("private data".toByteArray(), "correct horse battery")
        assertFalse(PortableBackupCrypto.isPortable(encrypted.copyOf(encrypted.size - 20)))
    }

    @Test fun ordinaryLocalBackupIsNotMistakenForPortableFormat() {
        assertFalse(PortableBackupCrypto.isPortable(byteArrayOf(1, 2, 3, 4, 5)))
    }
}
