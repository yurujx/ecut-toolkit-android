package com.example.data.sync

import com.example.data.local.CourseEntity
import com.example.data.local.CourseReminderEntity
import com.example.data.local.GradeEntity
import com.example.ui.theme.normalizeCourseNameForMatch
import java.util.Locale

/**
 * Cross-platform course & grade deduplication and incremental diff engine.
 * Rules match iOS ref `main@4cd8eb2` character-for-character so Android and iOS
 * converge to identical active records and tombstones without endless ping-pong.
 */
object CourseDedupeUtils {

    private val SINGLE_SAME_RANGE_WEEK_REGEX = Regex("^(\\d{1,2})-\\1周$")

    fun sortedCsvInts(csv: String): String {
        if (csv.isBlank()) return ""
        return csv.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .distinct()
            .sorted()
            .joinToString(",")
    }

    fun courseSlotKey(
        year: Int,
        term: Int,
        name: String,
        day: Int?,
        sectionsCsv: String,
        weeksCsv: String
    ): String {
        val normName = normalizeCourseNameForMatch(name)
        val normSections = sortedCsvInts(sectionsCsv)
        val normWeeks = sortedCsvInts(weeksCsv)
        return "$year|$term|$normName|${day ?: -1}|$normSections|$normWeeks"
    }

    fun courseSlotKey(course: CourseEntity): String =
        courseSlotKey(
            year = course.year,
            term = course.term,
            name = course.name,
            day = course.day,
            sectionsCsv = course.sectionsCsv,
            weeksCsv = course.weeksCsv
        )

    fun courseSlotKey(course: SyncCourseDTO): String =
        courseSlotKey(
            year = course.year,
            term = course.term,
            name = course.name,
            day = course.day,
            sectionsCsv = course.sectionsCsv,
            weeksCsv = course.weeksCsv
        )

    fun gradeKey(semKey: String, kch: String, name: String, nature: String): String =
        "${semKey.trim()}|${kch.trim()}|${name.trim()}|${nature.trim()}"

    fun gradeKey(grade: GradeEntity): String =
        gradeKey(grade.semKey, grade.kch, grade.name, grade.nature)

    fun gradeKey(grade: SyncGradeDTO): String =
        gradeKey(grade.semKey, grade.kch, grade.name, grade.nature)

    /**
     * Computes quality score for keeping the cleanest representation among duplicate active slots.
     * Exact parity with iOS `courseDedupeQualityScore`.
     */
    fun courseDedupeQualityScore(
        position: String,
        teacher: String,
        originalWeeks: String
    ): Int {
        var score = 0
        val pos = position.trim()
        val tea = teacher.trim()
        val weeks = originalWeeks.trim()

        if (pos.isNotEmpty() && pos != "未指定地点") {
            score += 40
            if (tea.isNotEmpty() && pos.contains(tea)) {
                score -= 20
            }
            if (pos == "实践环节") {
                score += 10
            }
        }
        if (tea.isNotEmpty()) {
            score += 10
        }
        if (weeks.isNotEmpty()) {
            score += 5
            if (SINGLE_SAME_RANGE_WEEK_REGEX.matches(weeks)) {
                score -= 8
            }
            if (weeks.contains("(单)") || weeks.contains("(双)") ||
                weeks.contains("（单）") || weeks.contains("（双）")
            ) {
                score += 6
            }
            if (weeks.split(",").size >= 4) {
                score -= 4
            }
        }
        return score
    }

    /**
     * Winner comparison for duplicate active records sharing the same `slotKey`:
     * 1. Higher quality score
     * 2. Larger `updatedAtMillis`
     * 3. Lexicographically larger lowercase `syncId`
     */
    fun shouldPreferCandidateForDedupe(
        candPosition: String,
        candTeacher: String,
        candOriginalWeeks: String,
        candUpdatedAtMillis: Long,
        candSyncId: String,
        currPosition: String,
        currTeacher: String,
        currOriginalWeeks: String,
        currUpdatedAtMillis: Long,
        currSyncId: String
    ): Boolean {
        val candScore = courseDedupeQualityScore(candPosition, candTeacher, candOriginalWeeks)
        val currScore = courseDedupeQualityScore(currPosition, currTeacher, currOriginalWeeks)
        if (candScore != currScore) return candScore > currScore
        if (candUpdatedAtMillis != currUpdatedAtMillis) return candUpdatedAtMillis > currUpdatedAtMillis
        return candSyncId.lowercase(Locale.ROOT) > currSyncId.lowercase(Locale.ROOT)
    }

    fun shouldPreferDtoForDedupe(candidate: SyncCourseDTO, current: SyncCourseDTO): Boolean =
        shouldPreferCandidateForDedupe(
            candPosition = candidate.position,
            candTeacher = candidate.teacher,
            candOriginalWeeks = candidate.originalWeeks,
            candUpdatedAtMillis = candidate.updatedAtMillis,
            candSyncId = candidate.syncId,
            currPosition = current.position,
            currTeacher = current.teacher,
            currOriginalWeeks = current.originalWeeks,
            currUpdatedAtMillis = current.updatedAtMillis,
            currSyncId = current.syncId
        )

    fun shouldPreferEntityForDedupe(candidate: CourseEntity, current: CourseEntity): Boolean =
        shouldPreferCandidateForDedupe(
            candPosition = candidate.position,
            candTeacher = candidate.teacher,
            candOriginalWeeks = candidate.originalWeeks,
            candUpdatedAtMillis = candidate.updatedAtMillis,
            candSyncId = candidate.syncId,
            currPosition = current.position,
            currTeacher = current.teacher,
            currOriginalWeeks = current.originalWeeks,
            currUpdatedAtMillis = current.updatedAtMillis,
            currSyncId = current.syncId
        )

    /**
     * Deduplicates active `manual_courses` DTOs by `slotKey`.
     * Losing active duplicates become soft-delete tombstones with
     * `tombstoneTs = max(loser.updatedAtMillis, winner.updatedAtMillis) + 1`,
     * propagating cleanup reliably to peer devices without resurrecting losers.
     */
    fun dedupeManualCourseDtos(courses: List<SyncCourseDTO>): List<SyncCourseDTO> {
        val (deleted, active) = courses.partition { it.deletedAtMillis != null }
        if (active.size <= 1) return courses.sortedBy { it.syncId.lowercase(Locale.ROOT) }

        val grouped = LinkedHashMap<String, MutableList<SyncCourseDTO>>()
        for (c in active) {
            grouped.getOrPut(courseSlotKey(c)) { mutableListOf() }.add(c)
        }

        val out = ArrayList<SyncCourseDTO>(courses.size)
        out.addAll(deleted)

        for ((_, group) in grouped) {
            if (group.size == 1) {
                out.add(group[0])
                continue
            }
            var winner = group[0]
            for (i in 1 until group.size) {
                if (shouldPreferDtoForDedupe(group[i], winner)) {
                    winner = group[i]
                }
            }
            out.add(winner)
            for (item in group) {
                if (item.syncId.equals(winner.syncId, ignoreCase = true) && item === winner) continue
                val tombstoneTs = maxOf(item.updatedAtMillis, winner.updatedAtMillis) + 1L
                out.add(
                    item.copy(
                        deletedAtMillis = tombstoneTs,
                        updatedAtMillis = tombstoneTs
                    )
                )
            }
        }
        return out.sortedBy { it.syncId.lowercase(Locale.ROOT) }
    }

    /**
     * Deduplicates active official (`edu_snapshot`) course DTOs by `slotKey`.
     * Losing duplicates are physically dropped (no tombstones).
     */
    fun dedupeOfficialCourseDtos(courses: List<SyncCourseDTO>): List<SyncCourseDTO> {
        val active = courses.filter { it.deletedAtMillis == null }
        if (active.size <= 1) return active.sortedBy { it.syncId.lowercase(Locale.ROOT) }

        val winnersByKey = LinkedHashMap<String, SyncCourseDTO>()
        for (c in active) {
            val key = courseSlotKey(c)
            val existing = winnersByKey[key]
            if (existing == null || shouldPreferDtoForDedupe(c, existing)) {
                winnersByKey[key] = c
            }
        }
        return winnersByKey.values.sortedBy { it.syncId.lowercase(Locale.ROOT) }
    }

    /**
     * Deduplicates incoming `CourseEntity` list by `slotKey`, keeping only the highest-scored winner per slot.
     */
    fun dedupeCourseEntitiesBySlot(courses: List<CourseEntity>): List<CourseEntity> {
        if (courses.size <= 1) return courses
        val winnersByKey = LinkedHashMap<String, CourseEntity>()
        for (c in courses) {
            val key = courseSlotKey(c)
            val existing = winnersByKey[key]
            if (existing == null || shouldPreferEntityForDedupe(c, existing)) {
                winnersByKey[key] = c
            }
        }
        return winnersByKey.values.toList()
    }

    // --- Incremental Diff Plans (Pure Kotlin, 100% JVM-Testable) ---

    data class CourseDiffPlan(
        val toInsert: List<CourseEntity>,
        val toUpdate: List<CourseEntity>,
        val toDeleteIds: List<Long>
    ) {
        val hasChanges: Boolean
            get() = toInsert.isNotEmpty() || toUpdate.isNotEmpty() || toDeleteIds.isNotEmpty()
    }

    data class ReminderDiffPlan(
        val toInsert: List<CourseReminderEntity>,
        val toUpdate: List<CourseReminderEntity>,
        val toDeleteIds: List<Long>
    ) {
        val hasChanges: Boolean
            get() = toInsert.isNotEmpty() || toUpdate.isNotEmpty() || toDeleteIds.isNotEmpty()
    }

    data class GradeDiffPlan(
        val toInsert: List<GradeEntity>,
        val toUpdate: List<GradeEntity>,
        val toDeleteIds: List<Long>
    ) {
        val hasChanges: Boolean
            get() = toInsert.isNotEmpty() || toUpdate.isNotEmpty() || toDeleteIds.isNotEmpty()
    }

    /**
     * Computes incremental diff for official courses (either single semester or full official set) by `slotKey`.
     * Identical rows keep their existing Room `id`, `syncId`, `updatedAtMillis`, and `updatedByDeviceId` untouched.
     */
    fun computeOfficialCoursesDiff(
        existing: List<CourseEntity>,
        incoming: List<CourseEntity>,
        nowMillis: Long,
        deviceId: String,
        preserveIncomingMetadata: Boolean = false
    ): CourseDiffPlan {
        val dedupedIncoming = dedupeCourseEntitiesBySlot(incoming.filter { it.deletedAtMillis == null })

        // Pick one canonical existing row per slotKey; any duplicate existing rows are scheduled for deletion
        val existingByKey = LinkedHashMap<String, CourseEntity>()
        val deleteIds = mutableListOf<Long>()
        for (row in existing) {
            if (row.deletedAtMillis != null) {
                deleteIds.add(row.id)
                continue
            }
            val key = courseSlotKey(row)
            val prev = existingByKey[key]
            if (prev == null) {
                existingByKey[key] = row
            } else if (shouldPreferEntityForDedupe(row, prev)) {
                deleteIds.add(prev.id)
                existingByKey[key] = row
            } else {
                deleteIds.add(row.id)
            }
        }

        val toInsert = mutableListOf<CourseEntity>()
        val toUpdate = mutableListOf<CourseEntity>()
        val matchedKeys = HashSet<String>()

        for (inc in dedupedIncoming) {
            val key = courseSlotKey(inc)
            val cur = existingByKey[key]
            if (cur == null) {
                toInsert.add(
                    inc.copy(
                        id = 0L,
                        isManual = false,
                        syncId = inc.syncId.ifBlank { java.util.UUID.randomUUID().toString().lowercase(Locale.ROOT) },
                        updatedAtMillis = if (preserveIncomingMetadata && inc.updatedAtMillis > 0L) inc.updatedAtMillis else nowMillis,
                        deletedAtMillis = null,
                        updatedByDeviceId = if (preserveIncomingMetadata && inc.updatedByDeviceId.isNotBlank()) {
                            inc.updatedByDeviceId.lowercase(Locale.ROOT)
                        } else {
                            deviceId.lowercase(Locale.ROOT)
                        }
                    )
                )
            } else {
                matchedKeys.add(key)
                val sameContent = cur.year == inc.year &&
                    cur.term == inc.term &&
                    cur.name == inc.name &&
                    cur.teacher == inc.teacher &&
                    cur.position == inc.position &&
                    cur.day == inc.day &&
                    cur.sectionsCsv == inc.sectionsCsv &&
                    cur.weeksCsv == inc.weeksCsv &&
                    cur.weekType == inc.weekType &&
                    cur.originalWeeks == inc.originalWeeks &&
                    cur.deletedAtMillis == null &&
                    !cur.isManual
                if (!sameContent) {
                    toUpdate.add(
                        cur.copy(
                            year = inc.year,
                            term = inc.term,
                            name = inc.name,
                            teacher = inc.teacher,
                            position = inc.position,
                            day = inc.day,
                            sectionsCsv = inc.sectionsCsv,
                            weeksCsv = inc.weeksCsv,
                            weekType = inc.weekType,
                            originalWeeks = inc.originalWeeks,
                            isManual = false,
                            syncId = if (preserveIncomingMetadata && inc.syncId.isNotBlank()) inc.syncId else cur.syncId,
                            updatedAtMillis = if (preserveIncomingMetadata && inc.updatedAtMillis > 0L) inc.updatedAtMillis else nowMillis,
                            deletedAtMillis = null,
                            updatedByDeviceId = if (preserveIncomingMetadata && inc.updatedByDeviceId.isNotBlank()) {
                                inc.updatedByDeviceId.lowercase(Locale.ROOT)
                            } else {
                                deviceId.lowercase(Locale.ROOT)
                            }
                        )
                    )
                }
            }
        }

        for ((key, row) in existingByKey) {
            if (key !in matchedKeys) {
                deleteIds.add(row.id)
            }
        }

        return CourseDiffPlan(
            toInsert = toInsert,
            toUpdate = toUpdate,
            toDeleteIds = deleteIds
        )
    }

    /**
     * Computes incremental diff for grades by `gradeKey = "$semKey|$kch|$name|$nature"`.
     */
    fun computeGradesDiff(
        existing: List<GradeEntity>,
        incoming: List<GradeEntity>
    ): GradeDiffPlan {
        val dedupedIncoming = LinkedHashMap<String, GradeEntity>()
        for (g in incoming) {
            dedupedIncoming[gradeKey(g)] = g
        }

        val existingByKey = LinkedHashMap<String, GradeEntity>()
        val deleteIds = mutableListOf<Long>()
        for (row in existing) {
            val key = gradeKey(row)
            if (key in existingByKey) {
                deleteIds.add(row.id)
            } else {
                existingByKey[key] = row
            }
        }

        val toInsert = mutableListOf<GradeEntity>()
        val toUpdate = mutableListOf<GradeEntity>()
        val matchedKeys = HashSet<String>()

        for ((key, inc) in dedupedIncoming) {
            val cur = existingByKey[key]
            if (cur == null) {
                toInsert.add(inc.copy(id = 0L))
            } else {
                matchedKeys.add(key)
                val sameContent = cur.semKey == inc.semKey &&
                    cur.semLabel == inc.semLabel &&
                    cur.semSort == inc.semSort &&
                    cur.name == inc.name &&
                    cur.pyInitials == inc.pyInitials &&
                    cur.nature == inc.nature &&
                    cur.credit == inc.credit &&
                    cur.score == inc.score &&
                    cur.scoreNum == inc.scoreNum &&
                    cur.point == inc.point &&
                    cur.creditPoint == inc.creditPoint &&
                    cur.kch == inc.kch &&
                    cur.khfs == inc.khfs
                if (!sameContent) {
                    toUpdate.add(inc.copy(id = cur.id))
                }
            }
        }

        for ((key, row) in existingByKey) {
            if (key !in matchedKeys) {
                deleteIds.add(row.id)
            }
        }

        return GradeDiffPlan(
            toInsert = toInsert,
            toUpdate = toUpdate,
            toDeleteIds = deleteIds
        )
    }

    /**
     * Computes field-level diff for applying merged `manual_courses` by lowercase `syncId`.
     */
    fun computeManualCoursesSyncDiff(
        existing: List<CourseEntity>,
        target: List<CourseEntity>
    ): CourseDiffPlan {
        val existingById = LinkedHashMap<String, CourseEntity>()
        val deleteIds = mutableListOf<Long>()
        for (row in existing) {
            val key = row.syncId.trim().lowercase(Locale.ROOT)
            if (key.isEmpty() || key in existingById) {
                deleteIds.add(row.id)
            } else {
                existingById[key] = row
            }
        }

        val toInsert = mutableListOf<CourseEntity>()
        val toUpdate = mutableListOf<CourseEntity>()
        val matched = HashSet<String>()

        for (inc in target) {
            val key = inc.syncId.trim().lowercase(Locale.ROOT)
            if (key.isEmpty()) continue
            val cur = existingById[key]
            if (cur == null) {
                toInsert.add(inc.copy(id = 0L, isManual = true))
            } else {
                matched.add(key)
                val normalizedInc = inc.copy(id = cur.id, isManual = true)
                if (cur != normalizedInc) {
                    toUpdate.add(normalizedInc)
                }
            }
        }

        for ((key, row) in existingById) {
            if (key !in matched) {
                deleteIds.add(row.id)
            }
        }

        return CourseDiffPlan(toInsert, toUpdate, deleteIds)
    }

    /**
     * Computes field-level diff for applying merged `reminders` by lowercase `syncId`.
     */
    fun computeRemindersSyncDiff(
        existing: List<CourseReminderEntity>,
        target: List<CourseReminderEntity>
    ): ReminderDiffPlan {
        val existingById = LinkedHashMap<String, CourseReminderEntity>()
        val deleteIds = mutableListOf<Long>()
        for (row in existing) {
            val key = row.syncId.trim().lowercase(Locale.ROOT)
            if (key.isEmpty() || key in existingById) {
                deleteIds.add(row.id)
            } else {
                existingById[key] = row
            }
        }

        val toInsert = mutableListOf<CourseReminderEntity>()
        val toUpdate = mutableListOf<CourseReminderEntity>()
        val matched = HashSet<String>()

        for (inc in target) {
            val key = inc.syncId.trim().lowercase(Locale.ROOT)
            if (key.isEmpty()) continue
            val cur = existingById[key]
            if (cur == null) {
                toInsert.add(inc.copy(id = 0L))
            } else {
                matched.add(key)
                val normalizedInc = inc.copy(id = cur.id)
                if (cur != normalizedInc) {
                    toUpdate.add(normalizedInc)
                }
            }
        }

        for ((key, row) in existingById) {
            if (key !in matched) {
                deleteIds.add(row.id)
            }
        }

        return ReminderDiffPlan(toInsert, toUpdate, deleteIds)
    }
}
