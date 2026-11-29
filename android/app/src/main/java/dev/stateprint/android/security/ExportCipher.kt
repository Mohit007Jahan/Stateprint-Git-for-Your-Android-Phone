package dev.stateprint.android.security

import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class ExportEncryptionResult(
    val kdfAlgorithm: String,
    val iterations: Int,
    val saltBase64: String,
    val ivBase64: String,
    val cipherAlgorithm: String,
    val ciphertext: ByteArray,
)

class ExportCipher {
  companion object {
    const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    const val CIPHER_ALGORITHM = "AES/GCM/NoPadding"
    const val DEFAULT_ITERATIONS = 210_000
    const val KEY_LENGTH_BITS = 256
    const val SALT_BYTES = 16
    const val IV_BYTES = 12
    const val TAG_BITS = 128
  }

  private val secureRandom = SecureRandom()

  private fun deriveKey(
      password: CharArray,
      salt: ByteArray,
      iterations: Int,
  ): SecretKeySpec {
    val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
    val spec = PBEKeySpec(password, salt, iterations, KEY_LENGTH_BITS)
    return try {
      val secret = factory.generateSecret(spec).encoded
      SecretKeySpec(secret, "AES")
    } finally {
      spec.clearPassword()
    }
  }

  fun encrypt(plaintext: ByteArray, password: String): ExportEncryptionResult {
    if (password.length < 8) {
      throw StateprintException(
          StateprintErrorCode.VALIDATION_FAILED,
          "Export password must be at least 8 characters.",
      )
    }
    val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
    val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
    val chars = password.toCharArray()
    return try {
      val key = deriveKey(chars, salt, DEFAULT_ITERATIONS)
      val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
      cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
      val ciphertext = cipher.doFinal(plaintext)
      ExportEncryptionResult(
          kdfAlgorithm = KDF_ALGORITHM,
          iterations = DEFAULT_ITERATIONS,
          saltBase64 = Base64.getEncoder().encodeToString(salt),
          ivBase64 = Base64.getEncoder().encodeToString(iv),
          cipherAlgorithm = CIPHER_ALGORITHM,
          ciphertext = ciphertext,
      )
    } catch (t: Throwable) {
      throw StateprintException(
          StateprintErrorCode.ENCRYPTION_ERROR,
          "Failed to encrypt export archive: ${t.message}",
          t,
      )
    } finally {
      chars.fill('\u0000')
    }
  }

  fun decrypt(
      ciphertext: ByteArray,
      password: String,
      kdfAlgorithm: String,
      iterations: Int,
      saltBase64: String,
      ivBase64: String,
      cipherAlgorithm: String,
  ): ByteArray {
    if (kdfAlgorithm != KDF_ALGORITHM || cipherAlgorithm != CIPHER_ALGORITHM) {
      throw StateprintException(
          StateprintErrorCode.IMPORT_INVALID,
          "Unsupported archive encryption parameters.",
      )
    }
    if (iterations < 10_000 || iterations > 2_000_000) {
      throw StateprintException(
          StateprintErrorCode.IMPORT_INVALID,
          "Invalid PBKDF2 iteration count in archive.",
      )
    }
    val chars = password.toCharArray()
    return try {
      val salt = Base64.getDecoder().decode(saltBase64)
      val iv = Base64.getDecoder().decode(ivBase64)
      val key = deriveKey(chars, salt, iterations)
      val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
      cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
      cipher.doFinal(ciphertext)
    } catch (t: Throwable) {
      throw StateprintException(
          StateprintErrorCode.IMPORT_INVALID,
          "Incorrect export password or corrupted archive authentication tag.",
          t,
      )
    } finally {
      chars.fill('\u0000')
    }
  }
}
