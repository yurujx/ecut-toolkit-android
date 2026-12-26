package com.example.webview

import java.net.URI
import java.net.URLEncoder
import java.util.Locale

/**
 * Pure-Kotlin URL classification, HTTP 401 self-heal rewriting, and sanitized diagnostic
 * trace formatting for ECUT CAS / ehall / aTrust WebVPN login flows.
 */
object LoginUrlHelper {

    private val JSESSIONID_REGEX = Regex(";jsessionid=[^?&#]+", RegexOption.IGNORE_CASE)
    private val APP_ID_REGEX = Regex("(?:^|[?&])appId=([^&#]+)", RegexOption.IGNORE_CASE)

    private val NON_FORM_ATRUST_AUTH_PATHS = listOf(
        "/passport/v1/public/caslogin",
        "/passport/v1/auth/cas",
        "/controller/v1/public/verify"
    )

    const val ATRUST_FAST_SSO_URL = "https://172-20-130-13.atrust.ecut.edu.cn/sso/jziotlogin"

    fun stripJsessionId(url: String): String = url.replace(JSESSIONID_REGEX, "")

    fun isEcutAuthOrJwHost(url: String): Boolean {
        val host = extractHost(url).lowercase(Locale.ROOT)
        return host.contains("ehall") ||
            host.contains("authserver") ||
            host.contains("172.20.130.13") ||
            host.contains("172-20-130-13") ||
            host.contains("atrust")
    }

    fun isNonFormAtrustAuthEndpoint(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        return NON_FORM_ATRUST_AUTH_PATHS.any { lower.contains(it) }
    }

    fun isAtrustCasCallback(url: String): Boolean =
        url.lowercase(Locale.ROOT).contains("/passport/v1/auth/cas")

    fun isSpaHashLogin(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        return lower.contains("#/login") || lower.contains("portal/#!/login")
    }

    fun isLoginPageUrl(url: String): Boolean {
        if (isNonFormAtrustAuthEndpoint(url)) return false
        val lower = url.lowercase(Locale.ROOT)
        return lower.contains("login_slogin") ||
            lower.contains("/authserver/login") ||
            lower.contains("/cas/login") ||
            isSpaHashLogin(lower) ||
            (lower.contains("atrust") && (lower.contains("/login") || lower.contains("/passport/")))
    }

    fun buildCleanEhallServiceLoginUrl(ehallOrigin: String, appId: String): String {
        val cleanOrigin = ehallOrigin.trimEnd('/')
        val serviceTarget = "$cleanOrigin/appShow?appId=$appId"
        val encoded = URLEncoder.encode(serviceTarget, "UTF-8")
        return "$cleanOrigin/login?service=$encoded"
    }

    /**
     * Rewrites a failed HTTP 401 ECUT URL into a clean retry URL:
     * - Strips `;jsessionid=...`
     * - Rewrites `/appShow` into `<origin>/login?service=<encoded origin/appShow?appId=...>`
     * - Falls back from aTrust fast-path `/sso/jziotlogin` to aTrust ehall `/login?service=...`
     */
    fun buildHttp401SelfHealUrl(
        failedUrl: String,
        fallbackAppId: String,
        atrustEhallOrigin: String
    ): String? {
        if (!isEcutAuthOrJwHost(failedUrl)) return null
        val cleaned = stripJsessionId(failedUrl)
        val lower = cleaned.lowercase(Locale.ROOT)

        if (lower.contains("172-20-130-13.atrust.ecut.edu.cn/sso/jziotlogin")) {
            return buildCleanEhallServiceLoginUrl(atrustEhallOrigin, fallbackAppId)
        }

        if (lower.contains("/appshow")) {
            val origin = extractOrigin(cleaned) ?: return cleaned
            val appId = APP_ID_REGEX.find(cleaned)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
                ?: fallbackAppId
            return buildCleanEhallServiceLoginUrl(origin, appId)
        }

        return cleaned
    }

    /**
     * Extracts ONLY `host + path` (without query params, fragments, userinfo, or jsessionid)
     * for privacy-safe diagnostic traces.
     */
    fun sanitizeHostAndPath(url: String): String {
        if (url.isBlank()) return ""
        return try {
            val cleaned = stripJsessionId(url)
            val uri = URI(cleaned)
            val host = uri.host ?: return ""
            val path = uri.rawPath.orEmpty().ifBlank { "/" }
            val fragTag = if (isSpaHashLogin(cleaned)) "#/login" else ""
            "$host$path$fragTag"
        } catch (_: Exception) {
            stripJsessionId(url)
                .substringAfter("://", "")
                .substringBefore("?")
                .substringBefore("#")
                .substringAfter("@")
                .take(120)
        }
    }

    private fun extractHost(url: String): String = try {
        URI(stripJsessionId(url)).host.orEmpty()
    } catch (_: Exception) {
        url.substringAfter("://", "").substringBefore("/").substringBefore("?").substringBefore(":")
    }

    private fun extractOrigin(url: String): String? = try {
        val uri = URI(stripJsessionId(url))
        val scheme = uri.scheme ?: return null
        val host = uri.host ?: return null
        val port = if (uri.port != -1) ":${uri.port}" else ""
        "$scheme://$host$port"
    } catch (_: Exception) {
        null
    }
}
