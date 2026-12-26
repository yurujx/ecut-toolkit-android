package com.example.data.sync

import com.example.data.local.CourseEntity
import com.example.data.local.CourseReminderEntity
import com.example.data.local.GradeEntity
import org.json.JSONArray
import org.json.JSONObject

// --- 4-Scope Decrypted JSON DTOs (1:1 aligned with iOS SyncClient.swift) ---

data class SyncCourseDTO(
    val syncId: String,
    val year: Int,
    val term: Int,
    val name: String,
    val teacher: String,
    val position: String,
    val day: Int?,
    val sectionsCsv: String,
    val weeksCsv: String,
    val weekType: String,
    val originalWeeks: String,
    val isManual: Boolean,
    val updatedAtMillis: Long,
    val deletedAtMillis: Long?,
    val updatedByDeviceId: String
)

data class SyncManualCoursesPayload(
    val schemaVersion: Int = SyncScope.MANUAL_COURSES.schemaVersion,
    val courses: List<SyncCourseDTO>
)

data class SyncReminderDTO(
    val syncId: String,
    val courseName: String,
    val title: String,
    val note: String,
    val triggerAtMillis: Long,
    val leadMinutes: Int,
    val isDone: Boolean,
    val createdAt: Long,
    val updatedAtMillis: Long,
    val deletedAtMillis: Long?,
    val updatedByDeviceId: String
)

data class SyncRemindersPayload(
    val schemaVersion: Int = SyncScope.REMINDERS.schemaVersion,
    val reminders: List<SyncReminderDTO>
)

data class SyncPrefsPayload(
    val schemaVersion: Int = SyncScope.PREFS.schemaVersion,
    val updatedAtMillis: Long,
    val updatedByDeviceId: String,
    val courseColorOverrides: Map<String, Int>,
    val semesterFirstMondays: Map<String, String>,
    val totalWeeks: Int,
    val showWeekend: Boolean,
    val preClassNotifyEnabled: Boolean,
    val preClassLeadMinutes: Int
)

data class SyncGradeDTO(
    val semKey: String,
    val semLabel: String,
    val semSort: Int,
    val name: String,
    val pyInitials: String,
    val nature: String,
    val credit: Double,
    val score: String,
    val scoreNum: Double,
    val point: Double,
    val creditPoint: Double,
    val kch: String,
    val khfs: String
)

data class SyncEduSnapshotPayload(
    val schemaVersion: Int = SyncScope.EDU_SNAPSHOT.schemaVersion,
    val updatedAtMillis: Long,
    val updatedByDeviceId: String,
    val courses: List<SyncCourseDTO>,
    val grades: List<SyncGradeDTO>
)

data class CloudSyncUiState(
    val isEnabled: Boolean = false,
    val isSyncing: Boolean = false,
    val isDeletingVault: Boolean = false,
    val endpointUrl: String = SyncCrypto.DEFAULT_ENDPOINT_URL,
    val hasSecret: Boolean = false,
    val vaultIdPreview: String = "",
    val lastSyncMillis: Long = 0L,
    val lastSyncStatusText: String = "",
    val lastError: String? = null,
    val globalRev: Int = 0,
    val scopeRevs: Map<SyncScope, Int> = SyncScope.entries.associateWith { 0 }
)

// --- Entity <-> DTO Mappers ---

fun CourseEntity.toSyncDto(fallbackDeviceId: String): SyncCourseDTO = SyncCourseDTO(
    syncId = syncId.ifBlank { java.util.UUID.randomUUID().toString().lowercase() },
    year = year,
    term = term,
    name = name,
    teacher = teacher,
    position = position,
    day = day?.coerceIn(1, 7),
    sectionsCsv = sectionsCsv,
    weeksCsv = weeksCsv,
    weekType = weekType.ifBlank { "all" },
    originalWeeks = originalWeeks,
    isManual = isManual,
    updatedAtMillis = updatedAtMillis,
    deletedAtMillis = deletedAtMillis,
    updatedByDeviceId = updatedByDeviceId.ifBlank { fallbackDeviceId }.lowercase()
)

fun SyncCourseDTO.toCourseEntity(forceManual: Boolean? = null): CourseEntity = CourseEntity(
    id = 0L,
    year = year.coerceIn(2000, 2100),
    term = if (term == 2) 2 else 1,
    name = name.ifBlank { "未命名课程" },
    teacher = teacher.ifBlank { "未知教师" },
    position = position.ifBlank { "未指定地点" },
    day = day?.takeIf { it in 1..7 },
    sectionsCsv = sectionsCsv,
    weeksCsv = weeksCsv,
    weekType = when (weekType) {
        "odd", "even", "all" -> weekType
        else -> "all"
    },
    originalWeeks = originalWeeks,
    isManual = forceManual ?: isManual,
    syncId = syncId.ifBlank { java.util.UUID.randomUUID().toString().lowercase() },
    updatedAtMillis = updatedAtMillis.coerceAtLeast(0L),
    deletedAtMillis = deletedAtMillis?.takeIf { it > 0L },
    updatedByDeviceId = updatedByDeviceId.lowercase()
)

fun CourseReminderEntity.toSyncDto(fallbackDeviceId: String): SyncReminderDTO = SyncReminderDTO(
    syncId = syncId.ifBlank { java.util.UUID.randomUUID().toString().lowercase() },
    courseName = courseName,
    title = title,
    note = note,
    triggerAtMillis = triggerAtMillis,
    leadMinutes = leadMinutes.coerceIn(0, 1440),
    isDone = isDone,
    createdAt = createdAt,
    updatedAtMillis = updatedAtMillis,
    deletedAtMillis = deletedAtMillis,
    updatedByDeviceId = updatedByDeviceId.ifBlank { fallbackDeviceId }.lowercase()
)

fun SyncReminderDTO.toReminderEntity(): CourseReminderEntity = CourseReminderEntity(
    id = 0L,
    courseName = courseName,
    title = title.ifBlank { "课程提醒" },
    note = note,
    triggerAtMillis = triggerAtMillis,
    leadMinutes = leadMinutes.coerceIn(0, 1440),
    isDone = isDone,
    createdAt = createdAt.coerceAtLeast(0L),
    syncId = syncId.ifBlank { java.util.UUID.randomUUID().toString().lowercase() },
    updatedAtMillis = updatedAtMillis.coerceAtLeast(0L),
    deletedAtMillis = deletedAtMillis?.takeIf { it > 0L },
    updatedByDeviceId = updatedByDeviceId.lowercase()
)

fun GradeEntity.toSyncDto(): SyncGradeDTO = SyncGradeDTO(
    semKey = semKey,
    semLabel = semLabel,
    semSort = semSort,
    name = name,
    pyInitials = pyInitials,
    nature = nature,
    credit = credit,
    score = score,
    scoreNum = scoreNum,
    point = point,
    creditPoint = creditPoint,
    kch = kch,
    khfs = khfs
)

fun SyncGradeDTO.toGradeEntity(): GradeEntity = GradeEntity(
    id = 0L,
    semKey = semKey,
    semLabel = semLabel,
    semSort = semSort,
    name = name,
    pyInitials = pyInitials,
    nature = nature,
    credit = credit,
    score = score,
    scoreNum = scoreNum,
    point = point,
    creditPoint = creditPoint,
    kch = kch,
    khfs = khfs
)

// --- Deterministic LWW + Tie-Breaker Merge (1:1 aligned with iOS SyncMerger) ---

object SyncMerger {
    /**
     * Tie-breaker: updatedAtMillis > (deletedAtMillis != null) > lexicographically larger updatedByDeviceId.
     */
    fun shouldPreferCourse(candidate: SyncCourseDTO, over: SyncCourseDTO): Boolean {
        if (candidate.updatedAtMillis != over.updatedAtMillis) {
            return candidate.updatedAtMillis > over.updatedAtMillis
        }
        val candDeleted = candidate.deletedAtMillis != null
        val currDeleted = over.deletedAtMillis != null
        if (candDeleted != currDeleted) {
            return candDeleted
        }
        return candidate.updatedByDeviceId > over.updatedByDeviceId
    }

    /**
     * Tie-breaker: updatedAtMillis > (deletedAtMillis != null) > (isDone == true) > lexicographically larger updatedByDeviceId.
     */
    fun shouldPreferReminder(candidate: SyncReminderDTO, over: SyncReminderDTO): Boolean {
        if (candidate.updatedAtMillis != over.updatedAtMillis) {
            return candidate.updatedAtMillis > over.updatedAtMillis
        }
        val candDeleted = candidate.deletedAtMillis != null
        val currDeleted = over.deletedAtMillis != null
        if (candDeleted != currDeleted) {
            return candDeleted
        }
        if (candidate.isDone != over.isDone) {
            return candidate.isDone
        }
        return candidate.updatedByDeviceId > over.updatedByDeviceId
    }

    /**
     * Whole-document snapshot LWW tie-breaker (for `prefs` and `edu_snapshot`).
     */
    fun shouldPreferSnapshot(
        candidateUpdatedAtMillis: Long,
        candidateDeviceId: String,
        currentUpdatedAtMillis: Long,
        currentDeviceId: String
    ): Boolean {
        if (candidateUpdatedAtMillis != currentUpdatedAtMillis) {
            return candidateUpdatedAtMillis > currentUpdatedAtMillis
        }
        return candidateDeviceId > currentDeviceId
    }

    fun mergeCourses(
        local: List<SyncCourseDTO>,
        remote: List<SyncCourseDTO>,
        tombstoneCutoffMillis: Long = 0L
    ): List<SyncCourseDTO> {
        val merged = LinkedHashMap<String, SyncCourseDTO>()
        for (item in local) {
            val key = item.syncId.trim().lowercase(java.util.Locale.ROOT)
            if (key.isBlank()) continue
            val existing = merged[key]
            if (existing == null || shouldPreferCourse(item, existing)) {
                merged[key] = item
            }
        }
        for (item in remote) {
            val key = item.syncId.trim().lowercase(java.util.Locale.ROOT)
            if (key.isBlank()) continue
            val existing = merged[key]
            if (existing == null || shouldPreferCourse(item, existing)) {
                merged[key] = item
            }
        }
        val lwwKept = merged.values.filter { c ->
            val del = c.deletedAtMillis
            del == null || tombstoneCutoffMillis <= 0L || del >= tombstoneCutoffMillis
        }
        return CourseDedupeUtils.dedupeManualCourseDtos(lwwKept)
    }

    /**
     * Deduplicates active official (`edu_snapshot`) courses by `slotKey`.
     * Losing duplicates are physically dropped (no tombstones).
     */
    fun dedupeOfficialCourses(courses: List<SyncCourseDTO>): List<SyncCourseDTO> =
        CourseDedupeUtils.dedupeOfficialCourseDtos(courses)

    /**
     * Merges local and remote `edu_snapshot` payloads:
     * 1. Per-semester `(year, term)` replacement using the winning snapshot as primary,
     *    while preserving any other semesters that only exist in the secondary snapshot.
     * 2. Empty-grades guard: if the primary snapshot has empty grades while the secondary
     *    has grades, preserve the non-empty grades list.
     * 3. Content deduplication of active official courses by `slotKey` (dropping losers, no tombstones).
     */
    fun mergeEduSnapshots(
        local: SyncEduSnapshotPayload,
        remote: SyncEduSnapshotPayload
    ): SyncEduSnapshotPayload {
        val remoteWins = shouldPreferSnapshot(
            candidateUpdatedAtMillis = remote.updatedAtMillis,
            candidateDeviceId = remote.updatedByDeviceId,
            currentUpdatedAtMillis = local.updatedAtMillis,
            currentDeviceId = local.updatedByDeviceId
        )
        val primary = if (remoteWins) remote else local
        val secondary = if (remoteWins) local else remote

        val primaryCourses = primary.courses.filter { it.deletedAtMillis == null }
        val secondaryCourses = secondary.courses.filter { it.deletedAtMillis == null }
        val primarySemesters = primaryCourses.map { it.year to it.term }.toSet()

        val combinedCourses = ArrayList<SyncCourseDTO>(primaryCourses.size + secondaryCourses.size)
        combinedCourses.addAll(primaryCourses)
        for (c in secondaryCourses) {
            if ((c.year to c.term) !in primarySemesters) {
                combinedCourses.add(c)
            }
        }
        val dedupedCourses = dedupeOfficialCourses(combinedCourses)

        val rawGrades = when {
            primary.grades.isNotEmpty() -> primary.grades
            secondary.grades.isNotEmpty() -> secondary.grades
            else -> emptyList()
        }
        val dedupedGrades = LinkedHashMap<String, SyncGradeDTO>()
        for (g in rawGrades) {
            dedupedGrades[CourseDedupeUtils.gradeKey(g)] = g
        }

        return SyncEduSnapshotPayload(
            schemaVersion = SyncScope.EDU_SNAPSHOT.schemaVersion,
            updatedAtMillis = primary.updatedAtMillis,
            updatedByDeviceId = primary.updatedByDeviceId,
            courses = dedupedCourses,
            grades = dedupedGrades.values.toList()
        )
    }

    fun areEduSnapshotsEquivalent(a: SyncEduSnapshotPayload, b: SyncEduSnapshotPayload): Boolean {
        if (a.courses.size != b.courses.size || a.grades.size != b.grades.size) return false
        val coursesA = a.courses.sortedBy { CourseDedupeUtils.courseSlotKey(it) }
        val coursesB = b.courses.sortedBy { CourseDedupeUtils.courseSlotKey(it) }
        if (coursesA != coursesB) return false
        val gradesA = a.grades.sortedBy { CourseDedupeUtils.gradeKey(it) }
        val gradesB = b.grades.sortedBy { CourseDedupeUtils.gradeKey(it) }
        return gradesA == gradesB
    }

    fun mergeReminders(
        local: List<SyncReminderDTO>,
        remote: List<SyncReminderDTO>,
        tombstoneCutoffMillis: Long = 0L
    ): List<SyncReminderDTO> {
        val merged = LinkedHashMap<String, SyncReminderDTO>()
        for (item in local) {
            val key = item.syncId.trim().lowercase(java.util.Locale.ROOT)
            if (key.isBlank()) continue
            val existing = merged[key]
            if (existing == null || shouldPreferReminder(item, existing)) {
                merged[key] = item
            }
        }
        for (item in remote) {
            val key = item.syncId.trim().lowercase(java.util.Locale.ROOT)
            if (key.isBlank()) continue
            val existing = merged[key]
            if (existing == null || shouldPreferReminder(item, existing)) {
                merged[key] = item
            }
        }
        return merged.values
            .filter { r ->
                val del = r.deletedAtMillis
                del == null || tombstoneCutoffMillis <= 0L || del >= tombstoneCutoffMillis
            }
            .sortedBy { it.syncId.lowercase(java.util.Locale.ROOT) }
    }

    fun areCoursesEquivalent(a: List<SyncCourseDTO>, b: List<SyncCourseDTO>): Boolean {
        if (a.size != b.size) return false
        return a.sortedBy { it.syncId.lowercase(java.util.Locale.ROOT) } ==
            b.sortedBy { it.syncId.lowercase(java.util.Locale.ROOT) }
    }

    fun areRemindersEquivalent(a: List<SyncReminderDTO>, b: List<SyncReminderDTO>): Boolean {
        if (a.size != b.size) return false
        return a.sortedBy { it.syncId.lowercase(java.util.Locale.ROOT) } ==
            b.sortedBy { it.syncId.lowercase(java.util.Locale.ROOT) }
    }
}

// --- JSON Serialization / Deserialization (matching Swift Codable wire format) ---

object SyncJsonCodec {

    fun encodeManualCourses(payload: SyncManualCoursesPayload): ByteArray {
        val arr = JSONArray()
        payload.courses.forEach { arr.put(courseToJson(it)) }
        val root = JSONObject()
            .put("schemaVersion", payload.schemaVersion)
            .put("courses", arr)
        return root.toString().toByteArray(Charsets.UTF_8)
    }

    fun decodeManualCourses(bytes: ByteArray): SyncManualCoursesPayload {
        val root = JSONObject(String(bytes, Charsets.UTF_8))
        val schemaVersion = root.optInt("schemaVersion", SyncScope.MANUAL_COURSES.schemaVersion)
        val arr = root.optJSONArray("courses") ?: JSONArray()
        val list = ArrayList<SyncCourseDTO>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            list.add(courseFromJson(obj, defaultManual = true))
        }
        return SyncManualCoursesPayload(schemaVersion = schemaVersion, courses = list)
    }

    fun encodeReminders(payload: SyncRemindersPayload): ByteArray {
        val arr = JSONArray()
        payload.reminders.forEach { arr.put(reminderToJson(it)) }
        val root = JSONObject()
            .put("schemaVersion", payload.schemaVersion)
            .put("reminders", arr)
        return root.toString().toByteArray(Charsets.UTF_8)
    }

    fun decodeReminders(bytes: ByteArray): SyncRemindersPayload {
        val root = JSONObject(String(bytes, Charsets.UTF_8))
        val schemaVersion = root.optInt("schemaVersion", SyncScope.REMINDERS.schemaVersion)
        val arr = root.optJSONArray("reminders") ?: JSONArray()
        val list = ArrayList<SyncReminderDTO>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            list.add(reminderFromJson(obj))
        }
        return SyncRemindersPayload(schemaVersion = schemaVersion, reminders = list)
    }

    fun encodePrefs(payload: SyncPrefsPayload): ByteArray {
        val colorsObj = JSONObject()
        payload.courseColorOverrides.forEach { (k, v) -> colorsObj.put(k, v) }
        val fwmObj = JSONObject()
        payload.semesterFirstMondays.forEach { (k, v) -> fwmObj.put(k, v) }
        val root = JSONObject()
            .put("schemaVersion", payload.schemaVersion)
            .put("updatedAtMillis", payload.updatedAtMillis)
            .put("updatedByDeviceId", payload.updatedByDeviceId)
            .put("courseColorOverrides", colorsObj)
            .put("semesterFirstMondays", fwmObj)
            .put("totalWeeks", payload.totalWeeks)
            .put("showWeekend", payload.showWeekend)
            .put("preClassNotifyEnabled", payload.preClassNotifyEnabled)
            .put("preClassLeadMinutes", payload.preClassLeadMinutes)
        return root.toString().toByteArray(Charsets.UTF_8)
    }

    fun decodePrefs(bytes: ByteArray): SyncPrefsPayload {
        val root = JSONObject(String(bytes, Charsets.UTF_8))
        val colors = LinkedHashMap<String, Int>()
        root.optJSONObject("courseColorOverrides")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optInt(k, -1)
                if (v in 0..9) colors[k] = v
            }
        }
        val firstMondays = LinkedHashMap<String, String>()
        root.optJSONObject("semesterFirstMondays")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k).trim()
                if (v.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) {
                    firstMondays[k] = v
                }
            }
        }
        return SyncPrefsPayload(
            schemaVersion = root.optInt("schemaVersion", SyncScope.PREFS.schemaVersion),
            updatedAtMillis = root.optLong("updatedAtMillis", 0L),
            updatedByDeviceId = root.optString("updatedByDeviceId", "").lowercase(),
            courseColorOverrides = colors,
            semesterFirstMondays = firstMondays,
            totalWeeks = root.optInt("totalWeeks", 18).coerceIn(1, 30),
            showWeekend = root.optBoolean("showWeekend", true),
            preClassNotifyEnabled = root.optBoolean("preClassNotifyEnabled", false),
            preClassLeadMinutes = root.optInt("preClassLeadMinutes", 15).coerceIn(5, 60)
        )
    }

    fun encodeEduSnapshot(payload: SyncEduSnapshotPayload): ByteArray {
        val cArr = JSONArray()
        payload.courses.forEach { cArr.put(courseToJson(it)) }
        val gArr = JSONArray()
        payload.grades.forEach { gArr.put(gradeToJson(it)) }
        val root = JSONObject()
            .put("schemaVersion", payload.schemaVersion)
            .put("updatedAtMillis", payload.updatedAtMillis)
            .put("updatedByDeviceId", payload.updatedByDeviceId)
            .put("courses", cArr)
            .put("grades", gArr)
        return root.toString().toByteArray(Charsets.UTF_8)
    }

    fun decodeEduSnapshot(bytes: ByteArray): SyncEduSnapshotPayload {
        val root = JSONObject(String(bytes, Charsets.UTF_8))
        val cArr = root.optJSONArray("courses") ?: JSONArray()
        val courses = ArrayList<SyncCourseDTO>(cArr.length())
        for (i in 0 until cArr.length()) {
            val obj = cArr.optJSONObject(i) ?: continue
            courses.add(courseFromJson(obj, defaultManual = false))
        }
        val gArr = root.optJSONArray("grades") ?: JSONArray()
        val grades = ArrayList<SyncGradeDTO>(gArr.length())
        for (i in 0 until gArr.length()) {
            val obj = gArr.optJSONObject(i) ?: continue
            grades.add(gradeFromJson(obj))
        }
        return SyncEduSnapshotPayload(
            schemaVersion = root.optInt("schemaVersion", SyncScope.EDU_SNAPSHOT.schemaVersion),
            updatedAtMillis = root.optLong("updatedAtMillis", 0L),
            updatedByDeviceId = root.optString("updatedByDeviceId", "").lowercase(),
            courses = courses,
            grades = grades
        )
    }

    fun parseMetaResponse(jsonStr: String): SyncMetaResponse {
        val root = JSONObject(jsonStr)
        val scopesMap = LinkedHashMap<String, SyncMetaScopeInfo>()
        root.optJSONObject("scopes")?.let { scopesObj ->
            val keys = scopesObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val sObj = scopesObj.optJSONObject(k) ?: continue
                scopesMap[k] = SyncMetaScopeInfo(
                    rev = sObj.optInt("rev", 0),
                    sha256 = optNullableString(sObj, "sha256"),
                    sizeBytes = optNullableInt(sObj, "sizeBytes"),
                    updatedByDeviceId = optNullableString(sObj, "updatedByDeviceId"),
                    updatedAtMillis = optNullableLong(sObj, "updatedAtMillis")
                )
            }
        }
        return SyncMetaResponse(
            vaultId = root.optString("vaultId", ""),
            exists = root.optBoolean("exists", false),
            globalRev = root.optInt("globalRev", 0),
            kdfSalt = optNullableString(root, "kdfSalt"),
            scopes = scopesMap
        )
    }

    fun parseEnvelope(jsonStr: String): SyncEnvelope? {
        val root = JSONObject(jsonStr)
        val cipher = root.optString("cipher", "")
        val kdf = root.optString("kdf", "")
        val salt = root.optString("salt", "")
        val iv = root.optString("iv", "")
        val payload = root.optString("payload", "")
        if (cipher.isBlank() || kdf.isBlank() || salt.isBlank() || iv.isBlank() || payload.isBlank()) {
            return null
        }
        return SyncEnvelope(
            scope = optNullableString(root, "scope"),
            rev = optNullableInt(root, "rev"),
            currentRev = optNullableInt(root, "currentRev"),
            cipher = cipher,
            kdf = kdf,
            iterations = root.optInt("iterations", SyncCrypto.DEFAULT_ITERATIONS),
            salt = salt,
            iv = iv,
            payload = payload,
            schemaVersion = optNullableInt(root, "schemaVersion"),
            payloadSha256 = optNullableString(root, "payloadSha256"),
            updatedAtMillis = optNullableLong(root, "updatedAtMillis"),
            updatedByDeviceId = optNullableString(root, "updatedByDeviceId")
        )
    }

    fun parsePutResponse(jsonStr: String): SyncPutResponse {
        val root = JSONObject(jsonStr)
        return SyncPutResponse(
            scope = root.optString("scope", ""),
            rev = root.optInt("rev", 0),
            globalRev = root.optInt("globalRev", 0),
            salt = root.optString("salt", ""),
            payloadSha256 = root.optString("payloadSha256", ""),
            updatedAtMillis = root.optLong("updatedAtMillis", 0L)
        )
    }

    fun encodePutEnvelopeBody(envelope: SyncEnvelope, clientDeviceId: String): String {
        val obj = JSONObject()
            .put("cipher", envelope.cipher)
            .put("kdf", envelope.kdf)
            .put("iterations", envelope.iterations)
            .put("salt", envelope.salt)
            .put("iv", envelope.iv)
            .put("payload", envelope.payload)
            .put("schemaVersion", envelope.schemaVersion ?: 1)
            .put("clientDeviceId", clientDeviceId.lowercase())
        return obj.toString()
    }

    private fun courseToJson(c: SyncCourseDTO): JSONObject {
        val obj = JSONObject()
            .put("syncId", c.syncId)
            .put("year", c.year)
            .put("term", c.term)
            .put("name", c.name)
            .put("teacher", c.teacher)
            .put("position", c.position)
            .put("sectionsCsv", c.sectionsCsv)
            .put("weeksCsv", c.weeksCsv)
            .put("weekType", c.weekType)
            .put("originalWeeks", c.originalWeeks)
            .put("isManual", c.isManual)
            .put("updatedAtMillis", c.updatedAtMillis)
            .put("updatedByDeviceId", c.updatedByDeviceId)
        if (c.day != null) obj.put("day", c.day)
        if (c.deletedAtMillis != null) obj.put("deletedAtMillis", c.deletedAtMillis)
        return obj
    }

    private fun courseFromJson(obj: JSONObject, defaultManual: Boolean): SyncCourseDTO = SyncCourseDTO(
        syncId = obj.optString("syncId", "").ifBlank { java.util.UUID.randomUUID().toString().lowercase() },
        year = obj.optInt("year", 2025),
        term = obj.optInt("term", 1),
        name = obj.optString("name", "未命名课程"),
        teacher = obj.optString("teacher", "未知教师"),
        position = obj.optString("position", "未指定地点"),
        day = optNullableInt(obj, "day")?.takeIf { it in 1..7 },
        sectionsCsv = obj.optString("sectionsCsv", ""),
        weeksCsv = obj.optString("weeksCsv", ""),
        weekType = obj.optString("weekType", "all"),
        originalWeeks = obj.optString("originalWeeks", ""),
        isManual = obj.optBoolean("isManual", defaultManual),
        updatedAtMillis = obj.optLong("updatedAtMillis", 0L),
        deletedAtMillis = optNullableLong(obj, "deletedAtMillis"),
        updatedByDeviceId = obj.optString("updatedByDeviceId", "").lowercase()
    )

    private fun reminderToJson(r: SyncReminderDTO): JSONObject {
        val obj = JSONObject()
            .put("syncId", r.syncId)
            .put("courseName", r.courseName)
            .put("title", r.title)
            .put("note", r.note)
            .put("triggerAtMillis", r.triggerAtMillis)
            .put("leadMinutes", r.leadMinutes)
            .put("isDone", r.isDone)
            .put("createdAt", r.createdAt)
            .put("updatedAtMillis", r.updatedAtMillis)
            .put("updatedByDeviceId", r.updatedByDeviceId)
        if (r.deletedAtMillis != null) obj.put("deletedAtMillis", r.deletedAtMillis)
        return obj
    }

    private fun reminderFromJson(obj: JSONObject): SyncReminderDTO = SyncReminderDTO(
        syncId = obj.optString("syncId", "").ifBlank { java.util.UUID.randomUUID().toString().lowercase() },
        courseName = obj.optString("courseName", ""),
        title = obj.optString("title", "课程提醒"),
        note = obj.optString("note", ""),
        triggerAtMillis = obj.optLong("triggerAtMillis", 0L),
        leadMinutes = obj.optInt("leadMinutes", 0).coerceIn(0, 1440),
        isDone = obj.optBoolean("isDone", false),
        createdAt = obj.optLong("createdAt", 0L),
        updatedAtMillis = obj.optLong("updatedAtMillis", 0L),
        deletedAtMillis = optNullableLong(obj, "deletedAtMillis"),
        updatedByDeviceId = obj.optString("updatedByDeviceId", "").lowercase()
    )

    private fun gradeToJson(g: SyncGradeDTO): JSONObject = JSONObject()
        .put("semKey", g.semKey)
        .put("semLabel", g.semLabel)
        .put("semSort", g.semSort)
        .put("name", g.name)
        .put("pyInitials", g.pyInitials)
        .put("nature", g.nature)
        .put("credit", g.credit)
        .put("score", g.score)
        .put("scoreNum", g.scoreNum)
        .put("point", g.point)
        .put("creditPoint", g.creditPoint)
        .put("kch", g.kch)
        .put("khfs", g.khfs)

    private fun gradeFromJson(obj: JSONObject): SyncGradeDTO = SyncGradeDTO(
        semKey = obj.optString("semKey", ""),
        semLabel = obj.optString("semLabel", ""),
        semSort = obj.optInt("semSort", 0),
        name = obj.optString("name", ""),
        pyInitials = obj.optString("pyInitials", ""),
        nature = obj.optString("nature", "必修"),
        credit = obj.optDouble("credit", 0.0).takeIf { it.isFinite() } ?: 0.0,
        score = obj.optString("score", "-"),
        scoreNum = obj.optDouble("scoreNum", 0.0).takeIf { it.isFinite() } ?: 0.0,
        point = obj.optDouble("point", 0.0).takeIf { it.isFinite() } ?: 0.0,
        creditPoint = obj.optDouble("creditPoint", 0.0).takeIf { it.isFinite() } ?: 0.0,
        kch = obj.optString("kch", ""),
        khfs = obj.optString("khfs", "")
    )

    private fun optNullableString(obj: JSONObject, key: String): String? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val v = obj.optString(key, "")
        return v.takeIf { it.isNotEmpty() }
    }

    private fun optNullableInt(obj: JSONObject, key: String): Int? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return try {
            obj.getInt(key)
        } catch (_: Exception) {
            null
        }
    }

    private fun optNullableLong(obj: JSONObject, key: String): Long? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return try {
            obj.getLong(key)
        } catch (_: Exception) {
            null
        }
    }
}
