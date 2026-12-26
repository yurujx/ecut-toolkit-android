package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.util.ScheduleAndExportUtils
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

class EcutRepository(
    private val dao: EcutDao,
    context: Context
) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("ecut_toolkit_prefs", Context.MODE_PRIVATE)

    fun getCoursesForSemester(year: Int, term: Int): Flow<List<CourseEntity>> =
        dao.getCoursesForSemester(year, term)

    val allGrades: Flow<List<GradeEntity>> = dao.getAllGrades()

    val allGrabTargets: Flow<List<GrabTargetEntity>> = dao.getAllGrabTargets()

    val allReminders: Flow<List<CourseReminderEntity>> = dao.getAllReminders()

    fun getNetworkDetectMode(): NetworkDetectMode {
        val saved = prefs.getString("network_detect_mode", NetworkDetectMode.AUTO.name)
        return try {
            NetworkDetectMode.valueOf(saved ?: NetworkDetectMode.AUTO.name)
        } catch (_: Exception) {
            NetworkDetectMode.AUTO
        }
    }

    fun saveNetworkDetectMode(mode: NetworkDetectMode) {
        prefs.edit().putString("network_detect_mode", mode.name).apply()
    }

    fun isPreClassNotifyEnabled(): Boolean = prefs.getBoolean("pre_class_notify_enabled", false)

    fun savePreClassNotifyEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("pre_class_notify_enabled", enabled).apply()
    }

    fun getPreClassLeadMinutes(): Int = prefs.getInt("pre_class_lead_minutes", 15).coerceIn(5, 60)

    fun savePreClassLeadMinutes(minutes: Int) {
        prefs.edit().putInt("pre_class_lead_minutes", minutes.coerceIn(5, 60)).apply()
    }

    fun getSavedNetworkRoute(): NetworkRoute {
        val saved = prefs.getString("network_route", NetworkRoute.CAMPUS_EHALL.name)
        return try {
            NetworkRoute.valueOf(saved ?: NetworkRoute.CAMPUS_EHALL.name)
        } catch (_: Exception) {
            NetworkRoute.CAMPUS_EHALL
        }
    }

    fun saveNetworkRoute(route: NetworkRoute) {
        prefs.edit().putString("network_route", route.name).apply()
    }

    fun isAutoLoginEnabled(): Boolean = prefs.getBoolean("auto_login_enabled", false)

    fun saveAutoLoginEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("auto_login_enabled", enabled).apply()
    }

    fun getLastJwglxtBaseUrl(): String? = prefs.getString("last_jwglxt_base_url", null)

    fun saveLastJwglxtBaseUrl(baseUrl: String) {
        if (baseUrl.isNotBlank()) {
            prefs.edit().putString("last_jwglxt_base_url", baseUrl.trimEnd('/')).apply()
        }
    }

    fun clearLastJwglxtBaseUrl() {
        prefs.edit().remove("last_jwglxt_base_url").apply()
    }

    fun getSemesterConfig(year: Int, term: Int): SemesterConfig {
        val defaultFwm = ScheduleAndExportUtils.firstMonday(year, term)
        val fwm = prefs.getString("sch_fwm_${year}_$term", defaultFwm) ?: defaultFwm
        val validFwm = if (fwm.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) fwm else defaultFwm
        val fallbackWeeks = prefs.getInt("sch_tw_default", 18).coerceIn(1, 30)
        val tw = prefs.getInt("sch_tw_${year}_$term", fallbackWeeks).coerceIn(1, 30)
        val banner = prefs.getBoolean("sch_banner_${year}_$term", true)
        val prac = prefs.getBoolean("sch_prac_${year}_$term", true)
        return SemesterConfig(
            year = year,
            term = term,
            firstMonday = validFwm,
            totalWeeks = tw,
            includeBanner = banner,
            includePrac = prac
        )
    }

    fun saveSemesterConfig(config: SemesterConfig) {
        val clampedWeeks = config.totalWeeks.coerceIn(1, 30)
        prefs.edit()
            .putString("sch_fwm_${config.year}_${config.term}", config.firstMonday)
            .putInt("sch_tw_${config.year}_${config.term}", clampedWeeks)
            .putInt("sch_tw_default", clampedWeeks)
            .putBoolean("sch_banner_${config.year}_${config.term}", config.includeBanner)
            .putBoolean("sch_prac_${config.year}_${config.term}", config.includePrac)
            .apply()
    }

    fun getDefaultTotalWeeks(): Int = prefs.getInt("sch_tw_default", 18).coerceIn(1, 30)

    fun saveDefaultTotalWeeks(weeks: Int) {
        val clamped = weeks.coerceIn(1, 30)
        val editor = prefs.edit().putInt("sch_tw_default", clamped)
        val (curY, curT) = ScheduleAndExportUtils.getCurrentAcademicSemester()
        editor.putInt("sch_tw_${curY}_$curT", clamped)
        editor.apply()
    }

    fun isShowWeekend(): Boolean = prefs.getBoolean("schedule_show_weekend", true)

    fun saveShowWeekend(show: Boolean) {
        prefs.edit().putBoolean("schedule_show_weekend", show).apply()
    }

    fun getStudentName(): String = prefs.getString("student_name", "") ?: ""

    fun saveStudentName(name: String) {
        if (name.isNotBlank()) {
            prefs.edit().putString("student_name", name.trim()).apply()
        }
    }

    fun getScheduleFontScale(): Float =
        prefs.getFloat("schedule_font_scale", 1.0f).coerceIn(0.85f, 1.35f)

    fun saveScheduleFontScale(scale: Float) {
        prefs.edit().putFloat("schedule_font_scale", scale.coerceIn(0.85f, 1.35f)).apply()
    }

    fun getCourseColorOverrides(): Map<String, Int> {
        val raw = prefs.getString("course_color_overrides", null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val map = LinkedHashMap<String, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optInt(k, -1)
                if (v in 0..9) map[k] = v
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun setCourseColorOverride(canonicalKey: String, colorIndex: Int?) {
        if (canonicalKey.isBlank()) return
        val current = getCourseColorOverrides().toMutableMap()
        if (colorIndex == null) {
            current.remove(canonicalKey)
        } else {
            current[canonicalKey] = colorIndex.coerceIn(0, 9)
        }
        val obj = JSONObject()
        current.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString("course_color_overrides", obj.toString()).apply()
    }

    fun replaceCourseColorOverrides(overrides: Map<String, Int>) {
        val obj = JSONObject()
        overrides.forEach { (k, v) ->
            if (k.isNotBlank() && v in 0..9) {
                obj.put(k, v)
            }
        }
        prefs.edit().putString("course_color_overrides", obj.toString()).apply()
    }

    fun getAllSavedSemesterFirstMondays(separator: String = "-"): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        val keyRegex = Regex("^sch_fwm_(\\d{4})_(\\d)$")
        val dateRegex = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        for ((k, v) in prefs.all) {
            val match = keyRegex.matchEntire(k) ?: continue
            val dateStr = (v as? String)?.trim() ?: continue
            if (dateRegex.matches(dateStr)) {
                val y = match.groupValues[1]
                val t = match.groupValues[2]
                result["$y$separator$t"] = dateStr
            }
        }
        return result
    }

    fun applySyncedSemesterFirstMondays(remoteMap: Map<String, String>): String? {
        val keyRegex = Regex("^(?:sch_fwm_)?(\\d{4})([_|\\-])(\\d)$")
        val dateRegex = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        var detectedSep: String? = null
        val editor = prefs.edit()
        for ((rawKey, rawVal) in remoteMap) {
            val match = keyRegex.matchEntire(rawKey.trim()) ?: continue
            val dateStr = rawVal.trim()
            if (!dateRegex.matches(dateStr)) continue
            val y = match.groupValues[1]
            val sep = match.groupValues[2]
            val t = match.groupValues[3]
            if (detectedSep == null && !rawKey.startsWith("sch_fwm_")) {
                detectedSep = sep
            }
            editor.putString("sch_fwm_${y}_$t", dateStr)
        }
        editor.apply()
        return detectedSep
    }

    fun getPrefsUpdatedAtMillis(): Long = prefs.getLong("sync_prefs_updated_at_ms", 0L)

    fun getPrefsUpdatedByDeviceId(): String = prefs.getString("sync_prefs_updated_by_dev", "") ?: ""

    fun touchPrefsUpdated() {
        setPrefsMetadata(System.currentTimeMillis(), getOrCreateDeviceSyncId())
    }

    fun setPrefsMetadata(updatedAtMillis: Long, deviceId: String) {
        prefs.edit()
            .putLong("sync_prefs_updated_at_ms", updatedAtMillis.coerceAtLeast(0L))
            .putString("sync_prefs_updated_by_dev", deviceId.lowercase())
            .apply()
    }

    fun getEduSnapshotUpdatedAtMillis(): Long = prefs.getLong("sync_edu_snapshot_updated_at_ms", 0L)

    fun getEduSnapshotUpdatedByDeviceId(): String = prefs.getString("sync_edu_snapshot_updated_by_dev", "") ?: ""

    fun touchEduSnapshotUpdated() {
        setEduSnapshotMetadata(System.currentTimeMillis(), getOrCreateDeviceSyncId())
    }

    fun setEduSnapshotMetadata(updatedAtMillis: Long, deviceId: String) {
        prefs.edit()
            .putLong("sync_edu_snapshot_updated_at_ms", updatedAtMillis.coerceAtLeast(0L))
            .putString("sync_edu_snapshot_updated_by_dev", deviceId.lowercase())
            .apply()
    }

    suspend fun exportAllManualCoursesForSync(): List<CourseEntity> =
        dao.getAllCoursesIncludingDeleted().filter { it.isManual }

    data class StartupDedupeResult(
        val manualCleaned: Int,
        val officialCleaned: Int,
        val duplicateSyncIdsCleaned: Int
    ) {
        val manualDirty: Boolean get() = manualCleaned > 0
        val eduDirty: Boolean get() = officialCleaned > 0
    }

    /**
     * Idempotent startup cleanup for legacy databases containing duplicate courses:
     * 1. Deduplicates identical lowercase `syncId` rows (deletes redundant DB copies).
     * 2. Deduplicates active manual courses by `slotKey`: losers become soft-delete tombstones
     *    (`tombstoneTs = max(loser, winner) + 1`) so cleanup propagates to peer devices.
     * 3. Deduplicates active official courses by `slotKey`: losers are physically deleted.
     */
    suspend fun runStartupCourseDedupe(): StartupDedupeResult {
        val all = dao.getAllCoursesIncludingDeleted()
        if (all.size <= 1) return StartupDedupeResult(0, 0, 0)

        val devId = getOrCreateDeviceSyncId()
        val toDeleteIds = mutableListOf<Long>()
        val toUpdate = mutableListOf<CourseEntity>()

        // Phase 1: Deduplicate duplicate rows sharing identical lowercase syncId
        val bySyncId = LinkedHashMap<String, CourseEntity>()
        var syncIdDupes = 0
        for (row in all) {
            val key = row.syncId.trim().lowercase(java.util.Locale.ROOT)
            if (key.isEmpty()) continue
            val prev = bySyncId[key]
            if (prev == null) {
                bySyncId[key] = row
            } else {
                syncIdDupes++
                val candPref = row.updatedAtMillis > prev.updatedAtMillis ||
                    (row.updatedAtMillis == prev.updatedAtMillis && (row.deletedAtMillis != null && prev.deletedAtMillis == null)) ||
                    (row.updatedAtMillis == prev.updatedAtMillis && (row.deletedAtMillis != null) == (prev.deletedAtMillis != null) && row.id > prev.id)
                if (candPref) {
                    toDeleteIds.add(prev.id)
                    bySyncId[key] = row
                } else {
                    toDeleteIds.add(row.id)
                }
            }
        }
        val surviving = bySyncId.values.toList()

        // Phase 2: Deduplicate active manual courses by slotKey -> convert losers to soft-delete tombstones
        val activeManualBySlot = LinkedHashMap<String, MutableList<CourseEntity>>()
        for (c in surviving) {
            if (c.isManual && c.deletedAtMillis == null) {
                activeManualBySlot.getOrPut(com.example.data.sync.CourseDedupeUtils.courseSlotKey(c)) { mutableListOf() }.add(c)
            }
        }
        var manualCleaned = 0
        for ((_, group) in activeManualBySlot) {
            if (group.size <= 1) continue
            var winner = group[0]
            for (i in 1 until group.size) {
                if (com.example.data.sync.CourseDedupeUtils.shouldPreferEntityForDedupe(group[i], winner)) {
                    winner = group[i]
                }
            }
            for (item in group) {
                if (item.id == winner.id) continue
                val tombstoneTs = maxOf(item.updatedAtMillis, winner.updatedAtMillis) + 1L
                toUpdate.add(
                    item.copy(
                        deletedAtMillis = tombstoneTs,
                        updatedAtMillis = tombstoneTs,
                        updatedByDeviceId = devId
                    )
                )
                manualCleaned++
            }
        }

        // Phase 3: Deduplicate active official courses by slotKey -> physically delete losers
        val activeOfficialBySlot = LinkedHashMap<String, MutableList<CourseEntity>>()
        for (c in surviving) {
            if (!c.isManual && c.deletedAtMillis == null) {
                activeOfficialBySlot.getOrPut(com.example.data.sync.CourseDedupeUtils.courseSlotKey(c)) { mutableListOf() }.add(c)
            }
        }
        var officialCleaned = 0
        for ((_, group) in activeOfficialBySlot) {
            if (group.size <= 1) continue
            var winner = group[0]
            for (i in 1 until group.size) {
                if (com.example.data.sync.CourseDedupeUtils.shouldPreferEntityForDedupe(group[i], winner)) {
                    winner = group[i]
                }
            }
            for (item in group) {
                if (item.id == winner.id) continue
                toDeleteIds.add(item.id)
                officialCleaned++
            }
        }

        if (toDeleteIds.isNotEmpty() || toUpdate.isNotEmpty()) {
            dao.applyCoursesDiffAtomically(
                toInsert = emptyList(),
                toUpdate = toUpdate,
                toDeleteIds = toDeleteIds
            )
        }
        return StartupDedupeResult(
            manualCleaned = manualCleaned,
            officialCleaned = officialCleaned,
            duplicateSyncIdsCleaned = syncIdDupes
        )
    }

    suspend fun applyMergedManualCourses(courses: List<CourseEntity>): Boolean {
        val existing = dao.getAllManualCoursesSync()
        val plan = com.example.data.sync.CourseDedupeUtils.computeManualCoursesSyncDiff(existing, courses)
        if (plan.hasChanges) {
            dao.applyCoursesDiffAtomically(plan.toInsert, plan.toUpdate, plan.toDeleteIds)
        }
        return plan.hasChanges
    }

    suspend fun exportAllRemindersForSync(): List<CourseReminderEntity> =
        dao.getAllRemindersIncludingDeleted()

    suspend fun applyMergedReminders(reminders: List<CourseReminderEntity>): Boolean {
        val existing = dao.getAllRemindersIncludingDeleted()
        val plan = com.example.data.sync.CourseDedupeUtils.computeRemindersSyncDiff(existing, reminders)
        if (plan.hasChanges) {
            dao.applyRemindersDiffAtomically(plan.toInsert, plan.toUpdate, plan.toDeleteIds)
        }
        return plan.hasChanges
    }

    suspend fun exportAllOfficialCoursesForSync(): List<CourseEntity> =
        dao.getAllCoursesIncludingDeleted().filter { !it.isManual && it.deletedAtMillis == null }

    suspend fun exportAllGradesForSync(): List<GradeEntity> =
        dao.getAllGradesSync()

    suspend fun applyRemoteEduSnapshot(
        officialCourses: List<CourseEntity>,
        grades: List<GradeEntity>,
        updatedAtMillis: Long,
        updatedByDeviceId: String
    ): Boolean {
        val existingCourses = dao.getAllOfficialCoursesSync()
        val existingGrades = dao.getAllGradesSync()
        val devId = updatedByDeviceId.ifBlank { getOrCreateDeviceSyncId() }
        val coursePlan = com.example.data.sync.CourseDedupeUtils.computeOfficialCoursesDiff(
            existing = existingCourses,
            incoming = officialCourses,
            nowMillis = updatedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis(),
            deviceId = devId,
            preserveIncomingMetadata = true
        )
        val gradePlan = com.example.data.sync.CourseDedupeUtils.computeGradesDiff(
            existing = existingGrades,
            incoming = grades
        )
        val changed = coursePlan.hasChanges || gradePlan.hasChanges
        if (changed) {
            dao.applyEduSnapshotDiffAtomically(
                coursesInsert = coursePlan.toInsert,
                coursesUpdate = coursePlan.toUpdate,
                coursesDeleteIds = coursePlan.toDeleteIds,
                gradesInsert = gradePlan.toInsert,
                gradesUpdate = gradePlan.toUpdate,
                gradesDeleteIds = gradePlan.toDeleteIds
            )
        }
        setEduSnapshotMetadata(updatedAtMillis, updatedByDeviceId)
        return changed
    }

    fun getOrCreateDeviceSyncId(): String {
        val existing = prefs.getString("sync_device_id", null)?.trim()
        if (!existing.isNullOrEmpty()) return existing
        val created = java.util.UUID.randomUUID().toString().lowercase()
        prefs.edit().putString("sync_device_id", created).apply()
        return created
    }

    /**
     * Incrementally diffs fetched official courses against local `(year, term, isManual = 0)` by `slotKey`.
     * Preserves untouched `syncId` & `updatedAtMillis` when content is identical.
     * @return `true` only when at least one course was added, updated, or removed.
     */
    suspend fun replaceSemesterCourses(year: Int, term: Int, courses: List<CourseEntity>): Boolean {
        val existing = dao.getOfficialCoursesForSemesterSync(year, term)
        val now = System.currentTimeMillis()
        val devId = getOrCreateDeviceSyncId()
        val scopedIncoming = courses.map { it.copy(year = year, term = term, isManual = false) }
        val plan = com.example.data.sync.CourseDedupeUtils.computeOfficialCoursesDiff(
            existing = existing,
            incoming = scopedIncoming,
            nowMillis = now,
            deviceId = devId,
            preserveIncomingMetadata = false
        )
        if (plan.hasChanges) {
            dao.applyCoursesDiffAtomically(plan.toInsert, plan.toUpdate, plan.toDeleteIds)
        }
        return plan.hasChanges
    }

    suspend fun insertManualCourse(course: CourseEntity) {
        val now = System.currentTimeMillis()
        dao.insertCourse(
            course.copy(
                isManual = true,
                updatedAtMillis = now,
                deletedAtMillis = null,
                updatedByDeviceId = getOrCreateDeviceSyncId()
            )
        )
    }

    suspend fun updateCourse(course: CourseEntity) {
        dao.updateCourse(
            course.copy(
                updatedAtMillis = System.currentTimeMillis(),
                deletedAtMillis = null,
                updatedByDeviceId = getOrCreateDeviceSyncId()
            )
        )
    }

    suspend fun insertImportedCourses(courses: List<CourseEntity>) {
        if (courses.isNotEmpty()) {
            val now = System.currentTimeMillis()
            val devId = getOrCreateDeviceSyncId()
            dao.insertCourses(courses.map { it.copy(updatedAtMillis = now, deletedAtMillis = null, updatedByDeviceId = devId) })
        }
    }

    /**
     * Imports parsed courses into ([year], [term]) with either:
     * - [replaceTarget] = true: clears existing synced courses & soft-deletes existing manual courses in target semester, then inserts all.
     * - [replaceTarget] = false: deduplicates against existing active courses in target semester by
     *   (normalized name, day, sectionsCsv, weeksCsv) and inserts only non-duplicates, preserving each course's `isManual` flag.
     * @return Pair(insertedCount, skippedCount)
     */
    suspend fun importCoursesWithMode(
        year: Int,
        term: Int,
        courses: List<CourseEntity>,
        replaceTarget: Boolean
    ): Pair<Int, Int> {
        val now = System.currentTimeMillis()
        val devId = getOrCreateDeviceSyncId()
        val normalized = courses.map {
            it.copy(
                id = 0,
                year = year,
                term = term,
                syncId = it.syncId.ifBlank { java.util.UUID.randomUUID().toString().lowercase() },
                updatedAtMillis = now,
                deletedAtMillis = null,
                updatedByDeviceId = it.updatedByDeviceId.ifBlank { devId }
            )
        }
        if (replaceTarget) {
            dao.deleteSyncedCoursesForSemester(year, term)
            dao.softDeleteManualCoursesForSemester(year, term, now, devId)
            if (normalized.isNotEmpty()) {
                dao.insertCourses(normalized)
            }
            return normalized.size to 0
        }

        val existing = dao.getCoursesForSemesterSync(year, term)
        val existingKeys = existing.map { com.example.data.sync.CourseDedupeUtils.courseSlotKey(it) }.toMutableSet()
        val dedupedIncoming = com.example.data.sync.CourseDedupeUtils.dedupeCourseEntitiesBySlot(normalized)
        val toInsert = mutableListOf<CourseEntity>()
        var skipped = normalized.size - dedupedIncoming.size
        for (c in dedupedIncoming) {
            val k = com.example.data.sync.CourseDedupeUtils.courseSlotKey(c)
            if (k in existingKeys) {
                skipped++
            } else {
                existingKeys.add(k)
                toInsert.add(c)
            }
        }
        if (toInsert.isNotEmpty()) {
            dao.insertCourses(toInsert)
        }
        return toInsert.size to skipped
    }

    suspend fun deleteCourse(course: CourseEntity) {
        if (course.isManual) {
            dao.softDeleteCourseById(course.id, System.currentTimeMillis(), getOrCreateDeviceSyncId())
        } else {
            dao.deleteCourseById(course.id)
        }
    }

    /**
     * Removes a single [week] from [course]. If no weeks remain, deletes/soft-deletes the slot.
     * @return true if the entire course row was deleted, false if only the single week was removed.
     */
    suspend fun deleteCourseSingleWeek(course: CourseEntity, week: Int): Boolean {
        val remaining = course.weeks.filter { it != week }
        if (remaining.isEmpty()) {
            deleteCourse(course)
            return true
        }
        val weekType = when {
            remaining.all { it % 2 == 1 } && remaining.size > 1 -> "odd"
            remaining.all { it % 2 == 0 } && remaining.size > 1 -> "even"
            else -> "all"
        }
        dao.updateCourse(
            course.copy(
                weeksCsv = remaining.joinToString(","),
                weekType = weekType,
                originalWeeks = ScheduleAndExportUtils.formatWeeks(remaining),
                updatedAtMillis = System.currentTimeMillis(),
                updatedByDeviceId = getOrCreateDeviceSyncId()
            )
        )
        return false
    }

    /**
     * Deletes all slots in ([year], [term]) matching [canonicalKey] (same course + same teacher).
     */
    suspend fun deleteAllMatchingCourses(year: Int, term: Int, canonicalKey: String): Int {
        val all = dao.getCoursesForSemesterSync(year, term)
        val matched = all.filter {
            com.example.ui.theme.canonicalCourseKey(it.name, it.teacher) == canonicalKey
        }
        val now = System.currentTimeMillis()
        val devId = getOrCreateDeviceSyncId()
        for (c in matched) {
            if (c.isManual) {
                dao.softDeleteCourseById(c.id, now, devId)
            } else {
                dao.deleteCourseById(c.id)
            }
        }
        return matched.size
    }

    suspend fun deleteCourseById(id: Long) {
        dao.softDeleteCourseById(id, System.currentTimeMillis(), getOrCreateDeviceSyncId())
    }

    suspend fun addReminder(reminder: CourseReminderEntity): Long {
        val now = System.currentTimeMillis()
        return dao.insertReminder(
            reminder.copy(
                syncId = reminder.syncId.ifBlank { java.util.UUID.randomUUID().toString().lowercase() },
                updatedAtMillis = now,
                deletedAtMillis = null,
                updatedByDeviceId = getOrCreateDeviceSyncId()
            )
        )
    }

    suspend fun updateReminder(reminder: CourseReminderEntity) {
        dao.updateReminder(
            reminder.copy(
                updatedAtMillis = System.currentTimeMillis(),
                deletedAtMillis = null,
                updatedByDeviceId = getOrCreateDeviceSyncId()
            )
        )
    }

    suspend fun toggleReminderDone(id: Long, isDone: Boolean) {
        dao.updateReminderDone(id, isDone, System.currentTimeMillis(), getOrCreateDeviceSyncId())
    }

    suspend fun deleteReminder(id: Long) {
        dao.softDeleteReminderById(id, System.currentTimeMillis(), getOrCreateDeviceSyncId())
    }

    /**
     * Purges soft-deleted course & reminder tombstones older than [retentionDays] (default 60 days),
     * aligned with the cross-platform cloud sync tombstone GC policy.
     */
    suspend fun purgeExpiredTombstones(retentionDays: Int = 60): Int {
        val cutoff = System.currentTimeMillis() - retentionDays.toLong() * 86_400_000L
        return dao.purgeExpiredCourseTombstones(cutoff) + dao.purgeExpiredReminderTombstones(cutoff)
    }

    /**
     * Incrementally diffs incoming grades against local Room grades by `gradeKey`.
     * @return `true` only when at least one grade row was added, updated, or deleted.
     */
    suspend fun replaceAllGrades(grades: List<GradeEntity>): Boolean {
        val existing = dao.getAllGradesSync()
        val plan = com.example.data.sync.CourseDedupeUtils.computeGradesDiff(existing, grades)
        if (plan.hasChanges) {
            dao.applyGradesDiffAtomically(plan.toInsert, plan.toUpdate, plan.toDeleteIds)
        }
        return plan.hasChanges
    }

    suspend fun addGrabTarget(target: GrabTargetEntity) {
        dao.insertGrabTarget(target)
    }

    suspend fun updateGrabTargetStatus(id: Long, status: String) {
        dao.updateGrabTargetStatus(id, status)
    }

    suspend fun updateGrabTargetStatusByCode(code: String, status: String, currentList: List<GrabTargetEntity>) {
        currentList.filter { it.code.equals(code, ignoreCase = true) }.forEach {
            dao.updateGrabTargetStatus(it.id, status)
        }
    }

    suspend fun resetAllGrabTargetStatuses() {
        dao.resetAllGrabTargetStatuses()
    }

    suspend fun deleteGrabTarget(id: Long) {
        dao.deleteGrabTargetById(id)
    }

    /**
     * Parses raw JSON payload from Zhengfang JWGLXT `/kbcx/xskbcx_cxXsgrkb.html`
     * or DOM-extracted schedule payload from the WebView.
     */
    fun parseJwglxtScheduleJson(jsonStr: String, year: Int, term: Int): List<CourseEntity> {
        val out = mutableListOf<CourseEntity>()
        val root = JSONObject(jsonStr)

        // Extract student name if present in xsxx
        root.optJSONObject("xsxx")?.let { xs ->
            val xm = xs.optString("XM").ifBlank { xs.optString("xm") }
            if (xm.isNotBlank()) saveStudentName(xm)
        }

        val kbList = root.optJSONArray("kbList") ?: root.optJSONArray("kb") ?: JSONArray()

        for (i in 0 until kbList.length()) {
            val c = kbList.optJSONObject(i) ?: continue
            val name = c.optString("kcmc").ifBlank { c.optString("mc", "未命名课程") }
            val position = c.optString("cdmc").ifBlank { c.optString("cd", "未指定地点") }
            val teacher = c.optString("xm").ifBlank { c.optString("jsxm", "未知教师") }

            val dayRaw = c.optString("xqj").ifBlank { c.optString("xqjmc", "1") }
            val day = dayRaw.toIntOrNull() ?: when {
                dayRaw.contains("一") -> 1
                dayRaw.contains("二") -> 2
                dayRaw.contains("三") -> 3
                dayRaw.contains("四") -> 4
                dayRaw.contains("五") -> 5
                dayRaw.contains("六") -> 6
                dayRaw.contains("日") || dayRaw.contains("天") -> 7
                else -> 1
            }.coerceIn(1, 7)

            val jcorRaw = c.optString("jcor")
                .ifBlank { c.optString("jcs") }
                .ifBlank { c.optString("jc") }
                .ifBlank { c.optString("skjc", "1-2") }
                .replace("第", "").replace("节", "").trim()
            val sections = mutableListOf<Int>()
            if (jcorRaw.contains("-")) {
                val sp = jcorRaw.split("-")
                val a = sp.getOrNull(0)?.trim()?.toIntOrNull()
                val b = sp.getOrNull(1)?.trim()?.toIntOrNull()
                if (a != null && b != null && a <= b) {
                    for (s in a..b) sections.add(s)
                } else if (a != null) {
                    sections.add(a)
                }
            } else if (jcorRaw.contains(",")) {
                jcorRaw.split(",").mapNotNull { it.trim().toIntOrNull() }.forEach { sections.add(it) }
            } else {
                jcorRaw.toIntOrNull()?.let { sections.add(it) }
            }
            if (sections.isEmpty()) sections.addAll(listOf(1, 2))

            val zcdRaw = c.optString("zcd")
                .ifBlank { c.optString("zc") }
                .ifBlank { c.optString("skzc", "1-16周") }
            val weeks = ScheduleAndExportUtils.parseZcd(zcdRaw)
            val weekType = when {
                Regex("[（(]单[）)]").containsMatchIn(zcdRaw) -> "odd"
                Regex("[（(]双[）)]").containsMatchIn(zcdRaw) -> "even"
                else -> "all"
            }
            val origWeeks = ScheduleAndExportUtils.formatWeeks(weeks)
            val sectionsCsv = sections.joinToString(",")
            val cleanName = name.replace(Regex("[★○●◇◆]"), "").trim()

            val exists = out.any {
                it.cleanName == cleanName &&
                    it.day == day &&
                    it.sectionsCsv == sectionsCsv &&
                    it.originalWeeks == origWeeks
            }
            if (!exists) {
                out.add(
                    CourseEntity(
                        year = year,
                        term = term,
                        name = name,
                        teacher = teacher,
                        position = position,
                        day = day,
                        sectionsCsv = sectionsCsv,
                        weeksCsv = weeks.joinToString(","),
                        weekType = weekType,
                        originalWeeks = origWeeks
                    )
                )
            }
        }

        // Practice courses (array of objects/strings, or single string field)
        fun pushPrac(pc: CourseEntity) {
            if (pc.name.isBlank()) return
            if (out.none { it.cleanName == pc.cleanName && it.isPracticeCourse }) {
                out.add(pc)
            }
        }

        val sjkField = root.opt("sjkList")
            ?: root.opt("sjkcList")
            ?: root.opt("sjkc")
            ?: root.opt("sjList")
            ?: root.opt("sjkcStr")

        when (sjkField) {
            is JSONArray -> {
                for (i in 0 until sjkField.length()) {
                    val elem = sjkField.opt(i)
                    when (elem) {
                        is String -> parseSjkcStr(elem, year, term).forEach(::pushPrac)
                        is JSONObject -> {
                            val rawStr = elem.optString("sjkcgs").ifBlank { elem.optString("sjkc") }.trim()
                            val zcd = elem.optString("zcd")
                                .ifBlank { elem.optString("qsjsz") }
                                .ifBlank { elem.optString("qsz") }
                                .trim()
                            val kcmc = elem.optString("kcmc")
                                .ifBlank { elem.optString("sjkcmc") }
                                .ifBlank { elem.optString("mc") }
                                .trim()
                            if (rawStr.isNotEmpty() && (kcmc.isEmpty() || zcd.isEmpty())) {
                                val parsed = parseSjkcStr(rawStr, year, term)
                                if (parsed.isNotEmpty()) {
                                    parsed.forEach(::pushPrac)
                                    continue
                                }
                            }
                            if (zcd.isEmpty() && rawStr.isEmpty()) continue
                            val weeks = ScheduleAndExportUtils.parseZcd(zcd)
                            pushPrac(
                                CourseEntity(
                                    year = year,
                                    term = term,
                                    name = kcmc.ifBlank { "实践课程" },
                                    teacher = elem.optString("xm").ifBlank { elem.optString("jsxm", "未知教师") },
                                    position = elem.optString("cdmc", "未指定地点"),
                                    day = null,
                                    sectionsCsv = "",
                                    weeksCsv = weeks.joinToString(","),
                                    weekType = "all",
                                    originalWeeks = ScheduleAndExportUtils.formatWeeks(weeks)
                                )
                            )
                        }
                    }
                }
            }
            is String -> parseSjkcStr(sjkField, year, term).forEach(::pushPrac)
        }

        return out
    }

    private fun parseSjkcStr(str: String, year: Int, term: Int): List<CourseEntity> {
        val out = mutableListOf<CourseEntity>()
        if (str.isBlank()) return out
        val idx = str.indexOf("实践课程")
        val targetText = if (idx >= 0) str.substring(idx).replaceFirst(Regex("^实践课程[：:]\\s*"), "") else str
        val regex = Regex("^([\\u4e00-\\u9fa5a-zA-Z0-9（）()+\\-ⅠⅡⅢⅣⅤ]+)\\s*[●•·\\s]+\\s*([^\\s●(（/]+)(?:[（(]共?\\d+周[）)])?[/／\\s]*([第0-9\\-,、~～—–()（）单双周]*\\d[第0-9\\-,、~～—–()（）单双周]*)")
        for (rawItem in targetText.split(Regex("[;；]"))) {
            val item = rawItem.trim()
            if (item.isEmpty()) continue
            val m = regex.find(item) ?: continue
            val name = m.groupValues[1].trim()
            val teacher = m.groupValues[2].trim()
            val wkRaw = m.groupValues[3]
            val weeks = ScheduleAndExportUtils.parseZcd(wkRaw)
            if (weeks.isNotEmpty() && name.length <= 30 && !name.contains("课表") && !name.contains("学号")) {
                val wkType = when {
                    Regex("[（(]单[）)]").containsMatchIn(wkRaw) -> "odd"
                    Regex("[（(]双[）)]").containsMatchIn(wkRaw) -> "even"
                    else -> "all"
                }
                out.add(
                    CourseEntity(
                        year = year,
                        term = term,
                        name = name,
                        teacher = teacher,
                        position = "未指定地点",
                        day = null,
                        sectionsCsv = "",
                        weeksCsv = weeks.joinToString(","),
                        weekType = wkType,
                        originalWeeks = ScheduleAndExportUtils.formatWeeks(weeks)
                    )
                )
            }
        }
        return out
    }

    /**
     * Parses raw JSON payload from Zhengfang JWGLXT grade API or `#tabGrid` DOM rows.
     */
    fun parseJwglxtGradesJson(jsonStr: String): List<GradeEntity> {
        val root = JSONObject(jsonStr)
        val items = root.optJSONArray("items")
            ?: root.optJSONArray("rows")
            ?: root.optJSONArray("datas")
            ?: JSONArray()
        val out = mutableListOf<GradeEntity>()

        for (i in 0 until items.length()) {
            val row = items.optJSONObject(i) ?: continue
            val name = row.optString("kcmc").trim()
            if (name.isEmpty()) continue
            val invalidFlag = row.optString("cjsfzf").trim()
            if (invalidFlag == "是" || invalidFlag == "1") continue

            val xm = row.optString("xm").trim()
            if (xm.isNotEmpty()) saveStudentName(xm)

            val xnm = row.optString("xnm").trim()
            val xqm = row.optString("xqm").trim()
            val xnmmc = row.optString("xnmmc").trim().ifEmpty {
                val y = xnm.toIntOrNull()
                if (y != null) "$y-${y + 1}" else xnm
            }
            val xqmmc = row.optString("xqmmc").trim().ifEmpty {
                when (xqm) {
                    "3" -> "1"
                    "12" -> "2"
                    "16" -> "3"
                    else -> xqm
                }
            }
            val semKey = "$xnm|$xqm"
            val semLabel = if (xnmmc.isNotEmpty() && xqmmc.isNotEmpty()) {
                "$xnmmc 第${xqmmc}学期"
            } else if (xnmmc.isNotEmpty()) {
                "${xnmmc}学年"
            } else {
                "成绩记录"
            }
            val semSort = (xnm.toIntOrNull() ?: 0) * 100 + (xqm.toIntOrNull() ?: 0)

            val credit = row.optString("xf").toDoubleOrNull() ?: 0.0
            val point = row.optString("jd").toDoubleOrNull() ?: 0.0
            val creditPoint = row.optString("xfjd").toDoubleOrNull()
                ?: String.format(java.util.Locale.US, "%.2f", credit * point).toDouble()
            val rawBfz = row.optString("bfzcj").trim()
            val rawCj = row.optString("cj").trim()
            val score = rawBfz.ifEmpty { rawCj.ifEmpty { "-" } }
            val scoreNum = rawBfz.toDoubleOrNull()
                ?: rawCj.toDoubleOrNull()
                ?: ScheduleAndExportUtils.SCORE_MAP[score]
                ?: 0.0
            val nature = row.optString("kcxzmc").trim().ifEmpty { "必修" }
            val kch = row.optString("kch").trim()
            val khfs = row.optString("khfsmc").trim()

            out.add(
                GradeEntity(
                    semKey = semKey,
                    semLabel = semLabel,
                    semSort = semSort,
                    name = name,
                    pyInitials = ScheduleAndExportUtils.toPinyinInitials(name),
                    nature = nature,
                    credit = credit,
                    score = score,
                    scoreNum = scoreNum,
                    point = point,
                    creditPoint = creditPoint,
                    kch = kch,
                    khfs = khfs
                )
            )
        }
        return out
    }

    fun parsePingjiaoListJson(jsonStr: String): List<PingjiaoCourseItem> {
        val arr = JSONArray(jsonStr)
        val out = mutableListOf<PingjiaoCourseItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id").ifBlank { "row_$i" }
            val courseName = obj.optString("courseName").trim()
            if (courseName.isEmpty()) continue
            val teacherName = obj.optString("teacherName").trim().ifEmpty { "授课教师" }
            val category = obj.optString("category").trim().ifEmpty { "正方教务评教" }
            val status = obj.optString("status").trim().ifEmpty { "未评" }
            out.add(
                PingjiaoCourseItem(
                    id = id,
                    courseName = courseName,
                    teacherName = teacherName,
                    courseCategory = category,
                    status = status,
                    questionCount = obj.optInt("questionCount", 0)
                )
            )
        }
        return out
    }

    fun parseSelectableCoursesJson(jsonStr: String): Triple<List<SelectableTabItem>, List<SelectableCourseItem>, String> {
        val root = JSONObject(jsonStr)
        val notice = root.optString("notice").trim()
        val tabs = mutableListOf<SelectableTabItem>()
        val tabArr = root.optJSONArray("tabs")
        if (tabArr != null) {
            for (i in 0 until tabArr.length()) {
                val t = tabArr.optJSONObject(i) ?: continue
                tabs.add(
                    SelectableTabItem(
                        index = t.optInt("index", i),
                        name = t.optString("name").ifBlank { "类别${i + 1}" },
                        isActive = t.optBoolean("active", false)
                    )
                )
            }
        }
        val courses = mutableListOf<SelectableCourseItem>()
        val cArr = root.optJSONArray("courses")
        if (cArr != null) {
            for (i in 0 until cArr.length()) {
                val c = cArr.optJSONObject(i) ?: continue
                val name = c.optString("name").trim()
                if (name.isEmpty()) continue
                courses.add(
                    SelectableCourseItem(
                        id = c.optString("id").ifBlank { "row_$i" },
                        kch = c.optString("kch").trim(),
                        name = name,
                        teacher = c.optString("teacher").ifBlank { "未知教师" },
                        credit = c.optString("credit").trim(),
                        timeInfo = c.optString("timeInfo").ifBlank { "见教务详情" },
                        location = c.optString("location").trim(),
                        capacityText = c.optString("capacity").ifBlank { "-" },
                        isSelected = c.optBoolean("isSelected", false),
                        isFull = c.optBoolean("isFull", false),
                        canSelect = c.optBoolean("canSelect", false)
                    )
                )
            }
        }
        return Triple(tabs, courses, notice)
    }

    // --- Academic Progress (N105515) Offline Cache & Parser ---

    fun loadCachedAcademicProgress(): AcademicProgressSnapshot? {
        val raw = prefs.getString("academic_progress_json_cache_v2", null) ?: return null
        return try {
            parseAcademicProgressJson(raw)
        } catch (_: Exception) {
            null
        }
    }

    fun saveAcademicProgressCache(rawJson: String): AcademicProgressSnapshot {
        val parsed = parseAcademicProgressJson(rawJson)
        val wrapped = JSONObject(rawJson).apply {
            if (!has("updatedAtMillis")) put("updatedAtMillis", System.currentTimeMillis())
        }
        prefs.edit().putString("academic_progress_json_cache_v2", wrapped.toString()).apply()
        return parsed.copy(updatedAtMillis = wrapped.optLong("updatedAtMillis", System.currentTimeMillis()))
    }

    fun getLastEmptyRoomCampus(): String =
        prefs.getString("last_empty_room_campus_v2", "") ?: ""

    fun saveLastEmptyRoomCampus(campusId: String) {
        prefs.edit().putString("last_empty_room_campus_v2", campusId).apply()
    }

    fun parseAcademicProgressJson(jsonStr: String): AcademicProgressSnapshot {
        val root = JSONObject(jsonStr)
        val summaryText = root.optString("summaryText").trim()
        var officialGpa = root.optString("officialGpa").trim()
        if (officialGpa.isBlank() && summaryText.isNotBlank()) {
            val m = Regex("绩点[^0-9]*([0-9]+(?:\\.[0-9]+)?)").find(summaryText)
            if (m != null) officialGpa = m.groupValues[1]
        }

        val nodesArr = root.optJSONArray("nodes") ?: JSONArray()
        val nodes = mutableListOf<CreditRequirementNode>()
        var rootReq = 0.0
        var rootEarned = 0.0
        var leafReqSum = 0.0
        var leafEarnedSum = 0.0

        for (i in 0 until nodesArr.length()) {
            val n = nodesArr.optJSONObject(i) ?: continue
            val id = n.optString("id").ifBlank { "node_$i" }
            val parentId = n.optString("parentId").trim()
            val title = n.optString("title").trim().ifBlank { "学分模块" }
            val req = n.optDouble("requiredCredits", n.optString("requiredCredits").toDoubleOrNull() ?: 0.0)
            val earned = n.optDouble("earnedCredits", n.optString("earnedCredits").toDoubleOrNull() ?: 0.0)
            val passed = n.optBoolean("passed", req > 0 && earned >= req)
            val depth = n.optInt("depth", 0)

            val cArr = n.optJSONArray("courses") ?: JSONArray()
            val cList = mutableListOf<PlanCourseItem>()
            for (j in 0 until cArr.length()) {
                val c = cArr.optJSONObject(j) ?: continue
                val cName = c.optString("courseName").trim()
                if (cName.isEmpty()) continue
                val statusStr = c.optString("status").trim().uppercase()
                val status = when {
                    statusStr == "PASSED" || statusStr.contains("已修") || statusStr.contains("通过") -> PlanCourseStatus.PASSED
                    statusStr == "IN_PROGRESS" || statusStr.contains("在修") || statusStr.contains("在读") -> PlanCourseStatus.IN_PROGRESS
                    statusStr == "FAILED" || statusStr.contains("未过") || statusStr.contains("不及格") -> PlanCourseStatus.FAILED
                    statusStr == "REPLACED" || statusStr.contains("替代") -> PlanCourseStatus.REPLACED
                    else -> PlanCourseStatus.UNTAKEN
                }
                cList.add(
                    PlanCourseItem(
                        courseCode = c.optString("courseCode").trim(),
                        courseName = cName,
                        credit = c.optString("credit").toDoubleOrNull() ?: c.optDouble("credit", 0.0),
                        nature = c.optString("nature").trim(),
                        status = status,
                        score = c.optString("score").trim(),
                        gradePoint = c.optString("gradePoint").trim(),
                        termLabel = c.optString("termLabel").trim()
                    )
                )
            }

            if (depth == 0 && (title.contains("总") || title.contains("毕业") || parentId.isBlank() || parentId == "0")) {
                if (req > rootReq) {
                    rootReq = req
                    rootEarned = earned
                }
            }
            if (depth == 1) {
                leafReqSum += req
                leafEarnedSum += earned
            }

            nodes.add(
                CreditRequirementNode(
                    id = id,
                    parentId = parentId,
                    title = title,
                    requiredCredits = req,
                    earnedCredits = earned,
                    passed = passed,
                    depth = depth,
                    courses = cList
                )
            )
        }

        val totalReq = if (rootReq > 0.0) rootReq else leafReqSum
        val totalEarned = if (rootReq > 0.0) rootEarned else leafEarnedSum

        // Count statuses from all plan courses as fallback if summary numbers weren't parsed
        val allCourses = nodes.flatMap { it.courses }.distinctBy { it.courseCode.ifBlank { it.courseName } }
        val pPassed = root.optInt("plannedPassed", -1).takeIf { it >= 0 }
            ?: allCourses.count { it.status == PlanCourseStatus.PASSED || it.status == PlanCourseStatus.REPLACED }
        val pFailed = root.optInt("plannedFailed", -1).takeIf { it >= 0 }
            ?: allCourses.count { it.status == PlanCourseStatus.FAILED }
        val pUntaken = root.optInt("plannedUntaken", -1).takeIf { it >= 0 }
            ?: allCourses.count { it.status == PlanCourseStatus.UNTAKEN }
        val pInProg = root.optInt("plannedInProgress", -1).takeIf { it >= 0 }
            ?: allCourses.count { it.status == PlanCourseStatus.IN_PROGRESS }
        val pTotal = root.optInt("plannedTotal", -1).takeIf { it >= 0 }
            ?: (pPassed + pFailed + pUntaken + pInProg)

        return AcademicProgressSnapshot(
            officialGpa = officialGpa.ifBlank { "-" },
            summaryText = summaryText,
            plannedTotal = pTotal,
            plannedPassed = pPassed,
            plannedFailed = pFailed,
            plannedUntaken = pUntaken,
            plannedInProgress = pInProg,
            extraPassed = root.optInt("extraPassed", 0),
            extraInProgress = root.optInt("extraInProgress", 0),
            totalRequiredCredits = totalReq,
            totalEarnedCredits = totalEarned,
            updatedAtMillis = root.optLong("updatedAtMillis", System.currentTimeMillis()),
            nodes = nodes
        )
    }

    // --- Empty Classroom Finder (N2155) Parsers ---

    fun parseEmptyRoomMetaJson(jsonStr: String): EmptyRoomMeta {
        val root = JSONObject(jsonStr)
        fun readOpts(key: String): List<EmptyRoomOption> {
            val arr = root.optJSONArray(key) ?: return emptyList()
            val out = mutableListOf<EmptyRoomOption>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val v = o.optString("value").trim()
                val l = o.optString("label").trim()
                if (l.isNotEmpty()) out.add(EmptyRoomOption(v, l))
            }
            return out
        }
        return EmptyRoomMeta(
            xnm = root.optString("xnm").trim(),
            xqm = root.optString("xqm").trim(),
            semesterLabel = root.optString("semesterLabel").trim(),
            campuses = readOpts("campuses"),
            buildings = readOpts("buildings"),
            categories = readOpts("categories"),
            defaultCampusId = root.optString("defaultCampusId").trim()
        )
    }

    fun parseEmptyRoomBuildingsJson(jsonStr: String): List<EmptyRoomOption> {
        val arr = JSONArray(jsonStr)
        val out = mutableListOf<EmptyRoomOption>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val v = o.optString("value").trim()
            val l = o.optString("label").trim()
            if (l.isNotEmpty()) out.add(EmptyRoomOption(v, l))
        }
        return out
    }

    fun parseEmptyClassroomsJson(
        jsonStr: String,
        fallbackBuildingLabel: String = ""
    ): List<EmptyClassroomItem> {
        val root = JSONObject(jsonStr)
        val items = root.optJSONArray("items")
            ?: root.optJSONArray("rows")
            ?: root.optJSONArray("datas")
            ?: JSONArray()
        val out = mutableListOf<EmptyClassroomItem>()
        for (i in 0 until items.length()) {
            val r = items.optJSONObject(i) ?: continue
            val name = r.optString("cdmc").ifBlank { r.optString("name") }.trim()
            if (name.isEmpty()) continue
            val rawBuilding = r.optString("jxlmc")
                .ifBlank { r.optString("lhmc") }
                .ifBlank {
                    val lh = r.optString("lh").trim()
                    if (lh.isNotEmpty() && !lh.all { it.isDigit() }) lh else ""
                }
                .trim()
            val campus = r.optString("xqmc").ifBlank { r.optString("campus") }.trim()
            val building = rawBuilding
                .ifBlank { fallbackBuildingLabel.trim() }
                .ifBlank { inferEcutBuildingName(name) }
                .ifBlank { campus.ifBlank { "教学楼" } }
            val seats = r.optString("zws").toIntOrNull()
                ?: r.optInt("zws", 0)
            val examSeats = r.optString("kszws1").toIntOrNull()
                ?: r.optString("kszws").toIntOrNull()
                ?: r.optInt("kszws1", 0)
            out.add(
                EmptyClassroomItem(
                    name = name,
                    code = r.optString("cdbh").ifBlank { r.optString("cd_id") }.trim(),
                    building = building,
                    campus = campus,
                    category = r.optString("cdlbmc").ifBlank { r.optString("category") }.trim().ifBlank { "教室" },
                    seats = seats,
                    examSeats = examSeats,
                    floor = r.optString("lc").ifBlank { r.optString("lch") }.trim(),
                    department = r.optString("jgmc").ifBlank { r.optString("tgxymc") }.trim()
                )
            )
        }
        return out
    }

    private fun inferEcutBuildingName(roomName: String): String {
        val clean = roomName.trim()
        // e.g. "3-101" -> "3号教学楼", "4-205" -> "4号教学楼", "1-102" -> "1号教学楼"
        val dashMatch = Regex("""^(\d{1,2})[-－_]\d+""").find(clean)
        if (dashMatch != null) {
            return "${dashMatch.groupValues[1]}号教学楼"
        }
        // e.g. "一教101", "二教-801", "三教203"
        val cnTeach = Regex("""^([一二三四五六七八九十]+教)""").find(clean)
        if (cnTeach != null) return cnTeach.groupValues[1]
        // Named campus buildings (e.g. "地学楼A101", "国防科技楼201", "核工楼403", "软件楼303", "实验大楼501")
        val namedMatch = Regex("""^([\u4e00-\u9fa5]{2,8}(?:大楼|科技楼|教学楼|实验楼|楼|馆|中心))""").find(clean)
        if (namedMatch != null) return namedMatch.groupValues[1]
        return ""
    }
}
