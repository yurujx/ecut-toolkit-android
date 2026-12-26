package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "courses")
data class CourseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val year: Int,
    val term: Int, // 1 = 上学期(秋), 2 = 下学期(春)
    val name: String,
    val teacher: String,
    val position: String,
    val day: Int?, // 1..7 (周一..周日), null for practice courses (实践课程)
    val sectionsCsv: String, // e.g., "1,2" or "" for practice courses
    val weeksCsv: String, // e.g., "1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16"
    val weekType: String, // "all", "odd", "even"
    val originalWeeks: String, // e.g., "1-16周"
    val isManual: Boolean = false, // true for manually added/imported courses (preserved across re-sync)
    val syncId: String = java.util.UUID.randomUUID().toString().lowercase(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val deletedAtMillis: Long? = null,
    val updatedByDeviceId: String = ""
) {
    val sections: List<Int>
        get() = if (sectionsCsv.isBlank()) emptyList()
        else sectionsCsv.split(",").mapNotNull { it.trim().toIntOrNull() }.sorted()

    val weeks: List<Int>
        get() = if (weeksCsv.isBlank()) emptyList()
        else weeksCsv.split(",").mapNotNull { it.trim().toIntOrNull() }.sorted()

    val isPracticeCourse: Boolean
        get() = day == null || sections.isEmpty()

    val cleanName: String
        get() = name.replace(Regex("[★○●◇◆]"), "").trim()
}

@Entity(tableName = "course_reminders")
data class CourseReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseName: String = "", // empty = general reminder
    val title: String, // e.g., "高数第3章作业提交"
    val note: String = "",
    val triggerAtMillis: Long,
    val leadMinutes: Int = 0,
    val isDone: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val syncId: String = java.util.UUID.randomUUID().toString().lowercase(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val deletedAtMillis: Long? = null,
    val updatedByDeviceId: String = ""
)

data class PendingScheduleImport(
    val sourceName: String,
    val isIcs: Boolean,
    val rawText: String,
    val detectedYear: Int?,
    val detectedTerm: Int?,
    val targetYear: Int,
    val targetTerm: Int,
    val courses: List<CourseEntity>,
    val replaceExisting: Boolean = false
)

enum class GradeNatureCategory(val shortLabel: String, val fullLabel: String) {
    REQUIRED("必", "必修"),
    LIMITED("限", "限选"),
    ELECTIVE("任", "任选"),
    PUBLIC("公", "公选")
}

@Entity(tableName = "grades")
data class GradeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val semKey: String, // e.g., "2025|3" or "2025|12"
    val semLabel: String, // e.g., "2025-2026 第1学期"
    val semSort: Int, // e.g., 202503
    val name: String,
    val pyInitials: String, // e.g., "gdsx"
    val nature: String, // e.g., "必修课", "限选课", "任选课", "公共选修课"
    val credit: Double,
    val score: String,
    val scoreNum: Double,
    val point: Double,
    val creditPoint: Double,
    val kch: String, // 课程号
    val khfs: String // 考核方式
) {
    val isElective: Boolean
        get() = nature.contains("选")

    val isFail: Boolean
        get() = point < 1.0

    val natureCategory: GradeNatureCategory
        get() = when {
            nature.contains("公") || nature.contains("通识选") || nature.contains("校选") || nature.contains("素质选") ->
                GradeNatureCategory.PUBLIC
            nature.contains("限") -> GradeNatureCategory.LIMITED
            nature.contains("任") -> GradeNatureCategory.ELECTIVE
            nature.contains("必") -> GradeNatureCategory.REQUIRED
            else -> GradeNatureCategory.REQUIRED
        }
}

@Entity(tableName = "grab_targets")
data class GrabTargetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String, // 课程代码或名称
    val priority: Int = 1,
    val replaceCode: String = "",
    val timeFilterCsv: String = "",
    val teacherFilterCsv: String = "",
    val status: String = "PENDING" // PENDING, SELECTED, CONFLICT, FAILED
) {
    val timeFilters: List<String>
        get() = timeFilterCsv.split(Regex("[，,;；]+")).map { it.trim() }.filter { it.isNotEmpty() }

    val teacherFilters: List<String>
        get() = teacherFilterCsv.split(Regex("[，,;；]+")).map { it.trim() }.filter { it.isNotEmpty() }
}

data class SemesterConfig(
    val year: Int,
    val term: Int,
    val firstMonday: String, // YYYY-MM-DD
    val totalWeeks: Int = 18,
    val includeBanner: Boolean = true,
    val includePrac: Boolean = true
)

enum class NetworkDetectMode(val label: String, val shortLabel: String) {
    AUTO("自动识别 (探测 172 内网)", "自动"),
    MANUAL_CAMPUS("强制校内直连", "校内"),
    MANUAL_VPN("强制校外 VPN", "VPN")
}

enum class NetworkRoute(
    val label: String,
    val shortLabel: String,
    val portalUrl: String,
    val ehallOrigin: String,
    val jwglxtBaseUrl: String
) {
    CAMPUS_EHALL(
        label = "校内网直连 (ehall)",
        shortLabel = "校内",
        portalUrl = "https://ehall.ecut.edu.cn/new/index.html",
        ehallOrigin = "https://ehall.ecut.edu.cn",
        jwglxtBaseUrl = "http://172.20.130.13/jwglxt"
    ),
    ATRUST_WEBVPN(
        label = "校外 aTrust WebVPN",
        shortLabel = "VPN",
        portalUrl = "https://atrust1.ecut.edu.cn/portal/#/app_center",
        ehallOrigin = "https://ehall-ecut-edu-cn-s.atrust.ecut.edu.cn",
        jwglxtBaseUrl = "https://172-20-130-13.atrust.ecut.edu.cn/jwglxt"
    )
}

enum class SessionState(val label: String, val shortLabel: String) {
    NOT_LOGGED_IN("未登录教务", "未登录"),
    PORTAL_LOGGED_IN("已登门户 · 待进教务", "已登大厅"),
    LIVE_JWGLXT("已连接正方教务", "已连教务"),
    SYNCING("正在同步教务数据…", "同步中")
}

enum class LogLevel { INFO, SUCCESS, WARNING, ERROR }

data class TerminalLog(
    val id: Long = System.nanoTime(),
    val time: String,
    val message: String,
    val level: LogLevel = LogLevel.INFO,
    val courseCode: String? = null
)

data class SelectableTabItem(
    val index: Int,
    val name: String,
    val isActive: Boolean
)

data class SelectableCourseItem(
    val id: String,
    val kch: String,
    val name: String,
    val teacher: String,
    val credit: String,
    val timeInfo: String,
    val location: String,
    val capacityText: String,
    val isSelected: Boolean,
    val isFull: Boolean,
    val canSelect: Boolean
)

data class PingjiaoCourseItem(
    val id: String,
    val courseName: String,
    val teacherName: String,
    val courseCategory: String,
    val status: String, // "未评", "未提交", "已保存", "已评", "已提交"
    val questionCount: Int = 0,
    val filledMode: String? = null,
    val comment: String = "",
    val jxbId: String = "",
    val kchId: String = "",
    val jghId: String = "",
    val xsdm: String = "",
    val pjmbmcbId: String = "",
    val tjzt: String = "0",
    val sfcjlrjs: String = "1"
) {
    val isSubmitted: Boolean
        get() = tjzt == "1" || status.contains("已提交")

    val isSaved: Boolean
        get() = !isSubmitted && (status.contains("保存") || status.contains("未提交") || status.contains("已评"))

    val isPending: Boolean
        get() = !isSubmitted
}

data class GradeStats(
    val count: Int,
    val totalCredit: Double,
    val totalCreditPoint: Double,
    val avgPoint: String,
    val gpa: String,
    val gpaNumeric: Float,
    val arithAvg: String,
    val weightedAvg: String,
    val failCount: Int
)

data class SemesterOption(
    val key: String,
    val label: String,
    val sort: Int
)

enum class GradeSortKey(val label: String) {
    NAME("课程与性质"),
    CREDIT("学分"),
    SCORE("成绩"),
    POINT("绩点"),
    CREDIT_POINT("学分绩点")
}

// --- Academic Progress (正方学业情况查询 N105515) ---

enum class PlanCourseStatus(val label: String) {
    PASSED("已修"),
    IN_PROGRESS("在读"),
    UNTAKEN("未修"),
    FAILED("未过"),
    REPLACED("替代")
}

data class PlanCourseItem(
    val courseCode: String,
    val courseName: String,
    val credit: Double,
    val nature: String,
    val status: PlanCourseStatus,
    val score: String,
    val gradePoint: String,
    val termLabel: String
)

data class CreditRequirementNode(
    val id: String,
    val parentId: String,
    val title: String,
    val requiredCredits: Double,
    val earnedCredits: Double,
    val passed: Boolean,
    val depth: Int,
    val courses: List<PlanCourseItem>
) {
    val progressFraction: Float
        get() = if (requiredCredits <= 0.0) {
            if (passed || earnedCredits > 0.0) 1f else 0f
        } else {
            (earnedCredits / requiredCredits).toFloat().coerceIn(0f, 1f)
        }
}

data class AcademicProgressSnapshot(
    val officialGpa: String,
    val summaryText: String,
    val plannedTotal: Int,
    val plannedPassed: Int,
    val plannedFailed: Int,
    val plannedUntaken: Int,
    val plannedInProgress: Int,
    val extraPassed: Int,
    val extraInProgress: Int,
    val totalRequiredCredits: Double,
    val totalEarnedCredits: Double,
    val updatedAtMillis: Long,
    val nodes: List<CreditRequirementNode>
)

// --- Empty Classroom Finder (正方空闲教室查询 N2155) ---

data class EmptyRoomOption(
    val value: String,
    val label: String
)

data class EmptyRoomMeta(
    val xnm: String,
    val xqm: String,
    val semesterLabel: String,
    val campuses: List<EmptyRoomOption>,
    val buildings: List<EmptyRoomOption>,
    val categories: List<EmptyRoomOption>,
    val defaultCampusId: String
)

data class EmptyClassroomItem(
    val name: String,
    val code: String,
    val building: String,
    val campus: String,
    val category: String,
    val seats: Int,
    val examSeats: Int,
    val floor: String,
    val department: String
)

// --- Official Transcript PDF (正方成绩总表打印 N558020) ---

sealed class TranscriptPdfState {
    data object Idle : TranscriptPdfState()
    data class Loading(val formatLabel: String) : TranscriptPdfState()
    data class Ready(val filePath: String, val fileName: String, val isA3: Boolean) : TranscriptPdfState()
    data class Error(val message: String) : TranscriptPdfState()
}

