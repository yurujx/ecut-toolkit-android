package com.example.data.sync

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
 * Hardware-backed Android Keystore (AES-256-GCM) storage for the user's E2EE cloud sync secret,
 * plus local SharedPreferences cursors (enabled state, endpoint URL, kdf salt, scope revisions, dirty flags).
 * The sync secret is never stored in plaintext or written to logs.
 */
class CloudSyncStore(context: Context) {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "ecut_toolkit_cloud_sync_aes_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128

        private const val PREF_NAME = "ecut_cloud_sync_store"
        private const val KEY_ENC_SECRET = "enc_sync_secret"
        private const val KEY_ENABLED = "ecut_cloud_sync_enabled"
        private const val KEY_ENDPOINT = "ecut_cloud_sync_endpoint"
        private const val KEY_SALT = "ecut_cloud_sync_kdf_salt"
        private const val KEY_LAST_SYNC_MILLIS = "ecut_cloud_sync_last_millis"
        private const val KEY_LAST_SYNC_STATUS = "ecut_cloud_sync_last_status"
        private const val KEY_GLOBAL_REV = "ecut_cloud_sync_global_rev"
        private const val KEY_FIRST_MONDAY_SEP = "ecut_cloud_sync_fwm_sep"
    }

    private val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    var isEnabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_ENABLED, value).apply()
        }

    var endpointUrl: String
        get() {
            val raw = prefs.getString(KEY_ENDPOINT, null)?.trim().orEmpty()
            return raw.ifEmpty { SyncCrypto.DEFAULT_ENDPOINT_URL }
        }
        set(value) {
            val cleaned = value.trim().trimEnd('/')
            prefs.edit()
                .putString(KEY_ENDPOINT, cleaned.ifEmpty { SyncCrypto.DEFAULT_ENDPOINT_URL })
                .apply()
        }

    var kdfSaltBase64: String?
        get() = prefs.getString(KEY_SALT, null)?.trim()?.takeIf { it.isNotEmpty() }
        set(value) {
            if (value.isNullOrBlank()) {
                prefs.edit().remove(KEY_SALT).apply()
            } else {
                prefs.edit().putString(KEY_SALT, value.trim()).apply()
            }
        }

    var lastSyncMillis: Long
        get() = prefs.getLong(KEY_LAST_SYNC_MILLIS, 0L)
        set(value) {
            prefs.edit().putLong(KEY_LAST_SYNC_MILLIS, value).apply()
        }

    var lastSyncStatusText: String
        get() = prefs.getString(KEY_LAST_SYNC_STATUS, null).orEmpty()
        set(value) {
            prefs.edit().putString(KEY_LAST_SYNC_STATUS, value).apply()
        }

    var globalRev: Int
        get() = prefs.getInt(KEY_GLOBAL_REV, 0)
        set(value) {
            prefs.edit().putInt(KEY_GLOBAL_REV, value.coerceAtLeast(0)).apply()
        }

    var firstMondayKeySeparator: String
        get() = prefs.getString(KEY_FIRST_MONDAY_SEP, "-") ?: "-"
        set(value) {
            val safe = if (value == "_" || value == "|") value else "-"
            prefs.edit().putString(KEY_FIRST_MONDAY_SEP, safe).apply()
        }

    fun scopeRev(scope: SyncScope): Int =
        prefs.getInt("ecut_cloud_sync_rev_${scope.wireName}", 0).coerceAtLeast(0)

    fun setScopeRev(scope: SyncScope, rev: Int) {
        prefs.edit().putInt("ecut_cloud_sync_rev_${scope.wireName}", rev.coerceAtLeast(0)).apply()
    }

    fun allScopeRevs(): Map<SyncScope, Int> =
        SyncScope.entries.associateWith { scopeRev(it) }

    fun isScopeDirty(scope: SyncScope): Boolean =
        prefs.getBoolean("ecut_cloud_sync_dirty_${scope.wireName}", false)

    fun setScopeDirty(scope: SyncScope, dirty: Boolean) {
        prefs.edit().putBoolean("ecut_cloud_sync_dirty_${scope.wireName}", dirty).apply()
    }

    fun anyScopeDirty(): Boolean = SyncScope.entries.any { isScopeDirty(it) }

    fun markAllScopesDirty() {
        val editor = prefs.edit()
        SyncScope.entries.forEach { editor.putBoolean("ecut_cloud_sync_dirty_${it.wireName}", true) }
        editor.apply()
    }

    fun resetSyncCursors() {
        val editor = prefs.edit()
            .remove(KEY_SALT)
            .putInt(KEY_GLOBAL_REV, 0)
        SyncScope.entries.forEach { scope ->
            editor.putInt("ecut_cloud_sync_rev_${scope.wireName}", 0)
            editor.putBoolean("ecut_cloud_sync_dirty_${scope.wireName}", false)
        }
        editor.apply()
        SyncCrypto.clearKeyCache()
    }

    fun loadSecret(): String {
        val enc = prefs.getString(KEY_ENC_SECRET, null) ?: return ""
        return decryptFromKeystore(enc)
    }

    fun saveSecret(secret: String): Boolean {
        val normalized = SyncCrypto.normalizeSecret(secret)
        if (normalized.isEmpty()) {
            deleteSecret()
            return false
        }
        val enc = encryptWithKeystore(normalized) ?: return false
        prefs.edit().putString(KEY_ENC_SECRET, enc).apply()
        SyncCrypto.clearKeyCache()
        return true
    }

    fun deleteSecret() {
        prefs.edit().remove(KEY_ENC_SECRET).apply()
        SyncCrypto.clearKeyCache()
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

    private fun encryptWithKeystore(plain: String): String? {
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

    private fun decryptFromKeystore(encoded: String): String {
        if (encoded.isBlank()) return ""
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
