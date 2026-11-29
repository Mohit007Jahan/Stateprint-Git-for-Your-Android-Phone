package dev.stateprint.android.security

import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec

data class EncryptedPayload(
    val cipherAlgorithm: String,
    val ivBase64: String,
    val ciphertextBlob: ByteArray,
)

class SnapshotCipher(private val keyProvider: CipherKeyProvider) {
  companion object {
    const val TRANSFORMATION = "AES/GCM/NoPadding"
    const val GCM_IV_LENGTH_BYTES = 12
    const val GCM_TAG_LENGTH_BITS = 128
  }

  private val secureRandom = SecureRandom()

  fun encrypt(plaintext: ByteArray): EncryptedPayload {
    val key = keyProvider.getOrCreateKey()
    return try {
      val cipher = Cipher.getInstance(TRANSFORMATION)
      // Let Android Keystore generate a hardware-backed random 96-bit IV when
      // randomizedEncryptionRequired = true (passing caller IV throws on Titan M2 / Pixel 6).
      cipher.init(Cipher.ENCRYPT_MODE, key)
      val ciphertext = cipher.doFinal(plaintext)
      val iv =
          cipher.iv?.takeIf { it.isNotEmpty() }
              ?: ByteArray(GCM_IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
      EncryptedPayload(
          cipherAlgorithm = TRANSFORMATION,
          ivBase64 = Base64.getEncoder().encodeToString(iv),
          ciphertextBlob = ciphertext,
      )
    } catch (t: Throwable) {
      throw StateprintException(
          StateprintErrorCode.ENCRYPTION_ERROR,
          "Failed to encrypt snapshot payload: ${t.message}",
          t,
      )
    }
  }

  fun decrypt(encrypted: EncryptedPayload): ByteArray {
    if (encrypted.cipherAlgorithm != TRANSFORMATION) {
      throw StateprintException(
          StateprintErrorCode.ENCRYPTION_ERROR,
          "Unsupported cipher algorithm: ${encrypted.cipherAlgorithm}",
      )
    }
    val key =
        keyProvider.getExistingKeyOrNull()
            ?: throw StateprintException(
                StateprintErrorCode.ENCRYPTION_ERROR,
                "Snapshot encryption key is unavailable in Android Keystore. Encrypted data was preserved.",
            )
    return try {
      val iv = Base64.getDecoder().decode(encrypted.ivBase64)
      val cipher = Cipher.getInstance(TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
      cipher.doFinal(encrypted.ciphertextBlob)
    } catch (t: Throwable) {
      throw StateprintException(
          StateprintErrorCode.ENCRYPTION_ERROR,
          "Failed to decrypt or authenticate snapshot payload: ${t.message}",
          t,
      )
    }
  }
}
