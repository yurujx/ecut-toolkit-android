package com.example.data.sync

import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

data class SyncPairingPayload(
    val endpoint: String?,
    val secret: String
)

/**
 * Cross-platform QR pairing URI codec interoperable with iOS (`main@4cd8eb2`):
 * `ecutsync://pair?endpoint=<URLEncodedHttpsEndpoint>&secret=<URLEncodedNormalizedSecret>`
 *
 * Pure Kotlin (no Android `Uri` dependency) so it is 100% JVM unit-testable.
 */
object SyncPairingUri {
    private const val SCHEME_PREFIX = "ecutsync://"

    fun encode(endpoint: String, secret: String): Result<String> {
        val normalizedSecret = SyncCrypto.normalizeSecret(secret)
        if (normalizedSecret.length < 8) {
            return Result.failure(IllegalArgumentException("同步密钥至少需要 8 个字符"))
        }
        val validatedEndpoint = SyncCrypto.validateAndNormalizeEndpoint(endpoint).getOrElse {
            return Result.failure(it)
        }
        val encodedEndpoint = percentEncode(validatedEndpoint)
        val encodedSecret = percentEncode(normalizedSecret)
        return Result.success("ecutsync://pair?endpoint=$encodedEndpoint&secret=$encodedSecret")
    }

    fun decode(raw: String): Result<SyncPairingPayload> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("二维码内容为空"))
        }

        if (trimmed.lowercase(Locale.ROOT).startsWith(SCHEME_PREFIX)) {
            val queryIdx = trimmed.indexOf('?')
            if (queryIdx < 0 || queryIdx == trimmed.lastIndex) {
                return Result.failure(IllegalArgumentException("配对链接缺少参数"))
            }
            val query = trimmed.substring(queryIdx + 1).substringBefore('#')
            val params = LinkedHashMap<String, String>()
            for (part in query.split('&')) {
                if (part.isBlank()) continue
                val eq = part.indexOf('=')
                if (eq <= 0) continue
                val k = percentDecode(part.substring(0, eq)).trim().lowercase(Locale.ROOT)
                val v = percentDecode(part.substring(eq + 1))
                params[k] = v
            }

            val rawSecret = params["secret"].orEmpty()
            val normalizedSecret = SyncCrypto.normalizeSecret(rawSecret)
            if (normalizedSecret.length < 8) {
                return Result.failure(IllegalArgumentException("配对二维码缺少有效同步密钥"))
            }

            val rawEndpoint = params["endpoint"]?.trim()
            val validatedEndpoint = if (!rawEndpoint.isNullOrEmpty()) {
                SyncCrypto.validateAndNormalizeEndpoint(rawEndpoint).getOrElse { err ->
                    return Result.failure(
                        IllegalArgumentException(err.message ?: "配对二维码中的服务器地址必须使用 HTTPS")
                    )
                }
            } else {
                null
            }

            return Result.success(
                SyncPairingPayload(
                    endpoint = validatedEndpoint,
                    secret = normalizedSecret
                )
            )
        }

        // Plaintext secret fallback: >= 12 chars with no whitespace/newlines
        val hasWhitespace = trimmed.any { it.isWhitespace() }
        if (!hasWhitespace && trimmed.length >= 12) {
            return Result.success(
                SyncPairingPayload(
                    endpoint = null,
                    secret = trimmed
                )
            )
        }

        return Result.failure(
            IllegalArgumentException("无法识别的配对二维码，请扫描跨端同步二维码或纯密钥文本")
        )
    }

    private fun percentEncode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun percentDecode(value: String): String = try {
        URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")
    } catch (_: Exception) {
        value
    }
}
