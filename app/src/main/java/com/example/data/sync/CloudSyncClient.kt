package com.example.data.sync

import com.example.data.local.EcutRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

class SyncHttpException(
    val statusCode: Int,
    override val message: String
) : IOException(message)

sealed class MetaFetchResult {
    data object NotModified : MetaFetchResult()
    data class Ok(val meta: SyncMetaResponse) : MetaFetchResult()
}

sealed class ScopeFetchResult {
    data object NotModified : ScopeFetchResult()
    data class NotFound(val kdfSalt: String?) : ScopeFetchResult()
    data class Ok(val envelope: SyncEnvelope) : ScopeFetchResult()
}

sealed class ScopePutResult {
    data class Ok(val response: SyncPutResponse) : ScopePutResult()
    data class Conflict(val currentRev: Int, val latestEnvelope: SyncEnvelope?) : ScopePutResult()
}

data class CloudSyncSummary(
    val pulledScopes: List<SyncScope>,
    val pushedScopes: List<SyncScope>,
    val prefsApplied: Boolean,
    val coursesOrRemindersChanged: Boolean,
    val statusText: String
)

/**
 * Minimal HTTPS client talking to Cloudflare Workers (`https://sync.course.ysqgd.top`).
 * Enforces HTTPS-only endpoints, disables redirects so auth headers never leak cross-origin,
 * and caps response bodies to prevent memory exhaustion.
 */
class CloudSyncHttpClient {

    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 25_000
        private const val MAX_RESPONSE_BYTES = 4 * 1024 * 1024 // 4 MB safety cap
    }

    suspend fun fetchMeta(
        endpointUrl: String,
        vaultId: String,
        authToken: String,
        ifNoneMatchRev: Int? = null
    ): MetaFetchResult = withContext(Dispatchers.IO) {
        val baseUrl = SyncCrypto.validateAndNormalizeEndpoint(endpointUrl).getOrThrow()
        val conn = openConnection("$baseUrl/v1/sync/meta", "GET", vaultId, authToken)
        try {
            if (ifNoneMatchRev != null && ifNoneMatchRev > 0) {
                conn.setRequestProperty("If-None-Match", "\"$ifNoneMatchRev\"")
            }
            val code = conn.responseCode
            when (code) {
                304 -> MetaFetchResult.NotModified
                200 -> {
                    val body = readBoundedString(conn.inputStream)
                    MetaFetchResult.Ok(SyncJsonCodec.parseMetaResponse(body))
                }
                else -> throw mapHttpError(code, readErrorBody(conn))
            }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun fetchScope(
        endpointUrl: String,
        vaultId: String,
        authToken: String,
        scope: SyncScope,
        ifNoneMatchRev: Int? = null
    ): ScopeFetchResult = withContext(Dispatchers.IO) {
        val baseUrl = SyncCrypto.validateAndNormalizeEndpoint(endpointUrl).getOrThrow()
        val conn = openConnection("$baseUrl/v1/sync/scopes/${scope.wireName}", "GET", vaultId, authToken)
        try {
            if (ifNoneMatchRev != null && ifNoneMatchRev > 0) {
                conn.setRequestProperty("If-None-Match", "\"$ifNoneMatchRev\"")
            }
            val code = conn.responseCode
            when (code) {
                304 -> ScopeFetchResult.NotModified
                404 -> {
                    val errText = readErrorBody(conn)
                    val salt = try {
                        val obj = JSONObject(errText)
                        if (obj.has("kdfSalt") && !obj.isNull("kdfSalt")) {
                            obj.optString("kdfSalt").takeIf { it.isNotBlank() }
                        } else null
                    } catch (_: Exception) {
                        null
                    }
                    ScopeFetchResult.NotFound(salt)
                }
                200 -> {
                    val body = readBoundedString(conn.inputStream)
                    val env = SyncJsonCodec.parseEnvelope(body)
                        ?: throw SyncHttpException(500, "云端密文信封格式异常")
                    ScopeFetchResult.Ok(env)
                }
                else -> throw mapHttpError(code, readErrorBody(conn))
            }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun putScope(
        endpointUrl: String,
        vaultId: String,
        authToken: String,
        scope: SyncScope,
        expectedRev: Int,
        envelope: SyncEnvelope,
        clientDeviceId: String
    ): ScopePutResult = withContext(Dispatchers.IO) {
        val baseUrl = SyncCrypto.validateAndNormalizeEndpoint(endpointUrl).getOrThrow()
        val conn = openConnection("$baseUrl/v1/sync/scopes/${scope.wireName}", "PUT", vaultId, authToken)
        try {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setRequestProperty("If-Match", "\"$expectedRev\"")
            val jsonBytes = SyncJsonCodec.encodePutEnvelopeBody(envelope, clientDeviceId).toByteArray(Charsets.UTF_8)
            conn.outputStream.use { out ->
                out.write(jsonBytes)
                out.flush()
            }
            val code = conn.responseCode
            when (code) {
                200 -> {
                    val body = readBoundedString(conn.inputStream)
                    ScopePutResult.Ok(SyncJsonCodec.parsePutResponse(body))
                }
                409 -> {
                    val errText = readErrorBody(conn)
                    val currentRev = try {
                        JSONObject(errText).optInt("currentRev", expectedRev)
                    } catch (_: Exception) {
                        expectedRev
                    }
                    val latestEnv = try {
                        SyncJsonCodec.parseEnvelope(errText)
                    } catch (_: Exception) {
                        null
                    }
                    ScopePutResult.Conflict(currentRev = currentRev, latestEnvelope = latestEnv)
                }
                else -> throw mapHttpError(code, readErrorBody(conn))
            }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun deleteVault(
        endpointUrl: String,
        vaultId: String,
        authToken: String
    ): Boolean = withContext(Dispatchers.IO) {
        val baseUrl = SyncCrypto.validateAndNormalizeEndpoint(endpointUrl).getOrThrow()
        val conn = openConnection("$baseUrl/v1/sync/vault", "DELETE", vaultId, authToken)
        try {
            val code = conn.responseCode
            when (code) {
                200, 204, 404 -> true
                else -> throw mapHttpError(code, readErrorBody(conn))
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun openConnection(
        urlStr: String,
        method: String,
        vaultId: String,
        authToken: String
    ): HttpURLConnection {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection)
        conn.requestMethod = method
        conn.instanceFollowRedirects = false
        conn.connectTimeout = CONNECT_TIMEOUT_MS
        conn.readTimeout = READ_TIMEOUT_MS
        conn.useCaches = false
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("X-ECUT-Vault-Id", vaultId)
        conn.setRequestProperty("Authorization", "Bearer $authToken")
        return conn
    }

    private fun readErrorBody(conn: HttpURLConnection): String {
        val stream = conn.errorStream ?: return ""
        return try {
            readBoundedString(stream)
        } catch (_: Exception) {
            ""
        }
    }

    private fun readBoundedString(input: InputStream): String {
        input.use { stream ->
            val baos = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val n = stream.read(buf)
                if (n < 0) break
                total += n
                if (total > MAX_RESPONSE_BYTES) {
                    throw SyncHttpException(413, "云端响应数据超过安全体积上限")
                }
                baos.write(buf, 0, n)
            }
            return baos.toString("UTF-8")
        }
    }

    private fun mapHttpError(statusCode: Int, body: String): SyncHttpException {
        val errCode = try {
            JSONObject(body).optString("error", "")
        } catch (_: Exception) {
            ""
        }
        val msg = when (statusCode) {
            401 -> "云端认证失败，请核对同步密钥是否一致"
            413 -> "单分片加密数据超过 3MB 上限"
            428 -> "云端版本校验头缺失，请重试"
            in 500..599 -> "同步服务器暂时异常 ($statusCode)"
            else -> if (errCode.isNotBlank()) "云同步请求失败 ($statusCode: $errCode)" else "云同步请求失败 ($statusCode)"
        }
        return SyncHttpException(statusCode, msg)
    }
}

/**
 * Coordinates 4-scope bidirectional E2EE cloud sync (`manual_courses`, `reminders`, `prefs`, `edu_snapshot`)
 * with optimistic locking (`If-Match` / `If-None-Match`) and `409 Conflict` pull-merge-retry.
 */
class CloudSyncCoordinator(
    private val repository: EcutRepository,
    private val store: CloudSyncStore,
    private val httpClient: CloudSyncHttpClient = CloudSyncHttpClient()
) {
    companion object {
        private const val MAX_CONFLICT_RETRIES = 3
        private const val TOMBSTONE_RETENTION_DAYS = 60L
    }

    private val syncMutex = Mutex()

    suspend fun syncAll(force: Boolean = false): CloudSyncSummary = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            val secret = store.loadSecret()
            if (secret.isBlank()) {
                throw SyncCryptoException(SyncCryptoException.ErrorCode.INVALID_SECRET, "请先填写同步密钥")
            }
            val endpoint = SyncCrypto.validateAndNormalizeEndpoint(store.endpointUrl).getOrThrow()
            val vaultId = SyncCrypto.deriveVaultId(secret)
            val authToken = SyncCrypto.deriveAuthToken(secret)
            val deviceId = repository.getOrCreateDeviceSyncId()

            // Skip conditional If-None-Match on meta when forcing sync or when local scopes have pending edits
            val metaIfNoneMatch = if (!force && !store.anyScopeDirty() && store.globalRev > 0) {
                store.globalRev
            } else {
                null
            }

            val meta = when (val res = httpClient.fetchMeta(endpoint, vaultId, authToken, metaIfNoneMatch)) {
                is MetaFetchResult.NotModified -> {
                    val now = System.currentTimeMillis()
                    store.lastSyncMillis = now
                    store.lastSyncStatusText = "云端已是最新（rev ${store.globalRev}）"
                    return@withContext CloudSyncSummary(
                        pulledScopes = emptyList(),
                        pushedScopes = emptyList(),
                        prefsApplied = false,
                        coursesOrRemindersChanged = false,
                        statusText = store.lastSyncStatusText
                    )
                }
                is MetaFetchResult.Ok -> res.meta
            }

            // Adopt canonical vault salt from server if present; generate once only for brand-new vaults
            var activeSalt = meta.kdfSalt?.takeIf { isValidSalt16(it) }
                ?: store.kdfSaltBase64?.takeIf { isValidSalt16(it) }
                ?: SyncCrypto.generateRandomSaltBase64()
            if (!meta.kdfSalt.isNullOrBlank() && isValidSalt16(meta.kdfSalt)) {
                store.kdfSaltBase64 = meta.kdfSalt
            }

            val pulled = mutableListOf<SyncScope>()
            val pushed = mutableListOf<SyncScope>()
            var prefsApplied = false
            var coursesOrRemindersChanged = false
            var latestGlobalRev = meta.globalRev

            // Sync each scope independently so a reminder toggle never rewrites full grades snapshot
            for (scope in SyncScope.entries) {
                val remoteRev = meta.scopes[scope.wireName]?.rev ?: 0
                val localRev = store.scopeRev(scope)
                val isDirty = store.isScopeDirty(scope)

                // Fast skip: remote matches our last synced rev, not dirty, and not forced when vault exists
                if (!isDirty && remoteRev == localRev && (remoteRev > 0 || !force)) {
                    continue
                }

                val outcome = when (scope) {
                    SyncScope.MANUAL_COURSES -> syncManualCoursesScope(
                        endpoint, vaultId, authToken, secret, deviceId, activeSalt, remoteRev, localRev, isDirty, force
                    )
                    SyncScope.REMINDERS -> syncRemindersScope(
                        endpoint, vaultId, authToken, secret, deviceId, activeSalt, remoteRev, localRev, isDirty, force
                    )
                    SyncScope.PREFS -> syncPrefsScope(
                        endpoint, vaultId, authToken, secret, deviceId, activeSalt, remoteRev, localRev, isDirty, force
                    )
                    SyncScope.EDU_SNAPSHOT -> syncEduSnapshotScope(
                        endpoint, vaultId, authToken, secret, deviceId, activeSalt, remoteRev, localRev, isDirty, force
                    )
                }

                if (outcome.updatedSalt != null && isValidSalt16(outcome.updatedSalt)) {
                    activeSalt = outcome.updatedSalt
                    store.kdfSaltBase64 = activeSalt
                }
                if (outcome.newGlobalRev > latestGlobalRev) {
                    latestGlobalRev = outcome.newGlobalRev
                }
                if (outcome.pulled) {
                    pulled.add(scope)
                    if (scope == SyncScope.PREFS) prefsApplied = true
                    if (scope == SyncScope.MANUAL_COURSES || scope == SyncScope.REMINDERS || scope == SyncScope.EDU_SNAPSHOT) {
                        coursesOrRemindersChanged = true
                    }
                }
                if (outcome.pushed) {
                    pushed.add(scope)
                }
            }

            val now = System.currentTimeMillis()
            store.globalRev = latestGlobalRev
            store.lastSyncMillis = now
            val statusText = buildStatusSummary(pulled, pushed, latestGlobalRev)
            store.lastSyncStatusText = statusText

            CloudSyncSummary(
                pulledScopes = pulled,
                pushedScopes = pushed,
                prefsApplied = prefsApplied,
                coursesOrRemindersChanged = coursesOrRemindersChanged,
                statusText = statusText
            )
        }
    }

    suspend fun deleteRemoteVault(): Boolean = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            val secret = store.loadSecret()
            if (secret.isBlank()) return@withContext true
            val endpoint = SyncCrypto.validateAndNormalizeEndpoint(store.endpointUrl).getOrThrow()
            val vaultId = SyncCrypto.deriveVaultId(secret)
            val authToken = SyncCrypto.deriveAuthToken(secret)
            httpClient.deleteVault(endpoint, vaultId, authToken)
        }
    }

    private data class ScopeSyncOutcome(
        val pulled: Boolean = false,
        val pushed: Boolean = false,
        val updatedSalt: String? = null,
        val newGlobalRev: Int = 0
    )

    // --- Scope 1: manual_courses ---

    private suspend fun syncManualCoursesScope(
        endpoint: String,
        vaultId: String,
        authToken: String,
        secret: String,
        deviceId: String,
        initialSalt: String,
        initialRemoteRev: Int,
        localRev: Int,
        isDirty: Boolean,
        force: Boolean
    ): ScopeSyncOutcome {
        var salt = initialSalt
        var expectedRev = initialRemoteRev
        val cutoff = System.currentTimeMillis() - TOMBSTONE_RETENTION_DAYS * 86_400_000L

        var remoteList: List<SyncCourseDTO> = emptyList()
        var remoteEnvelope: SyncEnvelope? = null

        if (expectedRev > 0) {
            when (val res = httpClient.fetchScope(endpoint, vaultId, authToken, SyncScope.MANUAL_COURSES, null)) {
                is ScopeFetchResult.Ok -> {
                    remoteEnvelope = res.envelope
                    expectedRev = res.envelope.rev ?: expectedRev
                    if (isValidSalt16(res.envelope.salt)) salt = res.envelope.salt
                    val plain = SyncCrypto.decrypt(res.envelope, secret, vaultId, SyncScope.MANUAL_COURSES)
                    remoteList = SyncJsonCodec.decodeManualCourses(plain).courses
                }
                is ScopeFetchResult.NotFound -> {
                    expectedRev = 0
                    res.kdfSalt?.takeIf { isValidSalt16(it) }?.let { salt = it }
                }
                is ScopeFetchResult.NotModified -> Unit
            }
        }

        val localList = repository.exportAllManualCoursesForSync().map { it.toSyncDto(deviceId) }
        if (expectedRev == 0 && localList.isEmpty() && !isDirty) {
            return ScopeSyncOutcome(updatedSalt = salt)
        }

        var merged = SyncMerger.mergeCourses(localList, remoteList, cutoff)
        var didPull = false
        if (!SyncMerger.areCoursesEquivalent(localList, merged)) {
            repository.applyMergedManualCourses(merged.map { it.toCourseEntity(forceManual = true) })
            didPull = true
        }

        val needPush = if (expectedRev == 0) {
            merged.isNotEmpty()
        } else {
            !SyncMerger.areCoursesEquivalent(merged, remoteList)
        }

        if (!needPush) {
            store.setScopeRev(SyncScope.MANUAL_COURSES, expectedRev)
            store.setScopeDirty(SyncScope.MANUAL_COURSES, false)
            return ScopeSyncOutcome(pulled = didPull, pushed = false, updatedSalt = salt)
        }

        // Push with optimistic locking + 409 conflict retry loop
        for (attempt in 0..MAX_CONFLICT_RETRIES) {
            val payloadBytes = SyncJsonCodec.encodeManualCourses(SyncManualCoursesPayload(courses = merged))
            val env = SyncCrypto.encrypt(
                plaintext = payloadBytes,
                secret = secret,
                saltBase64 = salt,
                vaultId = vaultId,
                scope = SyncScope.MANUAL_COURSES
            )
            when (val putRes = httpClient.putScope(endpoint, vaultId, authToken, SyncScope.MANUAL_COURSES, expectedRev, env, deviceId)) {
                is ScopePutResult.Ok -> {
                    store.setScopeRev(SyncScope.MANUAL_COURSES, putRes.response.rev)
                    store.setScopeDirty(SyncScope.MANUAL_COURSES, false)
                    return ScopeSyncOutcome(
                        pulled = didPull,
                        pushed = true,
                        updatedSalt = putRes.response.salt.takeIf { isValidSalt16(it) } ?: salt,
                        newGlobalRev = putRes.response.globalRev
                    )
                }
                is ScopePutResult.Conflict -> {
                    expectedRev = putRes.currentRev
                    val latestEnv = putRes.latestEnvelope ?: fetchEnvelopeOnConflict(endpoint, vaultId, authToken, SyncScope.MANUAL_COURSES)
                    if (latestEnv != null) {
                        if (isValidSalt16(latestEnv.salt)) salt = latestEnv.salt
                        val latestPlain = SyncCrypto.decrypt(latestEnv, secret, vaultId, SyncScope.MANUAL_COURSES)
                        val latestRemote = SyncJsonCodec.decodeManualCourses(latestPlain).courses
                        val freshLocal = repository.exportAllManualCoursesForSync().map { it.toSyncDto(deviceId) }
                        merged = SyncMerger.mergeCourses(freshLocal, latestRemote, cutoff)
                        if (!SyncMerger.areCoursesEquivalent(freshLocal, merged)) {
                            repository.applyMergedManualCourses(merged.map { it.toCourseEntity(forceManual = true) })
                            didPull = true
                        }
                        if (SyncMerger.areCoursesEquivalent(merged, latestRemote)) {
                            store.setScopeRev(SyncScope.MANUAL_COURSES, expectedRev)
                            store.setScopeDirty(SyncScope.MANUAL_COURSES, false)
                            return ScopeSyncOutcome(pulled = didPull, pushed = false, updatedSalt = salt)
                        }
                    }
                    if (attempt == MAX_CONFLICT_RETRIES) {
                        throw SyncHttpException(409, "手动课表同步冲突次数过多，请稍后重试")
                    }
                }
            }
        }
        return ScopeSyncOutcome(pulled = didPull, pushed = false, updatedSalt = salt)
    }

    // --- Scope 2: reminders ---

    private suspend fun syncRemindersScope(
        endpoint: String,
        vaultId: String,
        authToken: String,
        secret: String,
        deviceId: String,
        initialSalt: String,
        initialRemoteRev: Int,
        localRev: Int,
        isDirty: Boolean,
        force: Boolean
    ): ScopeSyncOutcome {
        var salt = initialSalt
        var expectedRev = initialRemoteRev
        val cutoff = System.currentTimeMillis() - TOMBSTONE_RETENTION_DAYS * 86_400_000L

        var remoteList: List<SyncReminderDTO> = emptyList()
        if (expectedRev > 0) {
            when (val res = httpClient.fetchScope(endpoint, vaultId, authToken, SyncScope.REMINDERS, null)) {
                is ScopeFetchResult.Ok -> {
                    expectedRev = res.envelope.rev ?: expectedRev
                    if (isValidSalt16(res.envelope.salt)) salt = res.envelope.salt
                    val plain = SyncCrypto.decrypt(res.envelope, secret, vaultId, SyncScope.REMINDERS)
                    remoteList = SyncJsonCodec.decodeReminders(plain).reminders
                }
                is ScopeFetchResult.NotFound -> {
                    expectedRev = 0
                    res.kdfSalt?.takeIf { isValidSalt16(it) }?.let { salt = it }
                }
                is ScopeFetchResult.NotModified -> Unit
            }
        }

        val localList = repository.exportAllRemindersForSync().map { it.toSyncDto(deviceId) }
        if (expectedRev == 0 && localList.isEmpty() && !isDirty) {
            return ScopeSyncOutcome(updatedSalt = salt)
        }

        var merged = SyncMerger.mergeReminders(localList, remoteList, cutoff)
        var didPull = false
        if (!SyncMerger.areRemindersEquivalent(localList, merged)) {
            repository.applyMergedReminders(merged.map { it.toReminderEntity() })
            didPull = true
        }

        val needPush = if (expectedRev == 0) {
            merged.isNotEmpty()
        } else {
            !SyncMerger.areRemindersEquivalent(merged, remoteList)
        }

        if (!needPush) {
            store.setScopeRev(SyncScope.REMINDERS, expectedRev)
            store.setScopeDirty(SyncScope.REMINDERS, false)
            return ScopeSyncOutcome(pulled = didPull, pushed = false, updatedSalt = salt)
        }

        for (attempt in 0..MAX_CONFLICT_RETRIES) {
            val payloadBytes = SyncJsonCodec.encodeReminders(SyncRemindersPayload(reminders = merged))
            val env = SyncCrypto.encrypt(
                plaintext = payloadBytes,
                secret = secret,
                saltBase64 = salt,
                vaultId = vaultId,
                scope = SyncScope.REMINDERS
            )
            when (val putRes = httpClient.putScope(endpoint, vaultId, authToken, SyncScope.REMINDERS, expectedRev, env, deviceId)) {
                is ScopePutResult.Ok -> {
                    store.setScopeRev(SyncScope.REMINDERS, putRes.response.rev)
                    store.setScopeDirty(SyncScope.REMINDERS, false)
                    return ScopeSyncOutcome(
                        pulled = didPull,
                        pushed = true,
                        updatedSalt = putRes.response.salt.takeIf { isValidSalt16(it) } ?: salt,
                        newGlobalRev = putRes.response.globalRev
                    )
                }
                is ScopePutResult.Conflict -> {
                    expectedRev = putRes.currentRev
                    val latestEnv = putRes.latestEnvelope ?: fetchEnvelopeOnConflict(endpoint, vaultId, authToken, SyncScope.REMINDERS)
                    if (latestEnv != null) {
                        if (isValidSalt16(latestEnv.salt)) salt = latestEnv.salt
                        val latestPlain = SyncCrypto.decrypt(latestEnv, secret, vaultId, SyncScope.REMINDERS)
                        val latestRemote = SyncJsonCodec.decodeReminders(latestPlain).reminders
                        val freshLocal = repository.exportAllRemindersForSync().map { it.toSyncDto(deviceId) }
                        merged = SyncMerger.mergeReminders(freshLocal, latestRemote, cutoff)
                        if (!SyncMerger.areRemindersEquivalent(freshLocal, merged)) {
                            repository.applyMergedReminders(merged.map { it.toReminderEntity() })
                            didPull = true
                        }
                        if (SyncMerger.areRemindersEquivalent(merged, latestRemote)) {
                            store.setScopeRev(SyncScope.REMINDERS, expectedRev)
                            store.setScopeDirty(SyncScope.REMINDERS, false)
                            return ScopeSyncOutcome(pulled = didPull, pushed = false, updatedSalt = salt)
                        }
                    }
                    if (attempt == MAX_CONFLICT_RETRIES) {
                        throw SyncHttpException(409, "课程提醒同步冲突次数过多，请稍后重试")
                    }
                }
            }
        }
        return ScopeSyncOutcome(pulled = didPull, pushed = false, updatedSalt = salt)
    }

    // --- Scope 3: prefs ---

    private suspend fun syncPrefsScope(
        endpoint: String,
        vaultId: String,
        authToken: String,
        secret: String,
        deviceId: String,
        initialSalt: String,
        initialRemoteRev: Int,
        localRev: Int,
        isDirty: Boolean,
        force: Boolean
    ): ScopeSyncOutcome {
        var salt = initialSalt
        var expectedRev = initialRemoteRev

        var remotePrefs: SyncPrefsPayload? = null
        if (expectedRev > 0) {
            when (val res = httpClient.fetchScope(endpoint, vaultId, authToken, SyncScope.PREFS, null)) {
                is ScopeFetchResult.Ok -> {
                    expectedRev = res.envelope.rev ?: expectedRev
                    if (isValidSalt16(res.envelope.salt)) salt = res.envelope.salt
                    val plain = SyncCrypto.decrypt(res.envelope, secret, vaultId, SyncScope.PREFS)
                    remotePrefs = SyncJsonCodec.decodePrefs(plain)
                }
                is ScopeFetchResult.NotFound -> {
                    expectedRev = 0
                    res.kdfSalt?.takeIf { isValidSalt16(it) }?.let { salt = it }
                }
                is ScopeFetchResult.NotModified -> Unit
            }
        }

        val localPayload = buildLocalPrefsPayload(deviceId, ensureNonZeroTimestamp = (expectedRev == 0))
        if (remotePrefs != null) {
            if (SyncMerger.shouldPreferSnapshot(
                    remotePrefs.updatedAtMillis,
                    remotePrefs.updatedByDeviceId,
                    localPayload.updatedAtMillis,
                    localPayload.updatedByDeviceId
                )
            ) {
                applyRemotePrefs(remotePrefs)
                store.setScopeRev(SyncScope.PREFS, expectedRev)
                store.setScopeDirty(SyncScope.PREFS, false)
                return ScopeSyncOutcome(pulled = true, pushed = false, updatedSalt = salt)
            }
            if (remotePrefs == localPayload) {
                store.setScopeRev(SyncScope.PREFS, expectedRev)
                store.setScopeDirty(SyncScope.PREFS, false)
                return ScopeSyncOutcome(pulled = false, pushed = false, updatedSalt = salt)
            }
        }

        var payloadToPush = if (localPayload.updatedAtMillis <= 0L) {
            val now = System.currentTimeMillis()
            repository.setPrefsMetadata(now, deviceId)
            localPayload.copy(updatedAtMillis = now, updatedByDeviceId = deviceId)
        } else {
            localPayload
        }

        for (attempt in 0..MAX_CONFLICT_RETRIES) {
            val bytes = SyncJsonCodec.encodePrefs(payloadToPush)
            val env = SyncCrypto.encrypt(
                plaintext = bytes,
                secret = secret,
                saltBase64 = salt,
                vaultId = vaultId,
                scope = SyncScope.PREFS
            )
            when (val putRes = httpClient.putScope(endpoint, vaultId, authToken, SyncScope.PREFS, expectedRev, env, deviceId)) {
                is ScopePutResult.Ok -> {
                    store.setScopeRev(SyncScope.PREFS, putRes.response.rev)
                    store.setScopeDirty(SyncScope.PREFS, false)
                    return ScopeSyncOutcome(
                        pulled = false,
                        pushed = true,
                        updatedSalt = putRes.response.salt.takeIf { isValidSalt16(it) } ?: salt,
                        newGlobalRev = putRes.response.globalRev
                    )
                }
                is ScopePutResult.Conflict -> {
                    expectedRev = putRes.currentRev
                    val latestEnv = putRes.latestEnvelope ?: fetchEnvelopeOnConflict(endpoint, vaultId, authToken, SyncScope.PREFS)
                    if (latestEnv != null) {
                        if (isValidSalt16(latestEnv.salt)) salt = latestEnv.salt
                        val latestRemote = SyncJsonCodec.decodePrefs(
                            SyncCrypto.decrypt(latestEnv, secret, vaultId, SyncScope.PREFS)
                        )
                        if (SyncMerger.shouldPreferSnapshot(
                                latestRemote.updatedAtMillis,
                                latestRemote.updatedByDeviceId,
                                payloadToPush.updatedAtMillis,
                                payloadToPush.updatedByDeviceId
                            )
                        ) {
                            applyRemotePrefs(latestRemote)
                            store.setScopeRev(SyncScope.PREFS, expectedRev)
                            store.setScopeDirty(SyncScope.PREFS, false)
                            return ScopeSyncOutcome(pulled = true, pushed = false, updatedSalt = salt)
                        }
                    }
                    if (attempt == MAX_CONFLICT_RETRIES) {
                        throw SyncHttpException(409, "偏好设置同步冲突次数过多，请稍后重试")
                    }
                }
            }
        }
        return ScopeSyncOutcome(updatedSalt = salt)
    }

    // --- Scope 4: edu_snapshot ---

    private suspend fun syncEduSnapshotScope(
        endpoint: String,
        vaultId: String,
        authToken: String,
        secret: String,
        deviceId: String,
        initialSalt: String,
        initialRemoteRev: Int,
        localRev: Int,
        isDirty: Boolean,
        force: Boolean
    ): ScopeSyncOutcome {
        var salt = initialSalt
        var expectedRev = initialRemoteRev

        var remoteSnap: SyncEduSnapshotPayload? = null
        if (expectedRev > 0) {
            when (val res = httpClient.fetchScope(endpoint, vaultId, authToken, SyncScope.EDU_SNAPSHOT, null)) {
                is ScopeFetchResult.Ok -> {
                    expectedRev = res.envelope.rev ?: expectedRev
                    if (isValidSalt16(res.envelope.salt)) salt = res.envelope.salt
                    val plain = SyncCrypto.decrypt(res.envelope, secret, vaultId, SyncScope.EDU_SNAPSHOT)
                    remoteSnap = SyncJsonCodec.decodeEduSnapshot(plain)
                }
                is ScopeFetchResult.NotFound -> {
                    expectedRev = 0
                    res.kdfSalt?.takeIf { isValidSalt16(it) }?.let { salt = it }
                }
                is ScopeFetchResult.NotModified -> Unit
            }
        }

        val localCourses = CourseDedupeUtils.dedupeOfficialCourseDtos(
            repository.exportAllOfficialCoursesForSync().map { it.toSyncDto(deviceId) }
        )
        val localGrades = repository.exportAllGradesForSync().map { it.toSyncDto() }
        val storedTs = repository.getEduSnapshotUpdatedAtMillis()
        val storedDev = repository.getEduSnapshotUpdatedByDeviceId().ifBlank { deviceId }
        val hasLocalData = localCourses.isNotEmpty() || localGrades.isNotEmpty()

        if (expectedRev == 0 && !hasLocalData) {
            store.setScopeDirty(SyncScope.EDU_SNAPSHOT, false)
            return ScopeSyncOutcome(updatedSalt = salt)
        }

        val effectiveLocalTs = when {
            storedTs > 0L -> storedTs
            hasLocalData && expectedRev == 0 -> System.currentTimeMillis()
            hasLocalData -> localCourses.maxOfOrNull { it.updatedAtMillis }?.takeIf { it > 0L } ?: 1L
            else -> 0L
        }

        val localSnap = SyncEduSnapshotPayload(
            updatedAtMillis = effectiveLocalTs,
            updatedByDeviceId = storedDev,
            courses = localCourses,
            grades = localGrades
        )

        var mergedSnap = if (remoteSnap != null) {
            SyncMerger.mergeEduSnapshots(localSnap, remoteSnap)
        } else {
            val pushTs = if (storedTs > 0L) storedTs else effectiveLocalTs.coerceAtLeast(System.currentTimeMillis())
            localSnap.copy(updatedAtMillis = pushTs)
        }

        var didPull = false
        if (!SyncMerger.areEduSnapshotsEquivalent(localSnap, mergedSnap)) {
            repository.applyRemoteEduSnapshot(
                officialCourses = mergedSnap.courses.map { it.toCourseEntity(forceManual = false) },
                grades = mergedSnap.grades.map { it.toGradeEntity() },
                updatedAtMillis = mergedSnap.updatedAtMillis,
                updatedByDeviceId = mergedSnap.updatedByDeviceId
            )
            didPull = true
        } else if (remoteSnap != null && mergedSnap.updatedAtMillis > storedTs) {
            repository.setEduSnapshotMetadata(mergedSnap.updatedAtMillis, mergedSnap.updatedByDeviceId)
        }

        val hasMergedData = mergedSnap.courses.isNotEmpty() || mergedSnap.grades.isNotEmpty()
        val needPush = if (expectedRev == 0) {
            hasMergedData
        } else {
            remoteSnap == null || !SyncMerger.areEduSnapshotsEquivalent(mergedSnap, remoteSnap)
        }

        if (!needPush) {
            store.setScopeRev(SyncScope.EDU_SNAPSHOT, expectedRev)
            store.setScopeDirty(SyncScope.EDU_SNAPSHOT, false)
            return ScopeSyncOutcome(pulled = didPull, pushed = false, updatedSalt = salt)
        }

        if (mergedSnap.updatedAtMillis <= 0L) {
            val pushTs = System.currentTimeMillis()
            mergedSnap = mergedSnap.copy(updatedAtMillis = pushTs, updatedByDeviceId = deviceId)
            repository.setEduSnapshotMetadata(pushTs, deviceId)
        }

        for (attempt in 0..MAX_CONFLICT_RETRIES) {
            val bytes = SyncJsonCodec.encodeEduSnapshot(mergedSnap)
            val env = SyncCrypto.encrypt(
                plaintext = bytes,
                secret = secret,
                saltBase64 = salt,
                vaultId = vaultId,
                scope = SyncScope.EDU_SNAPSHOT
            )
            when (val putRes = httpClient.putScope(endpoint, vaultId, authToken, SyncScope.EDU_SNAPSHOT, expectedRev, env, deviceId)) {
                is ScopePutResult.Ok -> {
                    store.setScopeRev(SyncScope.EDU_SNAPSHOT, putRes.response.rev)
                    store.setScopeDirty(SyncScope.EDU_SNAPSHOT, false)
                    return ScopeSyncOutcome(
                        pulled = didPull,
                        pushed = true,
                        updatedSalt = putRes.response.salt.takeIf { isValidSalt16(it) } ?: salt,
                        newGlobalRev = putRes.response.globalRev
                    )
                }
                is ScopePutResult.Conflict -> {
                    expectedRev = putRes.currentRev
                    val latestEnv = putRes.latestEnvelope ?: fetchEnvelopeOnConflict(endpoint, vaultId, authToken, SyncScope.EDU_SNAPSHOT)
                    if (latestEnv != null) {
                        if (isValidSalt16(latestEnv.salt)) salt = latestEnv.salt
                        val latestRemote = SyncJsonCodec.decodeEduSnapshot(
                            SyncCrypto.decrypt(latestEnv, secret, vaultId, SyncScope.EDU_SNAPSHOT)
                        )
                        val freshLocalCourses = CourseDedupeUtils.dedupeOfficialCourseDtos(
                            repository.exportAllOfficialCoursesForSync().map { it.toSyncDto(deviceId) }
                        )
                        val freshLocalGrades = repository.exportAllGradesForSync().map { it.toSyncDto() }
                        val freshLocalSnap = SyncEduSnapshotPayload(
                            updatedAtMillis = repository.getEduSnapshotUpdatedAtMillis(),
                            updatedByDeviceId = repository.getEduSnapshotUpdatedByDeviceId().ifBlank { deviceId },
                            courses = freshLocalCourses,
                            grades = freshLocalGrades
                        )
                        mergedSnap = SyncMerger.mergeEduSnapshots(freshLocalSnap, latestRemote)
                        if (!SyncMerger.areEduSnapshotsEquivalent(freshLocalSnap, mergedSnap)) {
                            repository.applyRemoteEduSnapshot(
                                officialCourses = mergedSnap.courses.map { it.toCourseEntity(forceManual = false) },
                                grades = mergedSnap.grades.map { it.toGradeEntity() },
                                updatedAtMillis = mergedSnap.updatedAtMillis,
                                updatedByDeviceId = mergedSnap.updatedByDeviceId
                            )
                            didPull = true
                        }
                        if (SyncMerger.areEduSnapshotsEquivalent(mergedSnap, latestRemote)) {
                            store.setScopeRev(SyncScope.EDU_SNAPSHOT, expectedRev)
                            store.setScopeDirty(SyncScope.EDU_SNAPSHOT, false)
                            return ScopeSyncOutcome(pulled = didPull, pushed = false, updatedSalt = salt)
                        }
                    }
                    if (attempt == MAX_CONFLICT_RETRIES) {
                        throw SyncHttpException(409, "教务快照同步冲突次数过多，请稍后重试")
                    }
                }
            }
        }
        return ScopeSyncOutcome(pulled = didPull, pushed = false, updatedSalt = salt)
    }

    private suspend fun fetchEnvelopeOnConflict(
        endpoint: String,
        vaultId: String,
        authToken: String,
        scope: SyncScope
    ): SyncEnvelope? {
        return when (val res = httpClient.fetchScope(endpoint, vaultId, authToken, scope, null)) {
            is ScopeFetchResult.Ok -> res.envelope
            else -> null
        }
    }

    private fun buildLocalPrefsPayload(deviceId: String, ensureNonZeroTimestamp: Boolean): SyncPrefsPayload {
        val ts = repository.getPrefsUpdatedAtMillis()
        val effectiveTs = if (ts <= 0L && ensureNonZeroTimestamp) System.currentTimeMillis() else ts
        val dev = repository.getPrefsUpdatedByDeviceId().ifBlank { deviceId }
        return SyncPrefsPayload(
            updatedAtMillis = effectiveTs,
            updatedByDeviceId = dev,
            courseColorOverrides = repository.getCourseColorOverrides(),
            semesterFirstMondays = repository.getAllSavedSemesterFirstMondays(store.firstMondayKeySeparator),
            totalWeeks = repository.getDefaultTotalWeeks(),
            showWeekend = repository.isShowWeekend(),
            preClassNotifyEnabled = repository.isPreClassNotifyEnabled(),
            preClassLeadMinutes = repository.getPreClassLeadMinutes()
        )
    }

    private fun applyRemotePrefs(remote: SyncPrefsPayload) {
        repository.replaceCourseColorOverrides(remote.courseColorOverrides)
        val detectedSep = repository.applySyncedSemesterFirstMondays(remote.semesterFirstMondays)
        if (detectedSep != null) {
            store.firstMondayKeySeparator = detectedSep
        }
        repository.saveDefaultTotalWeeks(remote.totalWeeks)
        repository.saveShowWeekend(remote.showWeekend)
        repository.savePreClassNotifyEnabled(remote.preClassNotifyEnabled)
        repository.savePreClassLeadMinutes(remote.preClassLeadMinutes)
        repository.setPrefsMetadata(remote.updatedAtMillis, remote.updatedByDeviceId)
    }

    private fun isValidSalt16(saltBase64: String?): Boolean {
        if (saltBase64.isNullOrBlank()) return false
        val decoded = SyncBase64.decode(saltBase64) ?: return false
        return decoded.size == 16
    }

    private fun buildStatusSummary(
        pulled: List<SyncScope>,
        pushed: List<SyncScope>,
        globalRev: Int
    ): String {
        val parts = mutableListOf<String>()
        if (pulled.isNotEmpty()) {
            parts.add("拉取 ${pulled.joinToString("、") { it.displayName }}")
        }
        if (pushed.isNotEmpty()) {
            parts.add("上传 ${pushed.joinToString("、") { it.displayName }}")
        }
        return if (parts.isEmpty()) {
            "云端已是最新（rev $globalRev）"
        } else {
            "${parts.joinToString(" · ")}（rev $globalRev）"
        }
    }
}
