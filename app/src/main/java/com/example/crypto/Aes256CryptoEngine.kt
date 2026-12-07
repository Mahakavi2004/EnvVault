package com.example.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Hardware-backed AES-256-GCM encryption engine for EnvVault.
 *
 * - Each workspace owns a 256-bit Data Encryption Key (DEK).
 * - Locally, DEKs are wrapped using an Android Keystore AES-256 Master Key.
 * - Cross-device / team sync uses PBKDF2WithHmacSHA256 (100k iterations) + AES-256-GCM
 *   to wrap/unwrap the workspace DEK into a portable `wrappedKeyBundle`.
 * - Secret ciphertexts follow `v1:<base64_iv>:<base64_ciphertext_with_gcm_tag>`.
 */
class Aes256CryptoEngine(context: Context) {

  private val appContext = context.applicationContext
  private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val secureRandom = SecureRandom()

  fun generateWorkspaceKeyBytes(): ByteArray {
    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES)
    generator.init(256, secureRandom)
    return generator.generateKey().encoded
  }

  fun computeKeyFingerprint(keyBytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(keyBytes)
    val hex = digest.take(6).joinToString("") { "%02X".format(it) }
    return "AES256:$hex"
  }

  fun encodeRecoveryKey(keyBytes: ByteArray): String {
    return Base64.encodeToString(keyBytes, Base64.NO_WRAP)
  }

  fun decodeRecoveryKey(encoded: String): ByteArray? {
    return try {
      val bytes = Base64.decode(encoded.trim(), Base64.NO_WRAP)
      if (bytes.size == 32) bytes else null
    } catch (_: Exception) {
      null
    }
  }

  fun saveWorkspaceKeyLocally(workspaceId: String, keyBytes: ByteArray) {
    require(keyBytes.size == 32) { "AES-256 key must be 32 bytes" }
    val masterKey = getOrCreateMasterKey()
    val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, masterKey)
    val iv = cipher.iv
    val wrapped = cipher.doFinal(keyBytes)
    val record = "${Base64.encodeToString(iv, Base64.NO_WRAP)}:${Base64.encodeToString(wrapped, Base64.NO_WRAP)}"
    prefs.edit().putString(KEY_PREFIX + workspaceId, record).apply()
  }

  fun loadWorkspaceKeyLocally(workspaceId: String): ByteArray? {
    val record = prefs.getString(KEY_PREFIX + workspaceId, null) ?: return null
    val parts = record.split(":")
    if (parts.size != 2) return null
    return try {
      val iv = Base64.decode(parts[0], Base64.NO_WRAP)
      val wrapped = Base64.decode(parts[1], Base64.NO_WRAP)
      val masterKey = getOrCreateMasterKey()
      val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(GCM_TAG_BITS, iv))
      cipher.doFinal(wrapped)
    } catch (_: Exception) {
      null
    }
  }

  fun hasWorkspaceKey(workspaceId: String): Boolean {
    return prefs.contains(KEY_PREFIX + workspaceId)
  }

  fun encryptSecret(plaintext: String, workspaceKeyBytes: ByteArray): String {
    require(workspaceKeyBytes.size == 32) { "AES-256 key must be 32 bytes" }
    val iv = ByteArray(GCM_IV_BYTES)
    secureRandom.nextBytes(iv)
    val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
    val keySpec = SecretKeySpec(workspaceKeyBytes, KeyProperties.KEY_ALGORITHM_AES)
    cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
    val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
    return "$PAYLOAD_VERSION:${Base64.encodeToString(iv, Base64.NO_WRAP)}:${Base64.encodeToString(ciphertext, Base64.NO_WRAP)}"
  }

  fun decryptSecret(payload: String, workspaceKeyBytes: ByteArray): Result<String> {
    return try {
      require(workspaceKeyBytes.size == 32) { "AES-256 key must be 32 bytes" }
      val parts = payload.split(":")
      require(parts.size == 3 && parts[0] == PAYLOAD_VERSION) { "Unsupported ciphertext format" }
      val iv = Base64.decode(parts[1], Base64.NO_WRAP)
      val ciphertext = Base64.decode(parts[2], Base64.NO_WRAP)
      val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
      val keySpec = SecretKeySpec(workspaceKeyBytes, KeyProperties.KEY_ALGORITHM_AES)
      cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
      val plainBytes = cipher.doFinal(ciphertext)
      Result.success(String(plainBytes, Charsets.UTF_8))
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  /**
   * Wraps the workspace DEK with a user-chosen team sync passphrase using PBKDF2-HMAC-SHA256 + AES-256-GCM.
   * Format: `pbkdf2v1:<salt_b64>:<iv_b64>:<wrapped_b64>`
   */
  fun wrapWorkspaceKeyWithPassphrase(workspaceKeyBytes: ByteArray, passphrase: String): String {
    require(passphrase.length >= 6) { "Passphrase must be at least 6 characters" }
    val salt = ByteArray(16)
    secureRandom.nextBytes(salt)
    val kek = deriveKek(passphrase, salt)
    val iv = ByteArray(GCM_IV_BYTES)
    secureRandom.nextBytes(iv)
    val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, kek, GCMParameterSpec(GCM_TAG_BITS, iv))
    val wrapped = cipher.doFinal(workspaceKeyBytes)
    return "pbkdf2v1:${Base64.encodeToString(salt, Base64.NO_WRAP)}:${Base64.encodeToString(iv, Base64.NO_WRAP)}:${Base64.encodeToString(wrapped, Base64.NO_WRAP)}"
  }

  fun unwrapWorkspaceKeyWithPassphrase(bundle: String, passphrase: String): Result<ByteArray> {
    return try {
      val parts = bundle.split(":")
      require(parts.size == 4 && parts[0] == "pbkdf2v1") { "Invalid wrapped key bundle" }
      val salt = Base64.decode(parts[1], Base64.NO_WRAP)
      val iv = Base64.decode(parts[2], Base64.NO_WRAP)
      val wrapped = Base64.decode(parts[3], Base64.NO_WRAP)
      val kek = deriveKek(passphrase, salt)
      val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, kek, GCMParameterSpec(GCM_TAG_BITS, iv))
      val dek = cipher.doFinal(wrapped)
      require(dek.size == 32) { "Invalid unwrapped key length" }
      Result.success(dek)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  private fun deriveKek(passphrase: String, salt: ByteArray): SecretKeySpec {
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
    val bytes = factory.generateSecret(spec).encoded
    return SecretKeySpec(bytes, KeyProperties.KEY_ALGORITHM_AES)
  }

  private fun getOrCreateMasterKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = keyStore.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
    if (existing != null) return existing

    val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec = KeyGenParameterSpec.Builder(
      MASTER_KEY_ALIAS,
      KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
    )
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .setKeySize(256)
      .build()
    keyGen.init(spec)
    return keyGen.generateKey()
  }

  companion object {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val MASTER_KEY_ALIAS = "envvault_master_key_v1"
    private const val PREFS_NAME = "envvault_key_vault"
    private const val KEY_PREFIX = "ws_dek_"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PAYLOAD_VERSION = "v1"
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val PBKDF2_ITERATIONS = 100_000

    fun parseDotEnv(rawText: String): List<Pair<String, String>> {
      val results = mutableListOf<Pair<String, String>>()
      rawText.lineSequence().forEach { line ->
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
        val cleaned = if (trimmed.startsWith("export ")) trimmed.removePrefix("export ").trim() else trimmed
        val eqIndex = cleaned.indexOf('=')
        if (eqIndex <= 0) return@forEach
        val rawKey = cleaned.substring(0, eqIndex).trim()
          .uppercase()
          .replace(Regex("[^A-Z0-9_]"), "_")
        if (rawKey.isBlank()) return@forEach
        var rawValue = cleaned.substring(eqIndex + 1).trim()
        if (
          (rawValue.startsWith("\"") && rawValue.endsWith("\"") && rawValue.length >= 2) ||
          (rawValue.startsWith("'") && rawValue.endsWith("'") && rawValue.length >= 2)
        ) {
          rawValue = rawValue.substring(1, rawValue.length - 1)
        }
        results.add(rawKey to rawValue)
      }
      return results
    }

    fun formatDotEnv(entries: List<Pair<String, String>>, headerComment: String): String {
      val builder = StringBuilder()
      builder.append("# ").append(headerComment).append('\n')
      entries.forEach { (key, value) ->
        val needsQuotes = value.contains(' ') || value.contains('#') || value.contains('\n')
        val formattedValue = if (needsQuotes) {
          "\"${value.replace("\"", "\\\"")}\""
        } else {
          value
        }
        builder.append(key).append('=').append(formattedValue).append('\n')
      }
      return builder.toString()
    }
  }
}
