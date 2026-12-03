package com.example.util

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore (AES-256-GCM) credential vault for optional
 * local "Remember Password" on ECUT Unified Auth (CAS / aTrust).
 * Credentials are never stored in plaintext or written to logs.
 */
class SecureCredentialStore(context: Context) {

    data class SavedCredentials(
        val username: String,
        val password: String,
        val rememberEnabled: Boolean
    )

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "ecut_toolkit_cred_aes_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val PREF_NAME = "ecut_secure_vault"
        private const val KEY_REMEMBER = "remember_enabled"
        private const val KEY_ENC_USER = "enc_u"
        private const val KEY_ENC_PASS = "enc_p"
    }

    private val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun load(): SavedCredentials {
        val remember = prefs.getBoolean(KEY_REMEMBER, false)
        if (!remember) {
            return SavedCredentials("", "", false)
        }
        val u = decrypt(prefs.getString(KEY_ENC_USER, null))
        val p = decrypt(prefs.getString(KEY_ENC_PASS, null))
        return SavedCredentials(username = u, password = p, rememberEnabled = true)
    }

    fun save(username: String, password: String, rememberEnabled: Boolean) {
        if (!rememberEnabled || (username.isBlank() && password.isBlank())) {
            clear()
            return
        }
        val encU = encrypt(username.trim())
        val encP = encrypt(password)
        if (encU != null && encP != null) {
            prefs.edit()
                .putBoolean(KEY_REMEMBER, true)
                .putString(KEY_ENC_USER, encU)
                .putString(KEY_ENC_PASS, encP)
                .apply()
        }
    }

    fun clear() {
        prefs.edit()
            .putBoolean(KEY_REMEMBER, false)
            .remove(KEY_ENC_USER)
            .remove(KEY_ENC_PASS)
            .apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    private fun encrypt(plain: String): String? {
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + cipherBytes.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    private fun decrypt(encoded: String?): String {
        if (encoded.isNullOrBlank()) return ""
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size < 2) return ""
            val ivLen = combined[0].toInt() and 0xFF
            if (combined.size <= 1 + ivLen) return ""
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }
}
