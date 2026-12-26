package com.example

import com.example.data.local.CourseEntity
import com.example.data.local.GradeEntity
import com.example.data.local.PingjiaoFillPreset
import com.example.data.local.PingjiaoFormDetail
import com.example.data.local.PingjiaoFormOption
import com.example.data.local.PingjiaoProtocolParser
import com.example.data.local.PingjiaoQuestion
import com.example.data.sync.CourseDedupeUtils
import com.example.data.sync.SyncCourseDTO
import com.example.data.sync.SyncEduSnapshotPayload
import com.example.data.sync.SyncGradeDTO
import com.example.data.sync.SyncMerger
import com.example.data.sync.SyncPairingUri
import com.example.ui.theme.normalizeCourseNameForMatch
import com.example.webview.LoginUrlHelper
import com.example.webview.PingjiaoJsScripts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossPlatformAlignmentTest {

    // -------------------------------------------------------------------------
    // P0-1: Course Normalization, Quality Score, Manual & Official Dedupe
    // -------------------------------------------------------------------------

    @Test
    fun normalizeCourseNameForMatch_matchesIosRulesCharacterForCharacter() {
        assertEquals("高等数学a", normalizeCourseNameForMatch("★高等数学（A班）[必修] A "))
        assertEquals("大学物理实验", normalizeCourseNameForMatch("●大学物理·实验【线上】 - "))
        assertEquals("软件工程导论", normalizeCourseNameForMatch("软件工程、导论(双语)"))
        assertEquals("webgis开发", normalizeCourseNameForMatch("Web/GIS—开发（2026）"))
        // Unicode NFC equivalence: NFD "e\u0301" vs NFC "\u00e9"
        assertEquals(
            normalizeCourseNameForMatch("Cafe\u0301 课程"),
            normalizeCourseNameForMatch("Caf\u00e9课程")
        )
    }

    @Test
    fun sortedCsvInts_andSlotKey_canonicalizeUnorderedLists() {
        assertEquals("1,2,3,17", CourseDedupeUtils.sortedCsvInts("17, 2, 1, 2, 3"))
        val k1 = CourseDedupeUtils.courseSlotKey(2025, 2, "★核工概论（实验）", 3, "4,3", "17,17")
        val k2 = CourseDedupeUtils.courseSlotKey(2025, 2, "核工概论", 3, "3,4", "17")
        assertEquals(k1, k2)
        assertEquals("2025|2|核工概论|3|3,4|17", k1)
    }

    @Test
    fun manualCoursesMerge_dedupesSameSlotAndTurnsLosersIntoTombstones() {
        // 3 active manual courses in the same slot with different syncIds
        val dirtyRoomCourse = SyncCourseDTO(
            syncId = "aaaa-dirty-room",
            year = 2025,
            term = 2,
            name = "核工实验",
            teacher = "官云兰",
            position = "核工楼410 官云兰",
            day = 2,
            sectionsCsv = "3,4",
            weeksCsv = "17",
            weekType = "all",
            originalWeeks = "17-17周",
            isManual = true,
            updatedAtMillis = 5000L,
            deletedAtMillis = null,
            updatedByDeviceId = "ios-dev"
        )
        val unknownRoomCourse = dirtyRoomCourse.copy(
            syncId = "bbbb-unknown-room",
            position = "未指定地点",
            originalWeeks = "17-17周",
            updatedAtMillis = 6000L,
            updatedByDeviceId = "android-dev"
        )
        val cleanCourse = dirtyRoomCourse.copy(
            syncId = "cccc-clean-winner",
            position = "核工楼410",
            originalWeeks = "17周",
            updatedAtMillis = 4000L,
            updatedByDeviceId = "ios-dev"
        )

        // Verify expected quality score ordering: clean (55) > dirtyRoom (27) > unknownRoom (7)
        assertEquals(55, CourseDedupeUtils.courseDedupeQualityScore("核工楼410", "官云兰", "17周"))
        assertEquals(27, CourseDedupeUtils.courseDedupeQualityScore("核工楼410 官云兰", "官云兰", "17-17周"))
        assertEquals(7, CourseDedupeUtils.courseDedupeQualityScore("未指定地点", "官云兰", "17-17周"))

        val merged = SyncMerger.mergeCourses(
            local = listOf(dirtyRoomCourse, unknownRoomCourse),
            remote = listOf(cleanCourse),
            tombstoneCutoffMillis = 0L
        )

        assertEquals(3, merged.size)
        val active = merged.filter { it.deletedAtMillis == null }
        val tombstones = merged.filter { it.deletedAtMillis != null }

        assertEquals(1, active.size)
        assertEquals("cccc-clean-winner", active[0].syncId)
        assertEquals("核工楼410", active[0].position)
        assertEquals("17周", active[0].originalWeeks)

        assertEquals(2, tombstones.size)
        val dirtyTombstone = tombstones.first { it.syncId == "aaaa-dirty-room" }
        assertEquals(5001L, dirtyTombstone.deletedAtMillis)
        assertEquals(5001L, dirtyTombstone.updatedAtMillis)

        val unknownTombstone = tombstones.first { it.syncId == "bbbb-unknown-room" }
        assertEquals(6001L, unknownTombstone.deletedAtMillis)
        assertEquals(6001L, unknownTombstone.updatedAtMillis)

        // Re-merging with peer holding old uncleaned loser MUST keep loser deleted (no resurrection)
        val remerged = SyncMerger.mergeCourses(
            local = merged,
            remote = listOf(dirtyRoomCourse, unknownRoomCourse),
            tombstoneCutoffMillis = 0L
        )
        assertEquals(1, remerged.count { it.deletedAtMillis == null })
        assertEquals("cccc-clean-winner", remerged.first { it.deletedAtMillis == null }.syncId)
    }

    @Test
    fun officialCoursesDedupe_prefersCleanIosFormatOverAndroidEnumeratedAndDropsLosersWithoutTombstones() {
        val iosPractice = SyncCourseDTO(
            syncId = "ios-practice-1",
            year = 2025,
            term = 2,
            name = "金工实习",
            teacher = "王老师",
            position = "实践环节",
            day = null,
            sectionsCsv = "",
            weeksCsv = "1,3,5,7,9,11,13,15",
            weekType = "odd",
            originalWeeks = "1-15周(单)",
            isManual = false,
            updatedAtMillis = 1000L,
            deletedAtMillis = null,
            updatedByDeviceId = "ios-dev"
        )
        val androidPractice = iosPractice.copy(
            syncId = "android-practice-1",
            position = "未指定地点",
            originalWeeks = "1周,3周,5周,7周,9周,11周,13周,15周",
            updatedAtMillis = 9000L,
            updatedByDeviceId = "android-dev"
        )

        // Verify score: iOS = 40+10(实践环节)+10(teacher)+5(weeks)+6((单)) = 71; Android = 0+10+5-4(>=4段) = 11
        assertEquals(71, CourseDedupeUtils.courseDedupeQualityScore("实践环节", "王老师", "1-15周(单)"))
        assertEquals(
            11,
            CourseDedupeUtils.courseDedupeQualityScore("未指定地点", "王老师", "1周,3周,5周,7周,9周,11周,13周,15周")
        )

        val deduped = SyncMerger.dedupeOfficialCourses(listOf(androidPractice, iosPractice))
        assertEquals(1, deduped.size)
        assertEquals("ios-practice-1", deduped[0].syncId)
        assertEquals("实践环节", deduped[0].position)
        assertEquals("1-15周(单)", deduped[0].originalWeeks)
        assertNull(deduped[0].deletedAtMillis)
    }

    @Test
    fun mergeEduSnapshots_replacesPerSemesterPreservesOtherSemestersAndGuardsEmptyGrades() {
        val sem1Course = SyncCourseDTO(
            syncId = "sem1-c1", year = 2025, term = 1, name = "离散数学",
            teacher = "赵老师", position = "教1-101", day = 1, sectionsCsv = "1,2",
            weeksCsv = "1,2,3", weekType = "all", originalWeeks = "1-3周",
            isManual = false, updatedAtMillis = 1000L, deletedAtMillis = null, updatedByDeviceId = "dev-a"
        )
        val sem2Ios = SyncCourseDTO(
            syncId = "sem2-ios", year = 2025, term = 2, name = "编译原理",
            teacher = "钱老师", position = "实践环节", day = 4, sectionsCsv = "5,6",
            weeksCsv = "1,3,5,7,9", weekType = "odd", originalWeeks = "1-9周(单)",
            isManual = false, updatedAtMillis = 2000L, deletedAtMillis = null, updatedByDeviceId = "dev-b"
        )
        val sem2Dup = sem2Ios.copy(
            syncId = "sem2-dup", position = "未指定地点",
            originalWeeks = "1周,3周,5周,7周,9周"
        )
        val existingGrade = SyncGradeDTO(
            semKey = "2025|3", semLabel = "2025-2026-1", semSort = 20251,
            name = "离散数学", pyInitials = "lssx", nature = "必修",
            credit = 3.5, score = "92", scoreNum = 92.0, point = 4.2,
            creditPoint = 14.7, kch = "CS201", khfs = "考试"
        )

        val localSnap = SyncEduSnapshotPayload(
            updatedAtMillis = 1000L,
            updatedByDeviceId = "dev-a",
            courses = listOf(sem1Course),
            grades = listOf(existingGrade)
        )
        // Remote is newer, updates 2025 term 2 (with duplicate) and has empty grades
        val remoteSnap = SyncEduSnapshotPayload(
            updatedAtMillis = 3000L,
            updatedByDeviceId = "dev-b",
            courses = listOf(sem2Ios, sem2Dup),
            grades = emptyList()
        )

        val merged = SyncMerger.mergeEduSnapshots(localSnap, remoteSnap)
        // Keeps 2025 term 1 from local + deduped 2025 term 2 from remote
        assertEquals(2, merged.courses.size)
        assertTrue(merged.courses.any { it.syncId == "sem1-c1" })
        assertTrue(merged.courses.any { it.syncId == "sem2-ios" })
        // Empty-grades guard preserves local grades
        assertEquals(1, merged.grades.size)
        assertEquals("离散数学", merged.grades[0].name)
    }

    @Test
    fun incrementalDiff_preservesSyncIdAndTimestampWhenUnchanged() {
        val existing = listOf(
            CourseEntity(
                id = 42L,
                year = 2025,
                term = 2,
                name = "操作系统",
                teacher = "周老师",
                position = "软件楼201",
                day = 3,
                sectionsCsv = "1,2",
                weeksCsv = "1,2,3,4",
                weekType = "all",
                originalWeeks = "1-4周",
                isManual = false,
                syncId = "stable-sync-id-42",
                updatedAtMillis = 123456L,
                deletedAtMillis = null,
                updatedByDeviceId = "dev-a"
            )
        )
        // Identical content with fresh random syncId & newer clock
        val incomingSame = listOf(
            existing[0].copy(
                id = 0L,
                syncId = "brand-new-random-uuid",
                updatedAtMillis = 999999L,
                updatedByDeviceId = "dev-b"
            )
        )

        val noChangePlan = CourseDedupeUtils.computeOfficialCoursesDiff(
            existing = existing,
            incoming = incomingSame,
            nowMillis = 999999L,
            deviceId = "dev-b"
        )
        assertFalse(noChangePlan.hasChanges)
        assertTrue(noChangePlan.toInsert.isEmpty())
        assertTrue(noChangePlan.toUpdate.isEmpty())
        assertTrue(noChangePlan.toDeleteIds.isEmpty())

        // Changing classroom produces a single targeted UPDATE reusing Room id & syncId
        val incomingMoved = listOf(incomingSame[0].copy(position = "软件楼305"))
        val updatePlan = CourseDedupeUtils.computeOfficialCoursesDiff(
            existing = existing,
            incoming = incomingMoved,
            nowMillis = 999999L,
            deviceId = "dev-b"
        )
        assertTrue(updatePlan.hasChanges)
        assertTrue(updatePlan.toInsert.isEmpty())
        assertTrue(updatePlan.toDeleteIds.isEmpty())
        assertEquals(1, updatePlan.toUpdate.size)
        assertEquals(42L, updatePlan.toUpdate[0].id)
        assertEquals("stable-sync-id-42", updatePlan.toUpdate[0].syncId)
        assertEquals("软件楼305", updatePlan.toUpdate[0].position)

        // Grades diff on identical re-import -> no changes
        val g1 = GradeEntity(
            id = 7L, semKey = "2025|3", semLabel = "2025-2026-1", semSort = 20251,
            name = "操作系统", pyInitials = "czxt", nature = "必修",
            credit = 4.0, score = "88", scoreNum = 88.0, point = 3.8,
            creditPoint = 15.2, kch = "CS301", khfs = "考试"
        )
        val gradeNoChange = CourseDedupeUtils.computeGradesDiff(listOf(g1), listOf(g1.copy(id = 0L)))
        assertFalse(gradeNoChange.hasChanges)

        val gradeUpdated = CourseDedupeUtils.computeGradesDiff(
            listOf(g1),
            listOf(g1.copy(id = 0L, score = "95", scoreNum = 95.0, point = 4.5))
        )
        assertTrue(gradeUpdated.hasChanges)
        assertEquals(1, gradeUpdated.toUpdate.size)
        assertEquals(7L, gradeUpdated.toUpdate[0].id)
        assertEquals("95", gradeUpdated.toUpdate[0].score)
    }

    // -------------------------------------------------------------------------
    // P0-2: SyncPairingUri QR Code Interoperability
    // -------------------------------------------------------------------------

    @Test
    fun syncPairingUri_roundTripValidatesHttpsAndSupportsPlaintextSecretFallback() {
        val endpoint = "https://sync.course.ysqgd.top"
        val secret = "ecut-Ab34Ef-Gh56Jk-Mn78Pq-Rs90Tu"

        val encoded = SyncPairingUri.encode(endpoint, secret).getOrThrow()
        assertTrue(encoded.startsWith("ecutsync://pair?"))
        assertTrue(encoded.contains("endpoint="))
        assertTrue(encoded.contains("secret="))

        val decoded = SyncPairingUri.decode(encoded).getOrThrow()
        assertEquals(endpoint, decoded.endpoint)
        assertEquals(secret, decoded.secret)

        // Optional endpoint omitted
        val noEndpoint = SyncPairingUri.decode("ecutsync://pair?secret=$secret").getOrThrow()
        assertNull(noEndpoint.endpoint)
        assertEquals(secret, noEndpoint.secret)

        // Reject http:// endpoint in both encode & decode
        assertTrue(SyncPairingUri.encode("http://sync.course.ysqgd.top", secret).isFailure)
        assertTrue(
            SyncPairingUri.decode("ecutsync://pair?endpoint=http%3A%2F%2Fevil.example&secret=$secret").isFailure
        )
        assertTrue(
            SyncPairingUri.decode("ecutsync://pair?endpoint=javascript%3Aalert(1)&secret=$secret").isFailure
        )

        // Plaintext secret fallback (>= 12 chars, no whitespace)
        val rawFallback = SyncPairingUri.decode("  $secret  ").getOrThrow()
        assertNull(rawFallback.endpoint)
        assertEquals(secret, rawFallback.secret)

        // Reject short or whitespace-containing raw text
        assertTrue(SyncPairingUri.decode("short123").isFailure)
        assertTrue(SyncPairingUri.decode("ecut invalid secret with spaces").isFailure)
        assertTrue(SyncPairingUri.decode("").isFailure)
    }

    // -------------------------------------------------------------------------
    // P1-1: Login 401 Self-Heal, aTrust Non-Form Exclusion, Sanitized Trace
    // -------------------------------------------------------------------------

    @Test
    fun loginUrlHelper_rewrites401StripsJsessionIdAndSanitizesTrace() {
        val rawAppShow = "https://ehall.ecut.edu.cn/appShow;jsessionid=ABCDEF123?appId=5914320286327615"
        val healed = LoginUrlHelper.buildHttp401SelfHealUrl(
            failedUrl = rawAppShow,
            fallbackAppId = "5914320286327615",
            atrustEhallOrigin = "https://ehall.atrust.ecut.edu.cn"
        )
        assertNotNull(healed)
        assertFalse(healed!!.contains("jsessionid", ignoreCase = true))
        assertTrue(healed.startsWith("https://ehall.ecut.edu.cn/login?service="))
        assertTrue(healed.contains("appId%3D5914320286327615"))

        // aTrust fast-path 401/404 falls back to clean aTrust ehall /login?service=...
        val atrustFallback = LoginUrlHelper.buildHttp401SelfHealUrl(
            failedUrl = LoginUrlHelper.ATRUST_FAST_SSO_URL,
            fallbackAppId = "5914320286327615",
            atrustEhallOrigin = "https://ehall.atrust.ecut.edu.cn"
        )
        assertEquals(
            LoginUrlHelper.buildCleanEhallServiceLoginUrl("https://ehall.atrust.ecut.edu.cn", "5914320286327615"),
            atrustFallback
        )

        // Non-ECUT host is not rewritten
        assertNull(
            LoginUrlHelper.buildHttp401SelfHealUrl(
                failedUrl = "https://example.com/appShow?appId=1",
                fallbackAppId = "5914320286327615",
                atrustEhallOrigin = "https://ehall.atrust.ecut.edu.cn"
            )
        )

        // aTrust non-form auth endpoints must NOT be misclassified as interactive login pages
        assertFalse(LoginUrlHelper.isLoginPageUrl("https://atrust.ecut.edu.cn/passport/v1/public/casLogin?foo=1"))
        assertFalse(LoginUrlHelper.isLoginPageUrl("https://atrust.ecut.edu.cn/passport/v1/auth/cas?ticket=ST-1"))
        assertFalse(LoginUrlHelper.isLoginPageUrl("https://atrust.ecut.edu.cn/controller/v1/public/verify"))
        assertTrue(LoginUrlHelper.isLoginPageUrl("https://atrust.ecut.edu.cn/portal/#/login"))
        assertTrue(LoginUrlHelper.isLoginPageUrl("https://authserver.ecut.edu.cn/authserver/login"))

        // Sanitized trace keeps host+path only and strips secrets/tickets/jsessionid
        val sanitized = LoginUrlHelper.sanitizeHostAndPath(
            "https://ehall.ecut.edu.cn/login;jsessionid=SECRET?ticket=ST-999&password=abc"
        )
        assertEquals("ehall.ecut.edu.cn/login", sanitized)
        assertFalse(sanitized.contains("SECRET"))
        assertFalse(sanitized.contains("ST-999"))
        assertFalse(sanitized.contains("password"))
    }

    // -------------------------------------------------------------------------
    // P1-2: Teaching Evaluation Anti-Same-Score Preset & Score Calculation
    // -------------------------------------------------------------------------

    @Test
    fun pingjiaoProtocol_antiSameScoreDowngradesLowestWeightAndComputesWeightedScore() {
        assertEquals("N401605", PingjiaoJsScripts.GNMKDM)

        val opts = listOf(
            PingjiaoFormOption(value = "100", label = "优秀", score = 100.0),
            PingjiaoFormOption(value = "85", label = "良好", score = 85.0),
            PingjiaoFormOption(value = "75", label = "中等", score = 75.0)
        )
        val form = PingjiaoFormDetail(
            courseId = "JXB1_T1",
            courseName = "网络GIS原理与开发",
            teacherName = "李老师",
            isSubmitted = false,
            questions = listOf(
                PingjiaoQuestion(0, "教学态度", "一级指标1", "r0", weight = 0.30, options = opts),
                PingjiaoQuestion(1, "教学内容", "一级指标2", "r1", weight = 0.45, options = opts),
                PingjiaoQuestion(2, "教学方法", "一级指标3", "r2", weight = 0.10, options = opts),
                PingjiaoQuestion(3, "教学效果", "一级指标4", "r3", weight = 0.15, options = opts)
            )
        )

        val antiSame = PingjiaoProtocolParser.applyFillPreset(
            form = form,
            preset = PingjiaoFillPreset.ANTI_SAME_SCORE,
            praiseText = "老师授课认真负责！"
        )
        // Lowest weight is index 2 (weight = 0.10), so index 2 is downgraded to option 1 (85.0)
        assertEquals(0, antiSame.questions[0].selectedOptionIndex)
        assertEquals(0, antiSame.questions[1].selectedOptionIndex)
        assertEquals(1, antiSame.questions[2].selectedOptionIndex)
        assertEquals(0, antiSame.questions[3].selectedOptionIndex)
        assertTrue(antiSame.allQuestionsAnswered)
        assertEquals("老师授课认真负责！", antiSame.comment)
        // Expected weighted score: 100*0.30 + 100*0.45 + 85*0.10 + 100*0.15 = 98.5
        assertEquals(98.5, antiSame.estimatedScore!!, 0.001)

        val allExcellent = PingjiaoProtocolParser.applyFillPreset(
            form = form,
            preset = PingjiaoFillPreset.ALL_EXCELLENT,
            praiseText = "非常满意"
        )
        assertTrue(allExcellent.questions.all { it.selectedOptionIndex == 0 })
        assertEquals(100.0, allExcellent.estimatedScore!!, 0.001)
    }
}
