package com.exteragram.messenger.exteralight

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import org.telegram.messenger.FileLog
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object ExteraCryptoHelper {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "exteralight_prefs_aes_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PREFIX = "v1:"
    private const val IV_LEN_BYTES = 12
    private const val TAG_LEN_BITS = 128

    sealed class DecryptResult {
        data class Ok(val value: String) : DecryptResult()
        data object Empty : DecryptResult()
        data class Error(val cause: Throwable) : DecryptResult()
    }

    @Volatile
    private var cachedKey: SecretKey? = null

    private fun invalidateCachedKey() {
        synchronized(this) {
            cachedKey = null
        }
    }

    private fun getExistingKey(): SecretKey? {
        cachedKey?.let { return it }
        synchronized(this) {
            cachedKey?.let { return it }
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) {
                cachedKey = existing
            }
            return existing
        }
    }

    private fun getOrCreateKey(): SecretKey {
        getExistingKey()?.let { return it }
        synchronized(this) {
            cachedKey?.let { return it }
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) {
                cachedKey = existing
                return existing
            }
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGenerator.init(spec)
            val created = keyGenerator.generateKey()
            cachedKey = created
            return created
        }
    }

    private fun encryptOnce(plaintextBytes: ByteArray): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        if (iv == null || iv.size != IV_LEN_BYTES) {
            throw IllegalStateException("Unexpected GCM IV length: ${iv?.size ?: -1}")
        }
        val ciphertext = cipher.doFinal(plaintextBytes)
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun deleteKeyFromStore() {
        synchronized(this) {
            cachedKey = null
            try {
                val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                if (ks.containsAlias(KEY_ALIAS)) {
                    ks.deleteEntry(KEY_ALIAS)
                }
            } catch (t: Throwable) {
                FileLog.e("ExteraCryptoHelper: deleteEntry failed", t)
            }
        }
    }

    private fun isKeyInvalidatedOrUnrecoverable(t: Throwable?): Boolean {
        var cur: Throwable? = t
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur is KeyPermanentlyInvalidatedException || cur is UnrecoverableKeyException) {
                return true
            }
            cur = cur.cause
            depth++
        }
        return false
    }

    fun encryptStrict(plaintext: String): String? {
        val bytes = plaintext.toByteArray(Charsets.UTF_8)
        return try {
            encryptOnce(bytes)
        } catch (t: Throwable) {
            invalidateCachedKey()
            try {
                encryptOnce(bytes)
            } catch (retryErr: Throwable) {
                if (!isKeyInvalidatedOrUnrecoverable(retryErr)) {
                    FileLog.e("ExteraCryptoHelper: encrypt retry failed, keeping keystore key", retryErr)
                    return null
                }
                FileLog.e("ExteraCryptoHelper: keystore key permanently invalidated/unrecoverable, recreating", retryErr)
                deleteKeyFromStore()
                try {
                    encryptOnce(bytes)
                } catch (finalErr: Throwable) {
                    FileLog.e("ExteraCryptoHelper: encrypt failed after key recreation", finalErr)
                    null
                }
            }
        }
    }

    private fun decryptOnce(iv: ByteArray, ciphertext: ByteArray): String {
        val key = getExistingKey() ?: throw IllegalStateException("Keystore key missing")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LEN_BITS, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    fun decryptStrict(stored: String?): DecryptResult {
        if (stored.isNullOrBlank()) {
            return DecryptResult.Empty
        }
        if (!stored.startsWith(PREFIX)) {
            return DecryptResult.Ok(stored)
        }
        val combined = try {
            Base64.decode(stored.substring(PREFIX.length), Base64.NO_WRAP)
        } catch (t: Throwable) {
            FileLog.e("ExteraCryptoHelper: base64 decode failed", t)
            return DecryptResult.Error(t)
        }
        if (combined.size <= IV_LEN_BYTES) {
            return DecryptResult.Error(IllegalArgumentException("Ciphertext too short"))
        }
        val iv = combined.copyOfRange(0, IV_LEN_BYTES)
        val ciphertext = combined.copyOfRange(IV_LEN_BYTES, combined.size)
        return try {
            DecryptResult.Ok(decryptOnce(iv, ciphertext))
        } catch (t: Throwable) {
            invalidateCachedKey()
            try {
                DecryptResult.Ok(decryptOnce(iv, ciphertext))
            } catch (retryErr: Throwable) {
                FileLog.e("ExteraCryptoHelper: decrypt failed", retryErr)
                DecryptResult.Error(retryErr)
            }
        }
    }
}
