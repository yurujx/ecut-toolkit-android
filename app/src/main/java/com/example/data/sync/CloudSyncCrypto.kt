package com.example.data.sync

import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class SyncScope(
    val wireName: String,
    val displayName: String,
    val schemaVersion: Int = 1
) {
    MANUAL_COURSES("manual_courses", "手动课表"),
    REMINDERS("reminders", "课程提醒"),
    PREFS("prefs", "偏好设置"),
    EDU_SNAPSHOT("edu_snapshot", "教务快照");

    companion object {
        fun fromWireName(raw: String?): SyncScope? =
            entries.firstOrNull { it.wireName == raw }
    }
}

data class SyncEnvelope(
    val scope: String? = null,
    val rev: Int? = null,
    val currentRev: Int? = null,
    val cipher: String,
    val kdf: String,
    val iterations: Int,
    val salt: String,
    val iv: String,
    val payload: String,
    val schemaVersion: Int? = null,
    val payloadSha256: String? = null,
    val updatedAtMillis: Long? = null,
    val updatedByDeviceId: String? = null
)

data class SyncPutResponse(
    val scope: String,
    val rev: Int,
    val globalRev: Int,
    val salt: String,
    val payloadSha256: String,
    val updatedAtMillis: Long
)

data class SyncMetaScopeInfo(
    val rev: Int,
    val sha256: String? = null,
    val sizeBytes: Int? = null,
    val updatedByDeviceId: String? = null,
    val updatedAtMillis: Long? = null
)

data class SyncMetaResponse(
    val vaultId: String,
    val exists: Boolean,
    val globalRev: Int,
    val kdfSalt: String? = null,
    val scopes: Map<String, SyncMetaScopeInfo> = emptyMap()
)

class SyncCryptoException(
    val code: ErrorCode,
    override val message: String,
    cause: Throwable? = null
) : Exception(message, cause) {
    enum class ErrorCode {
        INVALID_SECRET,
        INVALID_SALT,
        INVALID_IV,
        INVALID_PAYLOAD,
        UNSUPPORTED_PARAMS,
        KEY_DERIVATION_FAILED,
        ENCRYPTION_FAILED,
        DECRYPTION_FAILED
    }
}

/**
 * Pure Kotlin RFC 4648 standard Base64 codec (with '=' padding, no line wrapping).
 * Avoids android.util.Base64 runtime dependency so crypto & unit tests run identically
 * on Android API 24+ and standard JVM.
 */
object SyncBase64 {
    private const val ENCODE_TABLE = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private val DECODE_TABLE = IntArray(128) { -1 }.apply {
        for (i in ENCODE_TABLE.indices) {
            this[ENCODE_TABLE[i].code] = i
        }
    }

    fun encode(data: ByteArray): String {
        if (data.isEmpty()) return ""
        val out = StringBuilder(((data.size + 2) / 3) * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val hasB1 = i + 1 < data.size
            val hasB2 = i + 2 < data.size
            val b1 = if (hasB1) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) data[i + 2].toInt() and 0xFF else 0

            val triple = (b0 shl 16) or (b1 shl 8) or b2
            out.append(ENCODE_TABLE[(triple ushr 18) and 0x3F])
            out.append(ENCODE_TABLE[(triple ushr 12) and 0x3F])
            out.append(if (hasB1) ENCODE_TABLE[(triple ushr 6) and 0x3F] else '=')
            out.append(if (hasB2) ENCODE_TABLE[triple and 0x3F] else '=')
            i += 3
        }
        return out.toString()
    }

    fun decode(raw: String): ByteArray? {
        val str = raw.trim()
        if (str.isEmpty() || str.length % 4 != 0) return null
        var padding = 0
        if (str.endsWith("==")) padding = 2
        else if (str.endsWith("=")) padding = 1

        val outLen = (str.length / 4) * 3 - padding
        if (outLen < 0) return null
        val out = ByteArray(outLen)
        var outIdx = 0
        var i = 0
        while (i < str.length) {
            val c0 = str[i]
            val c1 = str[i + 1]
            val c2 = str[i + 2]
            val c3 = str[i + 3]

            val v0 = decodeChar(c0)
            val v1 = decodeChar(c1)
            if (v0 < 0 || v1 < 0) return null

            val isLastQuad = (i + 4 == str.length)
            val v2 = if (c2 == '=' && isLastQuad && padding == 2 && c3 == '=') 0 else decodeChar(c2)
            val v3 = if (c3 == '=' && isLastQuad && padding >= 1) 0 else decodeChar(c3)
            if (v2 < 0 || v3 < 0) return null

            val triple = (v0 shl 18) or (v1 shl 12) or (v2 shl 6) or v3
            if (outIdx < outLen) out[outIdx++] = ((triple ushr 16) and 0xFF).toByte()
            if (outIdx < outLen) out[outIdx++] = ((triple ushr 8) and 0xFF).toByte()
            if (outIdx < outLen) out[outIdx++] = (triple and 0xFF).toByte()
            i += 4
        }
        return out
    }

    private fun decodeChar(c: Char): Int {
        val code = c.code
        return if (code in 0..127) DECODE_TABLE[code] else -1
    }
}

/**
 * Byte-for-byte compatible E2EE cryptography matching iOS SyncCrypto.swift
 * and Cloudflare Worker sync-worker/src/index.ts.
 *
 * Protocol:
 * - vaultId   = SHA-256("ecut:vault:" + secret.trim()).hex.take(32)
 * - authToken = SHA-256("ecut:auth:"  + secret.trim()).hex
 * - KDF       = PBKDF2-HMAC-SHA256 (>= 200,000 iterations, 16B salt, 32B key)
 * - Cipher    = AES-256-GCM (12B random IV, 128-bit auth tag appended to ciphertext)
 * - AAD       = UTF-8("ecut_sync_v2|<vaultId>|<scope>|<schemaVersion>")
 */
object SyncCrypto {
    const val DEFAULT_ENDPOINT_URL = "https://sync.course.ysqgd.top"
    const val CIPHER_NAME = "aes-256-gcm-v1"
    const val KDF_NAME = "pbkdf2-hmac-sha256"
    const val DEFAULT_ITERATIONS = 200_000
    const val MAX_ACCEPTED_ITERATIONS = 1_000_000
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12
    private const val KEY_BYTES = 32
    private const val SECRET_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789abcdefghijkmnopqrstuvwxyz"

    private val secureRandom = SecureRandom()

    // In-memory cache of derived 32-byte AES keys keyed by (authTokenHash|saltBase64|iterations)
    // so syncing 4 scopes in a single cycle runs PBKDF2 only once. Cleared on secret change/pause.
    private val derivedKeyCache = ConcurrentHashMap<String, ByteArray>()

    fun clearKeyCache() {
        derivedKeyCache.values.forEach { it.fill(0) }
        derivedKeyCache.clear()
    }

    fun normalizeSecret(secret: String): String = secret.trim()

    fun deriveVaultId(secret: String): String {
        val normalized = normalizeSecret(secret)
        return sha256Hex(("ecut:vault:$normalized").toByteArray(Charsets.UTF_8)).take(32)
    }

    fun deriveAuthToken(secret: String): String {
        val normalized = normalizeSecret(secret)
        return sha256Hex(("ecut:auth:$normalized").toByteArray(Charsets.UTF_8))
    }

    fun aadBytes(vaultId: String, scope: SyncScope, schemaVersion: Int = scope.schemaVersion): ByteArray =
        "ecut_sync_v2|$vaultId|${scope.wireName}|$schemaVersion".toByteArray(Charsets.UTF_8)

    fun generateRandomSaltBase64(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return SyncBase64.encode(bytes)
    }

    fun generateSyncSecret(): String {
        val groups = Array(4) {
            val sb = StringBuilder(6)
            repeat(6) {
                sb.append(SECRET_ALPHABET[secureRandom.nextInt(SECRET_ALPHABET.length)])
            }
            sb.toString()
        }
        return "ecut-" + groups.joinToString("-")
    }

    /**
     * Validates and normalizes user-configured sync server URL.
     * Enforces HTTPS scheme and non-blank host so auth headers are never sent over plaintext HTTP.
     */
    fun validateAndNormalizeEndpoint(raw: String): Result<String> {
        val trimmed = raw.trim().trimEnd('/')
        val candidate = trimmed.ifEmpty { DEFAULT_ENDPOINT_URL }
        return try {
            val uri = URI(candidate)
            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.trim().orEmpty()
            if (scheme != "https") {
                Result.failure(IllegalArgumentException("同步服务器地址必须使用 https:// 安全协议"))
            } else if (host.isEmpty() || !uri.userInfo.isNullOrEmpty()) {
                Result.failure(IllegalArgumentException("同步服务器地址格式无效"))
            } else {
                Result.success(candidate)
            }
        } catch (_: Exception) {
            Result.failure(IllegalArgumentException("同步服务器地址格式无效"))
        }
    }

    fun deriveEncryptionKey(
        secret: String,
        saltBytes: ByteArray,
        iterations: Int = DEFAULT_ITERATIONS
    ): SecretKeySpec {
        val normalized = normalizeSecret(secret)
        if (normalized.isEmpty()) {
            throw SyncCryptoException(SyncCryptoException.ErrorCode.INVALID_SECRET, "同步密钥无效")
        }
        if (saltBytes.size < 16) {
            throw SyncCryptoException(SyncCryptoException.ErrorCode.INVALID_SALT, "KDF Salt 格式无效")
        }
        if (iterations > MAX_ACCEPTED_ITERATIONS) {
            throw SyncCryptoException(SyncCryptoException.ErrorCode.UNSUPPORTED_PARAMS, "KDF 迭代次数超出安全上限")
        }
        val effectiveIterations = maxOf(iterations, DEFAULT_ITERATIONS)
        val cacheKey = "${deriveAuthToken(normalized)}|${SyncBase64.encode(saltBytes)}|$effectiveIterations"
        derivedKeyCache[cacheKey]?.let { cached ->
            return SecretKeySpec(cached.copyOf(), "AES")
        }

        val derived = try {
            val isPureAscii = normalized.all { it.code in 0..127 }
            if (isPureAscii) {
                try {
                    deriveWithSecretKeyFactory(normalized, saltBytes, effectiveIterations)
                } catch (_: Exception) {
                    pbkdf2HmacSha256(normalized.toByteArray(Charsets.UTF_8), saltBytes, effectiveIterations, KEY_BYTES)
                }
            } else {
                // Exact UTF-8 byte parity with iOS CommonCrypto CCKeyDerivationPBKDF
                pbkdf2HmacSha256(normalized.toByteArray(Charsets.UTF_8), saltBytes, effectiveIterations, KEY_BYTES)
            }
        } catch (e: Exception) {
            throw SyncCryptoException(
                SyncCryptoException.ErrorCode.KEY_DERIVATION_FAILED,
                "PBKDF2 密钥派生失败",
                e
            )
        }

        if (derivedKeyCache.size >= 4) {
            clearKeyCache()
        }
        derivedKeyCache[cacheKey] = derived.copyOf()
        return SecretKeySpec(derived, "AES")
    }

    private fun deriveWithSecretKeyFactory(
        asciiSecret: String,
        saltBytes: ByteArray,
        iterations: Int
    ): ByteArray {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val chars = asciiSecret.toCharArray()
        val spec = PBEKeySpec(chars, saltBytes, iterations, KEY_BYTES * 8)
        return try {
            factory.generateSecret(spec).encoded
        } finally {
            chars.fill('\u0000')
            spec.clearPassword()
        }
    }

    /**
     * Pure RFC 2898 PBKDF2-HMAC-SHA256 implementation over exact UTF-8 bytes.
     * Guarantees full Android API 24-25 compatibility and exact iOS CommonCrypto parity.
     */
    internal fun pbkdf2HmacSha256(
        passwordBytes: ByteArray,
        saltBytes: ByteArray,
        iterations: Int,
        keyLengthBytes: Int = KEY_BYTES
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        val keySpec = SecretKeySpec(passwordBytes, "HmacSHA256")
        mac.init(keySpec)

        val hashLen = mac.macLength // 32 bytes for SHA-256
        val blockCount = (keyLengthBytes + hashLen - 1) / hashLen
        val out = ByteArray(blockCount * hashLen)
        val blockInput = ByteArray(saltBytes.size + 4)
        System.arraycopy(saltBytes, 0, blockInput, 0, saltBytes.size)

        for (blockIdx in 1..blockCount) {
            blockInput[saltBytes.size] = ((blockIdx ushr 24) and 0xFF).toByte()
            blockInput[saltBytes.size + 1] = ((blockIdx ushr 16) and 0xFF).toByte()
            blockInput[saltBytes.size + 2] = ((blockIdx ushr 8) and 0xFF).toByte()
            blockInput[saltBytes.size + 3] = (blockIdx and 0xFF).toByte()

            var u = mac.doFinal(blockInput)
            val t = u.copyOf()
            for (iter in 2..iterations) {
                u = mac.doFinal(u)
                for (j in t.indices) {
                    t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                }
            }
            System.arraycopy(t, 0, out, (blockIdx - 1) * hashLen, hashLen)
        }
        return if (out.size == keyLengthBytes) out else out.copyOf(keyLengthBytes)
    }

    fun encrypt(
        plaintext: ByteArray,
        secret: String,
        saltBase64: String,
        vaultId: String,
        scope: SyncScope,
        schemaVersion: Int = scope.schemaVersion,
        iterations: Int = DEFAULT_ITERATIONS
    ): SyncEnvelope {
        val saltBytes = SyncBase64.decode(saltBase64)
            ?: throw SyncCryptoException(SyncCryptoException.ErrorCode.INVALID_SALT, "KDF Salt 格式无效")
        if (saltBytes.size != 16) {
            throw SyncCryptoException(SyncCryptoException.ErrorCode.INVALID_SALT, "KDF Salt 长度必须为 16 字节")
        }

        val key = deriveEncryptionKey(secret, saltBytes, iterations)
        val iv = ByteArray(GCM_IV_BYTES)
        secureRandom.nextBytes(iv)
        val aad = aadBytes(vaultId, scope, schemaVersion)

        val cipherAndTag = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad)
            cipher.doFinal(plaintext)
        } catch (e: Exception) {
            throw SyncCryptoException(SyncCryptoException.ErrorCode.ENCRYPTION_FAILED, "数据加密失败", e)
        }

        return SyncEnvelope(
            scope = scope.wireName,
            rev = null,
            currentRev = null,
            cipher = CIPHER_NAME,
            kdf = KDF_NAME,
            iterations = maxOf(iterations, DEFAULT_ITERATIONS),
            salt = saltBase64.trim(),
            iv = SyncBase64.encode(iv),
            payload = SyncBase64.encode(cipherAndTag),
            schemaVersion = schemaVersion,
            payloadSha256 = null,
            updatedAtMillis = null
        )
    }

    fun decrypt(
        envelope: SyncEnvelope,
        secret: String,
        vaultId: String,
        scope: SyncScope
    ): ByteArray {
        if (envelope.cipher != CIPHER_NAME || envelope.kdf != KDF_NAME) {
            throw SyncCryptoException(
                SyncCryptoException.ErrorCode.UNSUPPORTED_PARAMS,
                "不支持的云端加密参数"
            )
        }
        val saltBytes = SyncBase64.decode(envelope.salt)
            ?: throw SyncCryptoException(SyncCryptoException.ErrorCode.INVALID_SALT, "KDF Salt 格式无效")
        if (saltBytes.size < 16) {
            throw SyncCryptoException(SyncCryptoException.ErrorCode.INVALID_SALT, "KDF Salt 格式无效")
        }
        val ivBytes = SyncBase64.decode(envelope.iv)
            ?: throw SyncCryptoException(SyncCryptoException.ErrorCode.INVALID_IV, "AES-GCM IV 格式无效")
        if (ivBytes.size != GCM_IV_BYTES) {
            throw SyncCryptoException(SyncCryptoException.ErrorCode.INVALID_IV, "AES-GCM IV 格式无效")
        }
        val combined = SyncBase64.decode(envelope.payload)
            ?: throw SyncCryptoException(SyncCryptoException.ErrorCode.INVALID_PAYLOAD, "密文格式无效")
        if (combined.size < 16) {
            throw SyncCryptoException(SyncCryptoException.ErrorCode.INVALID_PAYLOAD, "密文格式无效")
        }

        val key = deriveEncryptionKey(secret, saltBytes, envelope.iterations)
        val schemaVer = envelope.schemaVersion ?: scope.schemaVersion
        val aad = aadBytes(vaultId, scope, schemaVer)

        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, ivBytes))
            cipher.updateAAD(aad)
            cipher.doFinal(combined)
        } catch (e: Exception) {
            throw SyncCryptoException(
                SyncCryptoException.ErrorCode.DECRYPTION_FAILED,
                "解密失败，请核对同步密钥是否一致",
                e
            )
        }
    }

    fun sha256Hex(data: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(data)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            sb.append(HEX_CHARS[v ushr 4])
            sb.append(HEX_CHARS[v and 0x0F])
        }
        return sb.toString()
    }

    private val HEX_CHARS = "0123456789abcdef".toCharArray()
}
