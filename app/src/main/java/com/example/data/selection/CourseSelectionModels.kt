package com.example.data.selection

import com.example.data.local.CourseEntity
import com.example.util.ScheduleAndExportUtils

/**
 * Metadata for the active Zhengfang V-9.0 course selection round (`N253512`).
 */
data class SelectionRoundMeta(
    val xkxnm: String = "",
    val xkxqm: String = "",
    val yearLabel: String = "",
    val termLabel: String = "",
    val roundCode: String = "",
    val roundName: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val isSelectable: Boolean = false,
    val isInWindow: Boolean = false,
    val allowDrop: Boolean = false,
    val isForbidden: Boolean = false,
    val selectedCredits: String = "0",
    val maxCredits: String = "",
    val minCredits: String = "0",
    val selectedCount: Int = 0,
    val currentTabCode: String = "",
    val currentTabName: String = "",
    val currentXkkzId: String = "",
    val studentCampusId: String = "",
    val crossCampusPromptEnabled: Boolean = false,
    val defaultGradeFilterLabel: String = "",
    val hasMore: Boolean = false,
    val loadedPageEnd: Int = 0
) {
    val semesterDisplay: String
        get() = buildString {
            if (yearLabel.isNotBlank()) append(yearLabel).append("学年")
            if (termLabel.isNotBlank()) {
                if (isNotEmpty()) append(" ")
                append("第").append(termLabel).append("学期")
            }
            if (roundName.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append(roundName)
            }
        }

    val timeWindowCompact: String
        get() {
            if (startTime.isBlank() && endTime.isBlank()) return ""
            val s = startTime.removePrefix("20").take(14)
            val e = endTime.removePrefix("20").take(14)
            return "$s ~ $e"
        }
}

/**
 * Represents a course category tab (`#nav_tab li a` or synthesized single-tab `#firstKklxdm`).
 */
data class SelectionTabItem(
    val index: Int,
    val name: String,
    val kklxdm: String,
    val xkkzId: String,
    val njdmId: String,
    val zyhId: String,
    val xkkzXh: String,
    val isActive: Boolean
)

/**
 * Lightweight teaching class skeleton returned by `zzxkyzb_cxZzxkYzbPartDisplay.html`.
 */
data class SelectionClassSkeleton(
    val jxbId: String,
    val jxbmc: String,
    val jxbzls: Int = 1,
    val selectedCount: Int = 0,
    val kklxdm: String = "",
    val jxbzb: String = ""
)

/**
 * Full teaching class details merged from `PartDisplay` + `zzxkyzbjk_cxJxbWithKchZzxkYzb.html`.
 */
data class SelectionTeachingClass(
    val jxbId: String,
    val doJxbId: String,
    val kchId: String,
    val kch: String,
    val courseName: String,
    val jxbmc: String,
    val jxbzls: Int = 1,
    val teacherNames: String = "待定",
    val teacherTitles: String = "",
    val scheduleTime: String = "",
    val location: String = "",
    val credit: String = "",
    val selectedCount: Int = 0,
    val capacity: Int = 0,
    val remark: String = "",
    val teachingMode: String = "",
    val courseCategory: String = "",
    val courseNature: String = "",
    val courseBelong: String = "",
    val department: String = "",
    val campusName: String = "",
    val campusId: String = "",
    val classComposition: String = "",
    val cxbj: String = "0",
    val xxkbj: String = "0",
    val kklxdm: String = "",
    val isSelected: Boolean = false,
    val canDrop: Boolean = false,
    val isCrossCampus: Boolean = false
) {
    val remainingSeats: Int
        get() = if (capacity > 0) (capacity - selectedCount).coerceAtLeast(0) else 0

    val isFull: Boolean
        get() = capacity > 0 && selectedCount >= capacity

    val capacityText: String
        get() = if (capacity > 0) "$selectedCount/$capacity" else "$selectedCount/-"

    val canSelectDirectly: Boolean
        get() = !isSelected && !isFull && doJxbId.isNotBlank()

    val requiresSubClassDialog: Boolean
        get() = jxbzls > 1
}

/**
 * Course group (accordion card) keyed by `kch_id`.
 */
data class SelectionCourseGroup(
    val kchId: String,
    val kch: String,
    val name: String,
    val credit: String,
    val kklxdm: String = "",
    val cxbj: String = "0",
    val fxbj: String = "0",
    val xxkbj: String = "0",
    val isRecommended: Boolean = false,
    val isSelected: Boolean = false,
    val skeletonClasses: List<SelectionClassSkeleton> = emptyList(),
    val detailsLoaded: Boolean = false,
    val isLoadingDetails: Boolean = false,
    val classes: List<SelectionTeachingClass> = emptyList()
) {
    val isRetake: Boolean get() = cxbj == "1"
    val hasPrerequisite: Boolean get() = xxkbj == "1"
    val classCount: Int get() = if (classes.isNotEmpty()) classes.size else skeletonClasses.size
}

/**
 * Chosen course row from `zzxkyzb_cxZzxkYzbChoosedDisplay.html`.
 */
data class ChosenCourseItem(
    val kchId: String,
    val tKchId: String,
    val kch: String,
    val name: String,
    val credit: String,
    val jxbId: String,
    val doJxbId: String,
    val jxbmc: String,
    val jxbzls: Int = 1,
    val teacherNames: String = "待定",
    val teacherTitles: String = "",
    val scheduleTime: String = "",
    val location: String = "",
    val isConfirmedSelected: Boolean = true,
    val isSelfSelected: Boolean = true,
    val canDrop: Boolean = false,
    val xkkzId: String = "",
    val kklxdm: String = "",
    val cxbj: String = "0",
    val selectedCount: Int = 0
)

/**
 * Pending confirmation prompt (cross-campus or server-reported conflict) before submitting selection.
 */
data class PendingSelectionConfirm(
    val teachingClass: SelectionTeachingClass,
    val title: String,
    val message: String,
    val skipConflictCheck: Boolean
)

/**
 * Parsed outcome of Zhengfang `zzxkyzbjk_xkBcZyZzxkYzb.html`.
 */
data class ZhengfangSelectOutcome(
    val isSuccess: Boolean,
    val isFull: Boolean = false,
    val isTimeConflict: Boolean = false,
    val message: String,
    val updatedSelectedCount: Int? = null
)

/**
 * Pure-Kotlin parsing & matching helpers for Zhengfang V-9.0 course selection protocol.
 * Avoids Android/org.json dependencies so unit tests run cleanly on pure JVM.
 */
object CourseSelectionParser {

    /**
     * Parses Zhengfang `jsxx` format: `"jgh1/张三/教授;jgh2/李四/讲师"`.
     * Returns `(teacherNames, teacherTitles)`.
     */
    fun parseJsxx(raw: String?): Pair<String, String> {
        if (raw.isNullOrBlank()) return "待定" to ""
        val names = mutableListOf<String>()
        val titles = mutableListOf<String>()
        raw.split(";").forEach { entry ->
            val trimmed = entry.trim()
            if (trimmed.isEmpty()) return@forEach
            val parts = trimmed.split("/")
            val name = parts.getOrNull(1)?.trim().orEmpty()
            val title = parts.getOrNull(2)?.trim().orEmpty()
            if (name.isNotEmpty() && name != "--") {
                names.add(name)
            } else if (parts.size == 1 && parts[0].isNotBlank() && parts[0] != "--") {
                names.add(parts[0].trim())
            }
            if (title.isNotEmpty() && title != "--") {
                titles.add(title)
            }
        }
        val cleanNames = if (names.isEmpty()) "待定" else names.distinct().joinToString("、")
        val cleanTitles = titles.distinct().joinToString("、")
        return cleanNames to cleanTitles
    }

    /**
     * Cleans Zhengfang HTML fragments in `sksj` / `jxdd` (e.g. `"星期一第1-2节{1-16周}<br/>星期三第3-4节{1-16周}"`).
     */
    fun cleanHtmlText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), " · ")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("\\s+"), " ")
            .replace(Regex("(\\s*·\\s*)+"), " · ")
            .trim(' ', '·')
    }

    /**
     * Parses `zzxkyzbjk_xkBcZyZzxkYzb.html` JSON `{ flag, msg }` response.
     */
    fun parseSelectResponse(flag: String?, msg: String?): ZhengfangSelectOutcome {
        val f = flag?.trim().orEmpty()
        val m = msg?.trim().orEmpty()
        return when (f) {
            "1" -> ZhengfangSelectOutcome(
                isSuccess = true,
                message = "选课成功"
            )
            "3" -> ZhengfangSelectOutcome(
                isSuccess = true,
                message = "选课成功（免费学分已达上限）"
            )
            "6" -> ZhengfangSelectOutcome(
                isSuccess = true,
                message = "该教学班已选中"
            )
            "-1" -> {
                val parts = m.split(",")
                val updatedCount = parts.getOrNull(2)?.trim()?.toIntOrNull()
                ZhengfangSelectOutcome(
                    isSuccess = false,
                    isFull = true,
                    message = if (updatedCount != null) {
                        "该教学班已无余量（当前已选 ${updatedCount} 人）"
                    } else {
                        "该教学班已无余量，不可选"
                    },
                    updatedSelectedCount = updatedCount
                )
            }
            "2" -> ZhengfangSelectOutcome(
                isSuccess = false,
                isTimeConflict = true,
                message = m.ifBlank { "上课时间与已选课程冲突" }
            )
            else -> ZhengfangSelectOutcome(
                isSuccess = false,
                message = m.ifBlank { "选课未通过（教务返回状态：$f）" }
            )
        }
    }

    /**
     * Parses `zzxkyzb_tuikBcZzxkYzb.html` raw response (`"1"`, `"2"`, `"3"`, `"4"`, `"5"`, or text).
     */
    fun parseDropResponse(raw: String?): Pair<Boolean, String> {
        val cleaned = raw?.trim()?.trim('"')?.trim().orEmpty()
        return when (cleaned) {
            "1" -> true to "退选成功"
            "2" -> false to "退课失败：教务服务器繁忙，请稍后重试"
            "3" -> false to "退课失败：教务返回未知异常"
            "4" -> false to "校验失效(JS-8)，请刷新选课页后重试"
            "5" -> false to "会话超时(JS-13)，请刷新选课页后重试"
            "" -> false to "退课未收到教务响应"
            else -> false to cleaned
        }
    }

    /**
     * Parses Zhengfang `onclick="queryCourse(this,'01','XKKZ','2024','ZYH','XH')"` arguments.
     */
    fun parseQueryCourseOnclick(onclick: String?): List<String> {
        if (onclick.isNullOrBlank()) return emptyList()
        val match = Regex("queryCourse\\s*\\(([^)]+)\\)").find(onclick) ?: return emptyList()
        val rawArgs = match.groupValues[1]
        return Regex("'([^']*)'|\"([^\"]*)\"")
            .findAll(rawArgs)
            .map { it.groupValues[1].ifEmpty { it.groupValues[2] } }
            .toList()
    }

    /**
     * Checks whether a teaching class schedule string conflicts with [currentCourses],
     * considering day-of-week, section overlap, and week-range intersection when available.
     * Returns list of conflicting course names (empty if no conflict).
     */
    fun findScheduleConflicts(
        timeInfo: String,
        currentCourses: List<CourseEntity>
    ): List<String> {
        if (timeInfo.isBlank() || currentCourses.isEmpty()) return emptyList()
        val dayMap = mapOf(
            "一" to 1, "二" to 2, "三" to 3, "四" to 4,
            "五" to 5, "六" to 6, "日" to 7, "天" to 7
        )
        val regex = Regex("星期([一二三四五六日天])\\s*第(\\d+)(?:-(\\d+))?节(?:\\{([^}]+)\\})?")
        val matches = regex.findAll(timeInfo).toList()
        if (matches.isEmpty()) return emptyList()

        val conflicts = linkedSetOf<String>()
        for (m in matches) {
            val day = dayMap[m.groupValues[1]] ?: continue
            val s1 = m.groupValues[2].toIntOrNull() ?: continue
            val s2 = m.groupValues[3].toIntOrNull() ?: s1
            val slotSet = (s1..s2).toSet()
            val rawWeeks = m.groupValues.getOrNull(4)?.trim().orEmpty()
            val candidateWeeks = if (rawWeeks.isNotEmpty()) {
                ScheduleAndExportUtils.parseZcd(rawWeeks).toSet()
            } else {
                emptySet()
            }

            for (course in currentCourses) {
                if (course.isPracticeCourse || course.day != day) continue
                if (course.sections.none { it in slotSet }) continue
                val weeksOverlap = if (candidateWeeks.isEmpty() || course.weeks.isEmpty()) {
                    true
                } else {
                    course.weeks.any { it in candidateWeeks }
                }
                if (weeksOverlap) {
                    conflicts.add(course.cleanName.ifBlank { course.name })
                }
            }
        }
        return conflicts.toList()
    }

    /**
     * Matches a candidate teaching class against a grab target's code/keyword and optional filters.
     */
    fun matchesGrabTarget(
        kch: String,
        courseName: String,
        jxbmc: String,
        teacherNames: String,
        scheduleTime: String,
        targetCode: String,
        teacherFilters: List<String>,
        timeFilters: List<String>
    ): Boolean {
        val codeLower = targetCode.trim().lowercase()
        if (codeLower.isEmpty()) return false
        val identityHay = "$kch $courseName $jxbmc".lowercase()
        if (!identityHay.contains(codeLower)) return false

        val teacherLower = teacherNames.lowercase()
        if (teacherFilters.any { f -> f.isNotBlank() && !teacherLower.contains(f.trim().lowercase()) }) {
            return false
        }

        val timeLower = scheduleTime.lowercase()
        if (timeFilters.any { f -> f.isNotBlank() && !timeLower.contains(f.trim().lowercase()) }) {
            return false
        }
        return true
    }
}
