package dev.stateprint.android.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

interface CipherKeyProvider {
  fun getOrCreateKey(): SecretKey

  fun getExistingKeyOrNull(): SecretKey?

  fun isKeyStoreAvailable(): Boolean
}

class KeystoreManager(
    private val alias: String = DEFAULT_KEY_ALIAS,
) : CipherKeyProvider {

  companion object {
    const val ANDROID_KEYSTORE = "AndroidKeyStore"
    const val DEFAULT_KEY_ALIAS = "dev.stateprint.snapshot.master.v1"
  }

  override fun isKeyStoreAvailable(): Boolean {
    return try {
      KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
      true
    } catch (_: Throwable) {
      false
    }
  }

  override fun getExistingKeyOrNull(): SecretKey? {
    return try {
      val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
      if (!ks.containsAlias(alias)) return null
      ks.getKey(alias, null) as? SecretKey
    } catch (t: Throwable) {
      throw StateprintException(
          StateprintErrorCode.ENCRYPTION_ERROR,
          "Android Keystore key '$alias' could not be loaded: ${t.message}",
          t,
      )
    }
  }

  override fun getOrCreateKey(): SecretKey {
    val existing = getExistingKeyOrNull()
    if (existing != null) return existing

    return try {
      val keyGenerator =
          KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
      val spec =
          KeyGenParameterSpec.Builder(
                  alias,
                  KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
              )
              .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
              .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
              .setKeySize(256)
              .setRandomizedEncryptionRequired(true)
              .build()
      keyGenerator.init(spec)
      keyGenerator.generateKey()
    } catch (t: Throwable) {
      throw StateprintException(
          StateprintErrorCode.ENCRYPTION_ERROR,
          "Failed to generate AES-256-GCM key in Android Keystore: ${t.message}",
          t,
      )
    }
  }
}
