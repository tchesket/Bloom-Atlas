package com.example.data.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class OpenAiKeyStatus {
    NOT_SET,
    SAVED,
    NEEDS_REENTRY
}

data class ApiKeyReadResult(
    val apiKey: String?,
    val status: OpenAiKeyStatus
)

interface OpenAiApiKeyStore {
    fun getStatus(): OpenAiKeyStatus
    fun readKey(): ApiKeyReadResult
    fun saveKey(rawKey: String): Boolean
    fun removeKey()
}

/**
 * Abstraction over AES-GCM key creation/lookup so the binary envelope, fresh-IV behavior,
 * and key-invalidation recovery paths can be verified deterministically in JVM tests.
 */
internal interface AesGcmKeyProvider {
    fun getOrCreateKey(): SecretKey
    fun getExistingKey(): SecretKey?
    fun resetKey(): SecretKey
    fun requiresCallerGeneratedIv(): Boolean = false
}

internal class AndroidKeystoreAesGcmProvider(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : AesGcmKeyProvider {

    override fun getOrCreateKey(): SecretKey {
        getExistingKey()?.let { return it }
        return generateKey()
    }

    override fun getExistingKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val entry = keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry
        return entry?.secretKey
    }

    override fun resetKey(): SecretKey {
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(keyAlias)) {
                keyStore.deleteEntry(keyAlias)
            }
        }
        return generateKey()
    }

    private fun generateKey(): SecretKey {
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "bloom_atlas_openai_api_key_aes_gcm_v1"
    }
}

/**
 * Stores the user-entered OpenAI API key as AES-GCM authenticated ciphertext in app-private
 * no-backup storage (`context.noBackupFilesDir`) protected by an Android Keystore key.
 *
 * Security properties:
 * - Never writes plaintext credentials to DataStore, SharedPreferences, logs, or backed-up dirs.
 * - Uses a fresh 12-byte GCM IV on every write.
 * - Detects restored, tampered, or Keystore-invalidated blobs and surfaces [OpenAiKeyStatus.NEEDS_REENTRY].
 */
class AndroidKeystoreOpenAiKeyStore internal constructor(
    private val storageFile: File,
    private val keyProvider: AesGcmKeyProvider
) : OpenAiApiKeyStore {

    constructor(context: Context) : this(
        storageFile = File(context.applicationContext.noBackupFilesDir, CREDENTIAL_FILE_NAME),
        keyProvider = AndroidKeystoreAesGcmProvider()
    )

    private val lock = Any()

    override fun getStatus(): OpenAiKeyStatus = synchronized(lock) {
        readKeyLocked().status
    }

    override fun readKey(): ApiKeyReadResult = synchronized(lock) {
        readKeyLocked()
    }

    override fun saveKey(rawKey: String): Boolean = synchronized(lock) {
        val cleaned = rawKey.trim()
        if (!isPlausibleApiKey(cleaned)) {
            return false
        }
        val plaintext = cleaned.toByteArray(StandardCharsets.UTF_8)
        return try {
            val payload = try {
                encryptPayload(plaintext, keyProvider.getOrCreateKey())
            } catch (_: GeneralSecurityException) {
                // Recover cleanly if a previous Keystore key was permanently invalidated.
                encryptPayload(plaintext, keyProvider.resetKey())
            }
            writeAtomically(payload)
            true
        } catch (_: GeneralSecurityException) {
            false
        } catch (_: IOException) {
            false
        } finally {
            plaintext.fill(0)
        }
    }

    override fun removeKey() = synchronized(lock) {
        if (storageFile.exists()) {
            storageFile.delete()
        }
        val tmp = File(storageFile.parentFile, "${storageFile.name}.tmp")
        if (tmp.exists()) {
            tmp.delete()
        }
    }

    private fun readKeyLocked(): ApiKeyReadResult {
        if (!storageFile.exists()) {
            return ApiKeyReadResult(apiKey = null, status = OpenAiKeyStatus.NOT_SET)
        }
        val blob = try {
            storageFile.readBytes()
        } catch (_: IOException) {
            return ApiKeyReadResult(apiKey = null, status = OpenAiKeyStatus.NEEDS_REENTRY)
        }
        if (blob.size < MIN_BLOB_BYTES || blob[0] != FORMAT_VERSION) {
            return ApiKeyReadResult(apiKey = null, status = OpenAiKeyStatus.NEEDS_REENTRY)
        }
        val ivLen = blob[1].toInt() and 0xFF
        if (ivLen != GCM_IV_BYTES || blob.size <= 2 + ivLen + GCM_TAG_BYTES) {
            return ApiKeyReadResult(apiKey = null, status = OpenAiKeyStatus.NEEDS_REENTRY)
        }
        val key = try {
            keyProvider.getExistingKey()
        } catch (_: GeneralSecurityException) {
            null
        } ?: return ApiKeyReadResult(apiKey = null, status = OpenAiKeyStatus.NEEDS_REENTRY)

        val iv = blob.copyOfRange(2, 2 + ivLen)
        val ciphertext = blob.copyOfRange(2 + ivLen, blob.size)
        return try {
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainBytes = cipher.doFinal(ciphertext)
            val decoded = try {
                String(plainBytes, StandardCharsets.UTF_8).trim()
            } finally {
                plainBytes.fill(0)
            }
            if (isPlausibleApiKey(decoded)) {
                ApiKeyReadResult(apiKey = decoded, status = OpenAiKeyStatus.SAVED)
            } else {
                ApiKeyReadResult(apiKey = null, status = OpenAiKeyStatus.NEEDS_REENTRY)
            }
        } catch (_: GeneralSecurityException) {
            ApiKeyReadResult(apiKey = null, status = OpenAiKeyStatus.NEEDS_REENTRY)
        }
    }

    private fun encryptPayload(plaintext: ByteArray, key: SecretKey): ByteArray {
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        val iv = if (keyProvider.requiresCallerGeneratedIv()) {
            ByteArray(GCM_IV_BYTES).also { SecureRandom().nextBytes(it) }.also { freshIv ->
                cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, freshIv))
            }
        } else {
            cipher.init(Cipher.ENCRYPT_MODE, key)
            cipher.iv
        }
        if (iv == null || iv.size != GCM_IV_BYTES) {
            throw GeneralSecurityException("Unexpected GCM IV length.")
        }
        val ciphertext = cipher.doFinal(plaintext)
        val out = ByteArray(2 + iv.size + ciphertext.size)
        out[0] = FORMAT_VERSION
        out[1] = iv.size.toByte()
        System.arraycopy(iv, 0, out, 2, iv.size)
        System.arraycopy(ciphertext, 0, out, 2 + iv.size, ciphertext.size)
        return out
    }

    private fun writeAtomically(payload: ByteArray) {
        val parent = storageFile.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val tmpFile = File(parent, "${storageFile.name}.tmp")
        tmpFile.writeBytes(payload)
        if (storageFile.exists() && !storageFile.delete()) {
            storageFile.writeBytes(payload)
            tmpFile.delete()
            return
        }
        if (!tmpFile.renameTo(storageFile)) {
            storageFile.writeBytes(payload)
            tmpFile.delete()
        }
    }

    companion object {
        private const val CREDENTIAL_FILE_NAME = "openai_api_credential.bin"
        private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val FORMAT_VERSION: Byte = 0x01
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
        private const val GCM_TAG_BYTES = 16
        private const val MIN_BLOB_BYTES = 2 + GCM_IV_BYTES + GCM_TAG_BYTES + 1

        internal fun isPlausibleApiKey(value: String): Boolean {
            if (value.isEmpty() || value.length > 512) return false
            // Reject control characters / whitespace that could corrupt an HTTP Authorization header.
            return value.none { it <= ' ' || it == '\u007F' }
        }
    }
}
// AI Studio sync refresh 2026-12-22
