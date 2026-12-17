package uk.matty77o.leanline.data

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Portable AES-GCM backup envelope. The passphrase is never written into the backup or uploaded. */
object PortableBackupCrypto {
    private val magic = "LLPB1".toByteArray(Charsets.US_ASCII)
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val ITERATIONS = 240_000

    fun isPortable(bytes: ByteArray): Boolean =
        bytes.size > magic.size + SALT_BYTES + IV_BYTES + 16 &&
            magic.indices.all { bytes[it] == magic[it] }

    fun encrypt(plain: ByteArray, passphrase: String): ByteArray {
        require(passphrase.length >= 12) { "Use a backup passphrase of at least 12 characters" }
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val key = derive(passphrase, salt)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }))
            val iv = cipher.iv
            magic + salt + iv + cipher.doFinal(plain)
        } finally {
            key.fill(0)
        }
    }

    fun decrypt(envelope: ByteArray, passphrase: String): ByteArray {
        require(isPortable(envelope)) { "This is not a portable Leanline backup" }
        require(passphrase.length >= 12) { "Enter the backup passphrase" }
        val saltStart = magic.size
        val ivStart = saltStart + SALT_BYTES
        val dataStart = ivStart + IV_BYTES
        val salt = envelope.copyOfRange(saltStart, ivStart)
        val iv = envelope.copyOfRange(ivStart, dataStart)
        val key = derive(passphrase, salt)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            cipher.doFinal(envelope.copyOfRange(dataStart, envelope.size))
        } finally {
            key.fill(0)
        }
    }

    private fun derive(passphrase: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
