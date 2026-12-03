package com.example.util

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.local.CourseEntity
import com.example.data.local.GradeEntity
import java.io.File
import java.text.Collator
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

data class SectionTime(
    val section: Int,
    val startTime: String,
    val endTime: String
)

data class JsonScheduleImportResult(
    val courses: List<CourseEntity>,
    val detectedYear: Int?,
    val detectedTerm: Int?
)

object ScheduleAndExportUtils {

    val SECTIONS: List<SectionTime> = listOf(
        SectionTime(1, "08:00", "08:45"),
        SectionTime(2, "08:55", "09:40"),
        SectionTime(3, "10:00", "10:45"),
        SectionTime(4, "10:55", "11:40"),
        SectionTime(5, "14:00", "14:45"),
        SectionTime(6, "14:55", "15:40"),
        SectionTime(7, "16:00", "16:45"),
        SectionTime(8, "16:55", "17:40"),
        SectionTime(9, "19:00", "19:45"),
        SectionTime(10, "19:55", "20:40"),
        SectionTime(11, "21:00", "21:45"),
        SectionTime(12, "21:55", "22:40")
    )

    val SCORE_MAP: Map<String, Double> = mapOf(
        "优秀" to 95.0, "优" to 95.0,
        "良好" to 85.0, "良" to 85.0,
        "中等" to 75.0, "中" to 75.0,
        "及格" to 65.0,
        "合格" to 80.0, "通过" to 80.0,
        "不及格" to 50.0, "不合格" to 50.0, "不通过" to 50.0,
        "缓考" to 0.0, "缺考" to 0.0, "作弊" to 0.0
    )

    val PRAISE_POOL: List<String> = listOf(
        "老师授课认真负责，讲解清晰，重点突出，课堂氛围好，受益匪浅。",
        "教学内容充实，条理清楚，注重启发引导，对学生很有帮助。",
        "老师备课充分，讲课生动，耐心解答疑问，是一位很好的老师。",
        "课程安排合理，讲授深入浅出，能理论联系实际，收获很大。",
        "老师治学严谨，认真负责，课堂互动良好，教学效果显著。"
    )

    fun firstMonday(year: Int, term: Int): String {
        val targetYear = if (term == 1) year else year + 1
        val targetMonthZeroBased = if (term == 1) 8 else 2 // Sept (8) or March (2)
        val targetDay = if (term == 1) 7 else 1

        val cal = Calendar.getInstance()
        cal.set(targetYear, targetMonthZeroBased, targetDay, 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        // Sunday=1..Saturday=7 in Calendar; convert to JS getDay() 0..6
        val jsDay = cal.get(Calendar.DAY_OF_WEEK) - 1
        val offset = when {
            jsDay == 0 -> 1
            jsDay > 4 -> 8 - jsDay
            else -> 1 - jsDay
        }
        cal.add(Calendar.DAY_OF_MONTH, offset)
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun getCurrentAcademicSemester(now: Calendar = Calendar.getInstance()): Pair<Int, Int> {
        val y = now.get(Calendar.YEAR)
        val m = now.get(Calendar.MONTH) + 1
        return when {
            m >= 9 -> y to 1
            m == 1 -> (y - 1) to 1
            else -> (y - 1) to 2
        }
    }

    data class WeekStatus(
        val week: Int,
        val inRange: Boolean,
        val raw: Int
    )

    fun parseLocalDate(dateStr: String): Calendar {
        val parts = dateStr.split("-").mapNotNull { it.toIntOrNull() }
        val cal = Calendar.getInstance()
        if (parts.size == 3) {
            cal.set(parts[0], parts[1] - 1, parts[2], 0, 0, 0)
        }
        cal.set(Calendar.MILLISECOND, 0)
        return cal
    }

    fun getWeekStatus(
        firstMondayStr: String,
        totalWeeks: Int,
        now: Calendar = Calendar.getInstance()
    ): WeekStatus {
        if (firstMondayStr.isBlank()) return WeekStatus(1, false, 1)
        val start = parseLocalDate(firstMondayStr)
        val today = Calendar.getInstance().apply {
            set(
                now.get(Calendar.YEAR),
                now.get(Calendar.MONTH),
                now.get(Calendar.DAY_OF_MONTH),
                0, 0, 0
            )
            set(Calendar.MILLISECOND, 0)
        }
        val diffMillis = today.timeInMillis - start.timeInMillis
        val diffDays = Math.round(diffMillis / 86400000.0).toInt()
        val raw = Math.floor(diffDays / 7.0).toInt() + 1
        val maxW = totalWeeks.coerceAtLeast(1)
        val clamped = raw.coerceIn(1, maxW)
        return WeekStatus(week = clamped, inRange = raw in 1..maxW, raw = raw)
    }

    fun getWeekDayDates(firstMondayStr: String, week: Int): List<Pair<String, Boolean>> {
        val start = parseLocalDate(firstMondayStr)
        start.add(Calendar.DAY_OF_MONTH, (week - 1) * 7)
        val now = Calendar.getInstance()
        val todayKey = String.format(
            Locale.US,
            "%04d-%02d-%02d",
            now.get(Calendar.YEAR),
            now.get(Calendar.MONTH) + 1,
            now.get(Calendar.DAY_OF_MONTH)
        )
        val result = mutableListOf<Pair<String, Boolean>>()
        for (i in 0 until 7) {
            val d = (start.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, i) }
            val key = String.format(
                Locale.US,
                "%04d-%02d-%02d",
                d.get(Calendar.YEAR),
                d.get(Calendar.MONTH) + 1,
                d.get(Calendar.DAY_OF_MONTH)
            )
            val label = "${d.get(Calendar.MONTH) + 1}/${d.get(Calendar.DAY_OF_MONTH)}"
            result.add(label to (key == todayKey))
        }
        return result
    }

    fun parseZcd(zcdRaw: String): List<Int> {
        val raw = zcdRaw.trim()
        var weeks = mutableListOf<Int>()
        if (raw.matches(Regex("^[01]{12,}$"))) {
            raw.forEachIndexed { idx, ch ->
                if (ch == '1') weeks.add(idx + 1)
            }
        } else {
            val isOdd = Regex("[（(]单[）)]").containsMatchIn(raw)
            val isEven = Regex("[（(]双[）)]").containsMatchIn(raw)
            val cleaned = raw
                .replace("第", "")
                .replace(Regex("[（(]单[）)]"), "")
                .replace(Regex("[（(]双[）)]"), "")
                .replace("周", "")
                .replace("、", ",")
                .replace(Regex("[~～—–]"), "-")

            cleaned.split(",").forEach { part ->
                val w = part.trim()
                if (w.isNotEmpty()) {
                    if (w.contains("-")) {
                        val sp = w.split("-")
                        val a = sp.getOrNull(0)?.trim()?.toIntOrNull()
                        val b = sp.getOrNull(1)?.trim()?.toIntOrNull()
                        if (a != null && b != null && a <= b) {
                            for (i in a..b) weeks.add(i)
                        } else if (a != null) {
                            weeks.add(a)
                        }
                    } else {
                        w.toIntOrNull()?.let { weeks.add(it) }
                    }
                }
            }
            if (isOdd) weeks = weeks.filter { it % 2 == 1 }.toMutableList()
            if (isEven) weeks = weeks.filter { it % 2 == 0 }.toMutableList()
        }
        if (weeks.isEmpty()) {
            weeks = (1..18).toMutableList()
        }
        return weeks.distinct().sorted()
    }

    fun groupWeeks(weeks: List<Int>): List<List<Int>> {
        if (weeks.isEmpty()) return emptyList()
        val sorted = weeks.sorted()
        val groups = mutableListOf<List<Int>>()
        var cur = mutableListOf(sorted[0])
        for (i in 1 until sorted.size) {
            if (sorted[i] == sorted[i - 1] + 1) {
                cur.add(sorted[i])
            } else {
                groups.add(cur.toList())
                cur = mutableListOf(sorted[i])
            }
        }
        groups.add(cur.toList())
        return groups
    }

    fun formatWeeks(weeks: List<Int>): String {
        if (weeks.isEmpty()) return "1-18周"
        return groupWeeks(weeks).joinToString(",") { g ->
            if (g.size > 1) "${g.first()}-${g.last()}周" else "${g.first()}周"
        }
    }

    fun toPinyinInitials(str: String): String {
        if (str.isBlank()) return ""
        val pyMap = mapOf(
            '高' to "g", '等' to "d", '数' to "s", '学' to "x", '大' to "d", '物' to "w", '理' to "l",
            '英' to "y", '语' to "y", '体' to "t", '育' to "y", '计' to "j", '算' to "s", '机' to "j",
            '马' to "m", '克' to "k", '思' to "s", '修' to "x", '养' to "y", '法' to "f", '治' to "z",
            '纲' to "g", '要' to "y", '论' to "l", '形' to "x", '势' to "s", '政' to "z", '策' to "c",
            '创' to "c", '新' to "x", '业' to "y", '专' to "z", '设' to "s", '实' to "s", '验' to "y",
            '统' to "t", '程' to "c", '序' to "x", '软' to "r", '件' to "j", '网' to "w", '络' to "l",
            '线' to "x", '性' to "x", '代' to "d", '离' to "l", '散' to "s", '率' to "l", '概' to "g",
            '应' to "y", '用' to "y", '原' to "y", '组' to "z", '成' to "c", '作' to "z", '操' to "c",
            '文' to "w", '化' to "h", '国' to "g", '微' to "w", '积' to "j", '分' to "f", '工' to "g",
            '电' to "d", '子' to "z", '信' to "x", '息' to "x", '结' to "j", '构' to "g", '数' to "s",
            '据' to "j", '库' to "k", '算' to "s", '法' to "f", '人' to "r", '智' to "z", '能' to "n",
            '地' to "d", '球' to "q", '测' to "c", '绘' to "h", '化' to "h", '分' to "f", '析' to "x"
        )
        val letters = "abcdefghjklmnopqrstwxyz"
        val boundary = listOf(
            "啊", "芭", "擦", "搭", "蛾", "发", "噶", "哈", "击", "喀", "垃", "妈",
            "拿", "哦", "啪", "期", "然", "撒", "塌", "挖", "昔", "压", "匝"
        )
        val collator = Collator.getInstance(Locale.CHINA)
        val sb = StringBuilder()
        for (ch in str) {
            when {
                ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' -> sb.append(ch.lowercaseChar())
                pyMap.containsKey(ch) -> sb.append(pyMap[ch])
                ch.code in 0x4E00..0x9FA5 -> {
                    val s = ch.toString()
                    var found = ""
                    for (i in boundary.indices.reversed()) {
                        if (collator.compare(s, boundary[i]) >= 0) {
                            found = letters[i].toString()
                            break
                        }
                    }
                    sb.append(if (found.isNotEmpty()) found else s.lowercase())
                }
            }
        }
        return sb.toString()
    }

    fun matchGradeQuery(item: GradeEntity, rawQuery: String): Boolean {
        val query = rawQuery.trim().lowercase()
        if (query.isEmpty()) return true
        val nameLower = item.name.lowercase()
        if (nameLower.contains(query)) return true
        if (item.nature.lowercase().contains(query)) return true
        if (item.khfs.lowercase().contains(query)) return true
        if (item.kch.lowercase().contains(query)) return true
        if (item.pyInitials.lowercase().contains(query)) return true

        // Subsequence match on course name
        var i = 0
        var j = 0
        while (i < nameLower.length && j < query.length) {
            if (nameLower[i] == query[j]) j++
            i++
        }
        if (j == query.length) return true

        // Subsequence match on pinyin initials
        val py = item.pyInitials.lowercase()
        var pi = 0
        var pj = 0
        while (pi < py.length && pj < query.length) {
            if (py[pi] == query[pj]) pj++
            pi++
        }
        return pj == query.length
    }

    private val BEIJING_TZ: TimeZone = TimeZone.getTimeZone("Asia/Shanghai")

    private fun escapeIcs(text: String): String {
        return text
            .replace("\\", "\\\\")
            .replace("\r\n", "\\n")
            .replace("\n", "\\n")
            .replace(";", "\\;")
            .replace(",", "\\,")
    }

    private fun unescapeIcs(text: String): String {
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '\\' && i + 1 < text.length) {
                when (text[i + 1]) {
                    'n', 'N' -> { sb.append('\n'); i += 2 }
                    ',' -> { sb.append(','); i += 2 }
                    ';' -> { sb.append(';'); i += 2 }
                    '\\' -> { sb.append('\\'); i += 2 }
                    else -> { sb.append(ch); i++ }
                }
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString()
    }

    /**
     * Separates accidental trailing teacher names appended to ICS LOCATION strings
     * (e.g. legacy exports writing "3-101 张三" into LOCATION).
     */
    fun sanitizeLocationAndTeacher(
        rawLocation: String,
        descTeacher: String?,
        descRoom: String?
    ): Pair<String, String> {
        var room = (descRoom?.takeIf { it.isNotBlank() } ?: rawLocation).trim()
        var teacher = descTeacher?.trim().orEmpty()

        if (room.isNotBlank() && teacher.isNotBlank() && teacher != "未知教师") {
            val suffixes = listOf(" $teacher", " ${teacher}老师", "·$teacher", "/$teacher", "，$teacher", ",$teacher")
            for (suf in suffixes) {
                if (room.endsWith(suf) && room.length > suf.length) {
                    room = room.removeSuffix(suf).trim()
                    break
                }
            }
        } else if (room.isNotBlank() && teacher.isBlank()) {
            val m = Regex("^(.+?\\d+[A-Za-z0-9\\-]*)\\s+([\\u4e00-\\u9fa5]{2,4})$").find(room)
            if (m != null) {
                room = m.groupValues[1].trim()
                teacher = m.groupValues[2].trim()
            }
        }

        return (room.ifBlank { "未指定地点" }) to (teacher.ifBlank { "未知教师" })
    }

    fun buildIcsContent(
        courses: List<CourseEntity>,
        firstMondayStr: String,
        includeBanner: Boolean,
        includePrac: Boolean,
        totalWeeks: Int
    ): String {
        val startMonDate = parseLocalDateInTz(firstMondayStr, BEIJING_TZ)
        val dtFmt = SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.US).apply {
            timeZone = BEIJING_TZ
        }
        val utcFmt = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val dateOnlyFmt = SimpleDateFormat("yyyyMMdd", Locale.US).apply {
            timeZone = BEIJING_TZ
        }
        val nowStamp = utcFmt.format(Date())

        val lines = mutableListOf(
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            "PRODID:-//ECUT//课表导出//CN",
            "CALSCALE:GREGORIAN",
            "METHOD:PUBLISH",
            "X-WR-CALNAME:东华理工大学课表",
            "X-WR-TIMEZONE:Asia/Shanghai",
            "BEGIN:VTIMEZONE",
            "TZID:Asia/Shanghai",
            "X-LIC-LOCATION:Asia/Shanghai",
            "BEGIN:STANDARD",
            "TZOFFSETFROM:+0800",
            "TZOFFSETTO:+0800",
            "TZNAME:CST",
            "DTSTART:19700101T000000",
            "END:STANDARD",
            "END:VTIMEZONE"
        )

        if (includeBanner) {
            for (w in 1..totalWeeks) {
                val mon = (startMonDate.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, (w - 1) * 7) }
                val nextMon = (mon.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 7) }
                lines.addAll(
                    listOf(
                        "BEGIN:VEVENT",
                        "DTSTART;VALUE=DATE:${dateOnlyFmt.format(mon.time)}",
                        "DTEND;VALUE=DATE:${dateOnlyFmt.format(nextMon.time)}",
                        "DTSTAMP:$nowStamp",
                        "SUMMARY:第${w}周",
                        "UID:wb-$w-$firstMondayStr@ecut.edu.cn",
                        "TRANSP:TRANSPARENT",
                        "END:VEVENT"
                    )
                )
            }
        }

        val addedPracNames = mutableSetOf<String>()
        for (c in courses) {
            if (c.isPracticeCourse) {
                if (includePrac && c.weeks.isNotEmpty()) {
                    val cleanName = c.cleanName
                    if (addedPracNames.contains(cleanName)) continue
                    addedPracNames.add(cleanName)

                    for (g in groupWeeks(c.weeks)) {
                        val sDate = (startMonDate.clone() as Calendar).apply {
                            add(Calendar.DAY_OF_MONTH, (g.first() - 1) * 7)
                        }
                        val eDate = (startMonDate.clone() as Calendar).apply {
                            add(Calendar.DAY_OF_MONTH, (g.last() - 1) * 7 + 7)
                        }
                        val wkLabel = if (g.first() == g.last()) "${g.first()}" else "${g.first()}-${g.last()}"
                        val descRaw = "课程:${c.name}\n教师:${c.teacher}\n地点:${c.position}\n周次:第${wkLabel}周"
                        lines.addAll(
                            listOf(
                                "BEGIN:VEVENT",
                                "DTSTART;VALUE=DATE:${dateOnlyFmt.format(sDate.time)}",
                                "DTEND;VALUE=DATE:${dateOnlyFmt.format(eDate.time)}",
                                "DTSTAMP:$nowStamp",
                                "UID:prac-${UUID.randomUUID()}@ecut.edu.cn",
                                "SUMMARY:${escapeIcs("【实践】${c.name}")}",
                                "DESCRIPTION:${escapeIcs(descRaw)}",
                                "LOCATION:${escapeIcs(c.position.ifBlank { "未指定地点" })}",
                                "TRANSP:TRANSPARENT",
                                "STATUS:CONFIRMED",
                                "END:VEVENT"
                            )
                        )
                    }
                }
                continue
            }

            val sortedSec = c.sections
            val si = SECTIONS.find { it.section == sortedSec.firstOrNull() } ?: continue
            val ei = SECTIONS.find { it.section == sortedSec.lastOrNull() } ?: continue
            val dayOffset = (c.day ?: 1) - 1
            // RFC 5545 clean LOCATION: room only (never concatenate teacher name)
            val cleanRoom = c.position.trim().ifBlank { "未指定地点" }
            val baseDescRaw = "课程:${c.name}\n教师:${c.teacher}\n地点:$cleanRoom\n节次:第${sortedSec.first()}-${sortedSec.last()}节"

            if (c.weekType == "all") {
                for (g in groupWeeks(c.weeks)) {
                    val cd = (startMonDate.clone() as Calendar).apply {
                        add(Calendar.DAY_OF_MONTH, (g.first() - 1) * 7 + dayOffset)
                    }
                    val startDt = combineDateTime(cd, si.startTime)
                    val endDt = combineDateTime(cd, ei.endTime)
                    lines.add("BEGIN:VEVENT")
                    lines.add("DTSTART;TZID=Asia/Shanghai:${dtFmt.format(startDt.time)}")
                    lines.add("DTEND;TZID=Asia/Shanghai:${dtFmt.format(endDt.time)}")
                    lines.add("DTSTAMP:$nowStamp")
                    lines.add("UID:${UUID.randomUUID()}@ecut.edu.cn")
                    lines.add("SUMMARY:${escapeIcs(c.name)}")
                    lines.add("DESCRIPTION:${escapeIcs("$baseDescRaw\n周次:第${g.first()}-${g.last()}周")}")
                    lines.add("LOCATION:${escapeIcs(cleanRoom)}")
                    lines.add("STATUS:CONFIRMED")
                    if (g.size > 1) {
                        val lcd = (startMonDate.clone() as Calendar).apply {
                            add(Calendar.DAY_OF_MONTH, (g.last() - 1) * 7 + dayOffset)
                        }
                        val untilDt = combineDateTime(lcd, ei.endTime)
                        lines.add("RRULE:FREQ=WEEKLY;UNTIL=${utcFmt.format(untilDt.time)}")
                    }
                    lines.add("END:VEVENT")
                }
            } else {
                val label = if (c.weekType == "odd") "(单周)" else "(双周)"
                for (wn in c.weeks) {
                    val cd = (startMonDate.clone() as Calendar).apply {
                        add(Calendar.DAY_OF_MONTH, (wn - 1) * 7 + dayOffset)
                    }
                    val startDt = combineDateTime(cd, si.startTime)
                    val endDt = combineDateTime(cd, ei.endTime)
                    lines.addAll(
                        listOf(
                            "BEGIN:VEVENT",
                            "DTSTART;TZID=Asia/Shanghai:${dtFmt.format(startDt.time)}",
                            "DTEND;TZID=Asia/Shanghai:${dtFmt.format(endDt.time)}",
                            "DTSTAMP:$nowStamp",
                            "UID:${UUID.randomUUID()}@ecut.edu.cn",
                            "SUMMARY:${escapeIcs("${c.name}$label")}",
                            "DESCRIPTION:${escapeIcs("$baseDescRaw\n周次:第${wn}周$label")}",
                            "LOCATION:${escapeIcs(cleanRoom)}",
                            "STATUS:CONFIRMED",
                            "END:VEVENT"
                        )
                    )
                }
            }
        }
        lines.add("END:VCALENDAR")
        return lines.joinToString("\r\n")
    }

    private fun parseLocalDateInTz(dateStr: String, tz: TimeZone): Calendar {
        val parts = dateStr.split("-").mapNotNull { it.toIntOrNull() }
        val cal = Calendar.getInstance(tz)
        if (parts.size == 3) {
            cal.set(parts[0], parts[1] - 1, parts[2], 0, 0, 0)
        }
        cal.set(Calendar.MILLISECOND, 0)
        return cal
    }

    private fun combineDateTime(baseDate: Calendar, hhmm: String): Calendar {
        val sp = hhmm.split(":")
        val h = sp.getOrNull(0)?.toIntOrNull() ?: 8
        val m = sp.getOrNull(1)?.toIntOrNull() ?: 0
        return (baseDate.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, h)
            set(Calendar.MINUTE, m)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    /**
     * Generates an Excel-compatible Spreadsheet HTML (.xls) replicating the UserScript's exact
     * merged cells, borders, 6 time periods x 7 weekdays, and practice course row.
     */
    fun buildScheduleExcelContent(courses: List<CourseEntity>, year: Int, term: Int): String {
        val slots = listOf(
            "1-2" to "上午",
            "3-4" to "上午",
            "5-6" to "下午",
            "7-8" to "下午",
            "9-10" to "晚间",
            "11-12" to "晚间"
        )
        val grid = mutableMapOf<String, MutableMap<Int, MutableList<CourseEntity>>>()
        slots.forEach { (slotName, _) ->
            grid[slotName] = mutableMapOf()
            for (d in 1..7) grid[slotName]!![d] = mutableListOf()
        }
        val prac = mutableListOf<CourseEntity>()

        for (c in courses) {
            if (c.isPracticeCourse) {
                prac.add(c)
                continue
            }
            val day = c.day ?: continue
            val minS = c.sections.minOrNull() ?: 1
            val maxS = c.sections.maxOrNull() ?: 2
            val key = "$minS-$maxS"
            if (grid[key]?.get(day) != null) {
                grid[key]!![day]!!.add(c)
            } else {
                var placed = false
                for ((slotName, _) in slots) {
                    val sp = slotName.split("-").mapNotNull { it.toIntOrNull() }
                    if (sp.size == 2 && c.sections.any { it in sp[0]..sp[1] }) {
                        val tag = if (minS == maxS) " [第${minS}节]" else " [第${minS}-${maxS}节]"
                        grid[slotName]!![day]!!.add(c.copy(originalWeeks = "${c.originalWeeks}$tag"))
                        placed = true
                    }
                }
                if (!placed) prac.add(c)
            }
        }

        val title = "$year-${year + 1}-$term 课程表"
        val sb = StringBuilder()
        sb.append("""
            <html xmlns:o="urn:schemas-microsoft-com:office:office"
                  xmlns:x="urn:schemas-microsoft-com:office:excel"
                  xmlns="http://www.w3.org/TR/REC-html40">
            <head>
            <meta http-equiv="Content-Type" content="text/html; charset=UTF-8">
            <style>
                table { border-collapse: collapse; font-family: "宋体", SimSun, sans-serif; }
                th, td { border: 1px solid #333333; padding: 6px; text-align: center; vertical-align: middle; font-size: 10pt; }
                .title { font-size: 15pt; font-weight: bold; border: none; height: 42px; }
                .hdr { background-color: #F2F2F2; font-weight: bold; }
                .prd { background-color: #F9F9F9; font-weight: bold; width: 64px; }
                .cell { width: 150px; height: 85px; white-space: pre-wrap; }
            </style>
            </head>
            <body>
            <table>
                <tr><td colspan="9" class="title">${escapeHtml(title)}</td></tr>
                <tr>
                    <td colspan="2" class="hdr">节次信息</td>
                    <td class="hdr">一</td><td class="hdr">二</td><td class="hdr">三</td>
                    <td class="hdr">四</td><td class="hdr">五</td><td class="hdr">六</td><td class="hdr">日</td>
                </tr>
        """.trimIndent())

        slots.forEachIndexed { idx, (slotName, periodName) ->
            sb.append("<tr>")
            if (idx % 2 == 0) {
                sb.append("<td rowspan=\"2\" class=\"prd\">$periodName</td>")
            }
            sb.append("<td class=\"prd\">$slotName</td>")
            for (d in 1..7) {
                val list = grid[slotName]?.get(d).orEmpty()
                if (list.isEmpty()) {
                    sb.append("<td class=\"cell\"></td>")
                } else {
                    val grouped = list.groupBy { it.cleanName }
                    val blocks = grouped.map { (cleanName, entries) ->
                        if (entries.size == 1) {
                            val e = entries[0]
                            val loc = if (e.position.isNotBlank()) "  地点: ${e.position}" else ""
                            "$cleanName<br/>周数: ${e.originalWeeks}$loc<br/>教师: ${e.teacher}"
                        } else {
                            val teacherWeeks = entries.joinToString("；") {
                                "${it.originalWeeks}(${it.position}) 教师: ${it.teacher}"
                            }
                            "$cleanName<br/>周数: $teacherWeeks"
                        }
                    }
                    sb.append("<td class=\"cell\">${blocks.joinToString("<br/>------------<br/>")}</td>")
                }
            }
            sb.append("</tr>")
        }

        val uniquePrac = prac.distinctBy { it.cleanName }
        if (uniquePrac.isNotEmpty()) {
            val pracStr = uniquePrac.joinToString("<br/>") { c ->
                "${c.cleanName} · 教师: ${c.teacher} (${c.originalWeeks})"
            }
            sb.append("<tr><td class=\"hdr\">其他形式</td><td colspan=\"8\" style=\"text-align:left;\">$pracStr</td></tr>")
        }

        sb.append("</table></body></html>")
        return sb.toString()
    }

    fun buildGradesExcelContent(grades: List<GradeEntity>, semTitle: String): String {
        val sb = StringBuilder()
        sb.append("""
            <html xmlns:o="urn:schemas-microsoft-com:office:office"
                  xmlns:x="urn:schemas-microsoft-com:office:excel"
                  xmlns="http://www.w3.org/TR/REC-html40">
            <head>
            <meta http-equiv="Content-Type" content="text/html; charset=UTF-8">
            <style>
                table { border-collapse: collapse; font-family: "宋体", SimSun, sans-serif; }
                th, td { border: 1px solid #333333; padding: 6px 10px; font-size: 10pt; vertical-align: middle; }
                th { background-color: #F2F2F2; font-weight: bold; text-align: center; }
                td { text-align: center; }
                td.left { text-align: left; }
            </style>
            </head>
            <body>
            <table>
                <tr>
                    <th>学期</th><th>课程名称</th><th>课程性质</th><th>学分</th>
                    <th>成绩</th><th>绩点</th><th>学分绩点</th><th>课程代码</th><th>考核方式</th>
                </tr>
        """.trimIndent())

        for (g in grades) {
            sb.append("<tr>")
            sb.append("<td>${escapeHtml(g.semLabel)}</td>")
            sb.append("<td class=\"left\">${escapeHtml(g.name)}</td>")
            sb.append("<td>${escapeHtml(g.nature)}</td>")
            sb.append("<td>${g.credit}</td>")
            sb.append("<td>${escapeHtml(g.score)}</td>")
            sb.append("<td>${g.point}</td>")
            sb.append("<td>${g.creditPoint}</td>")
            sb.append("<td>${escapeHtml(g.kch)}</td>")
            sb.append("<td>${escapeHtml(g.khfs)}</td>")
            sb.append("</tr>")
        }
        sb.append("</table></body></html>")
        return sb.toString()
    }

    private fun escapeHtml(s: String): String {
        return s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }

    fun exportAndShareFile(
        context: Context,
        fileName: String,
        content: String,
        mimeType: String,
        preferOpenDirect: Boolean = false
    ): Boolean {
        return try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(exportDir, fileName)
            outFile.writeText("\uFEFF" + content, Charsets.UTF_8)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )

            if (preferOpenDirect) {
                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mimeType)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (viewIntent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(Intent.createChooser(viewIntent, "导入或打开 $fileName").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                    return true
                }
            }

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, fileName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "导出 $fileName").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (e: Exception) {
            Toast.makeText(context, "导出失败: ${e.message}", Toast.LENGTH_SHORT).show()
            false
        }
    }

    /**
     * Builds a cross-platform JSON backup (`ecut_toolkit_schedule_v1`) compatible with both
     * Android & iOS ECUT Toolkit: writes dual keys (`sections`/`sectionsCsv`, `weeks`/`weeksCsv`),
     * `isManual`, `syncId`, and `updatedAtMillis`.
     */
    fun buildScheduleJsonContent(courses: List<CourseEntity>, year: Int, term: Int): String {
        val root = org.json.JSONObject()
        root.put("format", "ecut_toolkit_schedule_v1")
        root.put("year", year)
        root.put("term", term)
        root.put("exportedAtMillis", System.currentTimeMillis())
        val arr = org.json.JSONArray()
        for (c in courses) {
            if (c.deletedAtMillis != null) continue
            val obj = org.json.JSONObject()
            obj.put("name", c.name)
            obj.put("teacher", c.teacher)
            obj.put("position", c.position)
            if (c.day != null) obj.put("day", c.day) else obj.put("day", org.json.JSONObject.NULL)
            obj.put("sections", c.sectionsCsv)
            obj.put("sectionsCsv", c.sectionsCsv)
            obj.put("weeks", c.weeksCsv)
            obj.put("weeksCsv", c.weeksCsv)
            obj.put("weekType", c.weekType)
            obj.put("originalWeeks", c.originalWeeks)
            obj.put("isManual", c.isManual)
            obj.put("syncId", c.syncId)
            obj.put("updatedAtMillis", c.updatedAtMillis)
            if (c.updatedByDeviceId.isNotBlank()) obj.put("updatedByDeviceId", c.updatedByDeviceId)
            arr.put(obj)
        }
        root.put("courses", arr)
        return root.toString(2)
    }

    /**
     * Convenience wrapper returning only parsed courses.
     */
    fun parseImportedScheduleJson(rawText: String, year: Int, term: Int): List<CourseEntity> {
        return parseImportedScheduleJsonWithMeta(rawText, year, term).courses
    }

    /**
     * Parses an imported JSON schedule supporting:
     * - Top-level `JSONArray` of course objects
     * - `ecut_toolkit_schedule_v1` / `ecut_toolkit_bundle_v2` (`courses` array)
     * - Multi-semester `semesters` array/object
     * - Raw Zhengfang `kbList` / `kb`
     * Preserves `isManual` faithfully so restored official schedules remain replaceable on next sync.
     */
    fun parseImportedScheduleJsonWithMeta(
        rawText: String,
        fallbackYear: Int,
        fallbackTerm: Int
    ): JsonScheduleImportResult {
        val trimmed = rawText.trim().removePrefix("\uFEFF")
        if (trimmed.isEmpty()) return JsonScheduleImportResult(emptyList(), null, null)

        fun readIntListCsv(obj: org.json.JSONObject, primaryKey: String, altKey: String): List<Int> {
            val rawAny = obj.opt(primaryKey)?.takeUnless { it == org.json.JSONObject.NULL }
                ?: obj.opt(altKey)?.takeUnless { it == org.json.JSONObject.NULL }
                ?: return emptyList()
            return when (rawAny) {
                is org.json.JSONArray -> {
                    (0 until rawAny.length())
                        .mapNotNull { idx -> rawAny.opt(idx)?.toString()?.trim()?.toIntOrNull() }
                        .distinct()
                        .sorted()
                }
                else -> {
                    val s = rawAny.toString().trim()
                    if (s.isEmpty()) emptyList()
                    else if (s.all { it.isDigit() || it == ',' || it == ' ' }) {
                        s.split(",").mapNotNull { it.trim().toIntOrNull() }.distinct().sorted()
                    } else if (s.contains("-") && !s.contains("周")) {
                        val sp = s.replace("第", "").replace("节", "").split("-")
                        val a = sp.getOrNull(0)?.trim()?.toIntOrNull()
                        val b = sp.getOrNull(1)?.trim()?.toIntOrNull()
                        if (a != null && b != null && a <= b) (a..b).toList() else listOfNotNull(a)
                    } else {
                        parseZcd(s)
                    }
                }
            }
        }

        fun parseCourseArray(
            arr: org.json.JSONArray,
            y: Int,
            t: Int,
            defaultManualWhenMissing: Boolean
        ): List<CourseEntity> {
            val out = mutableListOf<CourseEntity>()
            val now = System.currentTimeMillis()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.has("deletedAtMillis") && !obj.isNull("deletedAtMillis") && obj.optLong("deletedAtMillis", 0L) > 0L) {
                    continue
                }
                val name = obj.optString("name").ifBlank { obj.optString("kcmc") }.trim()
                if (name.isEmpty()) continue
                val day = when {
                    obj.isNull("day") && !obj.has("xqj") -> null
                    obj.has("day") && !obj.isNull("day") -> obj.optInt("day", 1).coerceIn(1, 7)
                    obj.has("xqj") -> obj.optString("xqj").toIntOrNull()?.coerceIn(1, 7)
                    else -> null
                }
                val secList = readIntListCsv(obj, "sectionsCsv", "sections")
                val secCsv = secList.joinToString(",")
                var weeks = readIntListCsv(obj, "weeksCsv", "weeks")
                if (weeks.isEmpty()) {
                    val origRaw = obj.optString("originalWeeks").trim()
                    if (origRaw.isNotEmpty()) weeks = parseZcd(origRaw)
                }
                val origWeeks = obj.optString("originalWeeks").ifBlank { formatWeeks(weeks) }
                val isManual = if (obj.has("isManual") && !obj.isNull("isManual")) {
                    obj.optBoolean("isManual", defaultManualWhenMissing)
                } else {
                    defaultManualWhenMissing
                }
                val syncId = obj.optString("syncId").trim().ifBlank { UUID.randomUUID().toString().lowercase() }
                val updatedAt = obj.optLong("updatedAtMillis", 0L).takeIf { it > 0L } ?: now
                val updatedByDeviceId = obj.optString("updatedByDeviceId").trim()
                val rowYear = obj.optInt("year", 0).takeIf { it in 2000..2100 } ?: y
                val rowTerm = obj.optInt("term", 0).takeIf { it in 1..2 } ?: t

                out.add(
                    CourseEntity(
                        year = rowYear,
                        term = rowTerm,
                        name = name,
                        teacher = obj.optString("teacher").ifBlank { obj.optString("xm") }.ifBlank { "未知教师" },
                        position = obj.optString("position").ifBlank { obj.optString("cdmc") }.ifBlank { "未指定地点" },
                        day = day,
                        sectionsCsv = secCsv,
                        weeksCsv = weeks.joinToString(","),
                        weekType = obj.optString("weekType").ifBlank {
                            when {
                                weeks.size > 1 && weeks.all { it % 2 == 1 } -> "odd"
                                weeks.size > 1 && weeks.all { it % 2 == 0 } -> "even"
                                else -> "all"
                            }
                        },
                        originalWeeks = origWeeks,
                        isManual = isManual,
                        syncId = syncId,
                        updatedAtMillis = updatedAt,
                        deletedAtMillis = null,
                        updatedByDeviceId = updatedByDeviceId
                    )
                )
            }
            return out
        }

        // Case 1: Top-level JSONArray
        if (trimmed.startsWith("[")) {
            val arr = org.json.JSONArray(trimmed)
            val parsed = parseCourseArray(arr, fallbackYear, fallbackTerm, defaultManualWhenMissing = false)
            val firstObj = arr.optJSONObject(0)
            val detY = firstObj?.optInt("year", 0)?.takeIf { it in 2000..2100 }
            val detT = firstObj?.optInt("term", 0)?.takeIf { it in 1..2 }
            return JsonScheduleImportResult(parsed, detY, detT)
        }

        // Case 2: Top-level JSONObject
        val root = org.json.JSONObject(trimmed)
        val detectedYear = root.optInt("year", 0).takeIf { it in 2000..2100 }
        val detectedTerm = root.optInt("term", 0).takeIf { it in 1..2 }
        val effectiveYear = detectedYear ?: fallbackYear
        val effectiveTerm = detectedTerm ?: fallbackTerm

        // 2a. Direct `courses` array (ecut_toolkit_schedule_v1 / bundle)
        root.optJSONArray("courses")?.let { coursesArr ->
            val parsed = parseCourseArray(coursesArr, effectiveYear, effectiveTerm, defaultManualWhenMissing = false)
            return JsonScheduleImportResult(parsed, detectedYear, detectedTerm)
        }

        // 2b. `semesters` array (multi-semester backup)
        root.optJSONArray("semesters")?.let { semArr ->
            var bestCourses: List<CourseEntity> = emptyList()
            var bestY: Int? = detectedYear
            var bestT: Int? = detectedTerm
            for (i in 0 until semArr.length()) {
                val semObj = semArr.optJSONObject(i) ?: continue
                val sy = semObj.optInt("year", effectiveYear)
                val st = semObj.optInt("term", effectiveTerm)
                val arr = semObj.optJSONArray("courses") ?: continue
                val list = parseCourseArray(arr, sy, st, defaultManualWhenMissing = false)
                if (list.isNotEmpty() && (bestCourses.isEmpty() || (sy == fallbackYear && st == fallbackTerm))) {
                    bestCourses = list
                    bestY = sy
                    bestT = st
                }
            }
            if (bestCourses.isNotEmpty()) {
                return JsonScheduleImportResult(bestCourses, bestY, bestT)
            }
        }

        // 2c. Raw Zhengfang `kbList` / `kb`
        val kbList = root.optJSONArray("kbList") ?: root.optJSONArray("kb")
            ?: return JsonScheduleImportResult(emptyList(), detectedYear, detectedTerm)
        val out = mutableListOf<CourseEntity>()
        val now = System.currentTimeMillis()
        for (i in 0 until kbList.length()) {
            val c = kbList.optJSONObject(i) ?: continue
            val name = c.optString("kcmc").ifBlank { c.optString("mc") }.trim()
            if (name.isEmpty()) continue
            val day = c.optString("xqj").toIntOrNull()?.coerceIn(1, 7) ?: 1
            val jcor = c.optString("jcor").ifBlank { c.optString("jcs", "1-2") }
            val secList = mutableListOf<Int>()
            val parts = jcor.replace("第", "").replace("节", "").split("-")
            val a = parts.getOrNull(0)?.trim()?.toIntOrNull()
            val b = parts.getOrNull(1)?.trim()?.toIntOrNull()
            if (a != null && b != null && a <= b) {
                for (s in a..b) secList.add(s)
            } else if (a != null) {
                secList.add(a)
            }
            if (secList.isEmpty()) secList.addAll(listOf(1, 2))
            val zcd = c.optString("zcd").ifBlank { "1-16周" }
            val weeks = parseZcd(zcd)
            out.add(
                CourseEntity(
                    year = effectiveYear,
                    term = effectiveTerm,
                    name = name,
                    teacher = c.optString("xm").ifBlank { "未知教师" },
                    position = c.optString("cdmc").ifBlank { "未指定地点" },
                    day = day,
                    sectionsCsv = secList.joinToString(","),
                    weeksCsv = weeks.joinToString(","),
                    weekType = when {
                        zcd.contains("单") -> "odd"
                        zcd.contains("双") -> "even"
                        else -> "all"
                    },
                    originalWeeks = formatWeeks(weeks),
                    isManual = false,
                    syncId = UUID.randomUUID().toString().lowercase(),
                    updatedAtMillis = now,
                    deletedAtMillis = null
                )
            )
        }
        return JsonScheduleImportResult(out, detectedYear, detectedTerm)
    }

    /**
     * Full RFC 5545 .ics iCalendar parser converting UTC `Z` and `TZID` timestamps to `Asia/Shanghai`,
     * supporting `RRULE` (DAILY/WEEKLY, INTERVAL, COUNT, UNTIL, BYDAY), `RDATE`, `EXDATE`, `DURATION`,
     * multi-day splitting, all-day events (mapped to sections 1..8 unless practice/week banner),
     * and `sanitizeLocationAndTeacher`.
     */
    fun parseImportedScheduleIcs(
        icsText: String,
        year: Int,
        term: Int,
        firstMondayStr: String
    ): List<CourseEntity> {
        val unfolded = icsText.removePrefix("\uFEFF")
            .replace("\r\n ", "")
            .replace("\r\n\t", "")
            .replace("\n ", "")
            .replace("\n\t", "")
        val lines = unfolded.split(Regex("\r?\n"))
        val startMon = parseLocalDateInTz(firstMondayStr, BEIJING_TZ)
        val out = mutableListOf<CourseEntity>()

        data class ParsedIcsInstant(
            val calBeijing: Calendar,
            val isDateOnly: Boolean
        )

        fun dayKey(cal: Calendar): String = String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )

        fun midnightBeijing(cal: Calendar): Calendar = Calendar.getInstance(BEIJING_TZ).apply {
            set(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }

        fun parseIcsDateTime(paramPart: String, valuePart: String): ParsedIcsInstant? {
            val clean = valuePart.trim()
            val tzidMatch = Regex("TZID=([^;:]+)", RegexOption.IGNORE_CASE).find(paramPart)
            val tzid = tzidMatch?.groupValues?.getOrNull(1)?.trim()?.trim('"')

            val dtRegex = Regex("^(\\d{4})(\\d{2})(\\d{2})T(\\d{2})(\\d{2})(\\d{2})?(Z)?$")
            val mDt = dtRegex.find(clean)
            if (mDt != null) {
                val yr = mDt.groupValues[1].toInt()
                val mo = mDt.groupValues[2].toInt() - 1
                val da = mDt.groupValues[3].toInt()
                val hr = mDt.groupValues[4].toInt()
                val mi = mDt.groupValues[5].toInt()
                val se = mDt.groupValues[6].toIntOrNull() ?: 0
                val isUtc = mDt.groupValues[7].equals("Z", ignoreCase = true)

                val sourceTz = when {
                    isUtc -> TimeZone.getTimeZone("UTC")
                    !tzid.isNullOrBlank() -> TimeZone.getTimeZone(tzid)
                    else -> BEIJING_TZ
                }
                val srcCal = Calendar.getInstance(sourceTz).apply {
                    set(yr, mo, da, hr, mi, se)
                    set(Calendar.MILLISECOND, 0)
                }
                val bjCal = Calendar.getInstance(BEIJING_TZ).apply {
                    timeInMillis = srcCal.timeInMillis
                }
                return ParsedIcsInstant(bjCal, isDateOnly = false)
            }

            val dRegex = Regex("^(\\d{4})(\\d{2})(\\d{2})$")
            val mD = dRegex.find(clean) ?: return null
            val bjCal = Calendar.getInstance(BEIJING_TZ).apply {
                set(mD.groupValues[1].toInt(), mD.groupValues[2].toInt() - 1, mD.groupValues[3].toInt(), 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }
            return ParsedIcsInstant(bjCal, isDateOnly = true)
        }

        fun parseDurationMillis(dur: String): Long? {
            val m = Regex("^([+-])?P(?:(\\d+)W)?(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?)?$")
                .find(dur.trim().uppercase(Locale.US)) ?: return null
            val weeks = m.groupValues[2].toLongOrNull() ?: 0L
            val days = m.groupValues[3].toLongOrNull() ?: 0L
            val hours = m.groupValues[4].toLongOrNull() ?: 0L
            val mins = m.groupValues[5].toLongOrNull() ?: 0L
            val secs = m.groupValues[6].toLongOrNull() ?: 0L
            val totalSec = weeks * 7 * 86400 + days * 86400 + hours * 3600 + mins * 60 + secs
            if (totalSec <= 0L) return null
            return totalSec * 1000L
        }

        fun minutesToSection(mins: Int, isEnd: Boolean): Int {
            var bestSec = if (isEnd) 2 else 1
            var bestDiff = Int.MAX_VALUE
            for (s in SECTIONS) {
                val tStr = if (isEnd) s.endTime else s.startTime
                val sp = tStr.split(":")
                val sm = (sp[0].toIntOrNull() ?: 8) * 60 + (sp[1].toIntOrNull() ?: 0)
                val diff = kotlin.math.abs(mins - sm)
                if (diff < bestDiff) {
                    bestDiff = diff
                    bestSec = s.section
                }
            }
            return bestSec
        }

        fun weekNumberFor(bjDate: Calendar): Int {
            val mid = midnightBeijing(bjDate)
            val diffDays = Math.round((mid.timeInMillis - startMon.timeInMillis) / 86_400_000.0).toInt()
            return Math.floor(diffDays / 7.0).toInt() + 1
        }

        fun monBasedDay(bjDate: Calendar): Int {
            val dow = bjDate.get(Calendar.DAY_OF_WEEK)
            return if (dow == Calendar.SUNDAY) 7 else dow - 1
        }

        fun upsertCourseSlot(
            cleanTitle: String,
            teacher: String,
            room: String,
            day: Int?,
            secCsv: String,
            weeks: List<Int>,
            wkTypeHint: String
        ) {
            val validWeeks = weeks.filter { it in 1..30 }.distinct().sorted()
            if (validWeeks.isEmpty()) return

            val existingIdx = out.indexOfFirst {
                it.cleanName == cleanTitle &&
                    it.day == day &&
                    it.sectionsCsv == secCsv &&
                    it.position == room &&
                    it.teacher == teacher
            }
            if (existingIdx >= 0) {
                val prev = out[existingIdx]
                val mergedWks = (prev.weeks + validWeeks).distinct().sorted()
                val resolvedType = when {
                    wkTypeHint != "all" -> wkTypeHint
                    mergedWks.size > 1 && mergedWks.all { it % 2 == 1 } -> "odd"
                    mergedWks.size > 1 && mergedWks.all { it % 2 == 0 } -> "even"
                    else -> "all"
                }
                out[existingIdx] = prev.copy(
                    weeksCsv = mergedWks.joinToString(","),
                    weekType = resolvedType,
                    originalWeeks = formatWeeks(mergedWks)
                )
            } else {
                val resolvedType = when {
                    wkTypeHint != "all" -> wkTypeHint
                    validWeeks.size > 1 && validWeeks.all { it % 2 == 1 } -> "odd"
                    validWeeks.size > 1 && validWeeks.all { it % 2 == 0 } -> "even"
                    else -> "all"
                }
                out.add(
                    CourseEntity(
                        year = year,
                        term = term,
                        name = cleanTitle,
                        teacher = teacher,
                        position = room,
                        day = day,
                        sectionsCsv = secCsv,
                        weeksCsv = validWeeks.joinToString(","),
                        weekType = resolvedType,
                        originalWeeks = formatWeeks(validWeeks),
                        isManual = true,
                        syncId = UUID.randomUUID().toString().lowercase(),
                        updatedAtMillis = System.currentTimeMillis(),
                        deletedAtMillis = null
                    )
                )
            }
        }

        var inEvent = false
        var summary = ""
        var location = ""
        var description = ""
        var dtStartLine = ""
        var dtEndLine = ""
        var durationLine = ""
        var rrule = ""
        val rdateLines = mutableListOf<String>()
        val exdateLines = mutableListOf<String>()

        fun expandOccurrences(
            startInst: ParsedIcsInstant,
            rruleStr: String,
            rdates: List<String>,
            exdates: List<String>
        ): List<Calendar> {
            val excludedDays = mutableSetOf<String>()
            for (exLine in exdates) {
                val param = exLine.substringBefore(":")
                val values = exLine.substringAfter(":").split(",")
                for (v in values) {
                    parseIcsDateTime(param, v)?.let { excludedDays.add(dayKey(it.calBeijing)) }
                }
            }

            val results = mutableListOf<Calendar>()
            val seenDayTime = mutableSetOf<Long>()
            fun addIfAllowed(cal: Calendar) {
                if (dayKey(cal) in excludedDays) return
                if (seenDayTime.add(cal.timeInMillis)) {
                    results.add(cal)
                }
            }

            val startCal = startInst.calBeijing
            val maxHorizonMillis = (startMon.clone() as Calendar).apply {
                add(Calendar.DAY_OF_MONTH, 32 * 7)
            }.timeInMillis

            if (rruleStr.isBlank()) {
                addIfAllowed(startCal)
            } else {
                val ruleMap = rruleStr.split(";").mapNotNull { kv ->
                    val idx = kv.indexOf('=')
                    if (idx > 0) kv.substring(0, idx).uppercase(Locale.US) to kv.substring(idx + 1).trim() else null
                }.toMap()

                val freq = ruleMap["FREQ"]?.uppercase(Locale.US) ?: "WEEKLY"
                val interval = (ruleMap["INTERVAL"]?.toIntOrNull() ?: 1).coerceAtLeast(1)
                val countLimit = ruleMap["COUNT"]?.toIntOrNull()?.coerceIn(1, 300)
                val untilInstant = ruleMap["UNTIL"]?.let { uVal ->
                    parseIcsDateTime("", uVal)?.let { parsed ->
                        if (parsed.isDateOnly) {
                            (parsed.calBeijing.clone() as Calendar).apply {
                                set(Calendar.HOUR_OF_DAY, 23)
                                set(Calendar.MINUTE, 59)
                                set(Calendar.SECOND, 59)
                            }.timeInMillis
                        } else {
                            parsed.calBeijing.timeInMillis
                        }
                    }
                }
                val effectiveUntil = when {
                    untilInstant != null -> minOf(untilInstant, maxHorizonMillis)
                    countLimit != null -> maxHorizonMillis
                    else -> minOf(startCal.timeInMillis + 20L * 7 * 86_400_000L, maxHorizonMillis)
                }

                val byDayMap = mapOf(
                    "MO" to 1, "TU" to 2, "WE" to 3, "TH" to 4, "FR" to 5, "SA" to 6, "SU" to 7
                )
                val byDays = ruleMap["BYDAY"]
                    ?.split(",")
                    ?.mapNotNull { tok -> byDayMap[tok.trim().takeLast(2).uppercase(Locale.US)] }
                    ?.distinct()
                    ?.sorted()
                    .orEmpty()

                var generatedCount = 0
                if (freq == "DAILY") {
                    val cur = startCal.clone() as Calendar
                    var guard = 0
                    while (cur.timeInMillis <= effectiveUntil && guard < 365) {
                        if (countLimit != null && generatedCount >= countLimit) break
                        if (byDays.isEmpty() || monBasedDay(cur) in byDays) {
                            addIfAllowed(cur.clone() as Calendar)
                            generatedCount++
                        }
                        cur.add(Calendar.DAY_OF_MONTH, interval)
                        guard++
                    }
                } else {
                    // WEEKLY (default)
                    val targetDays = if (byDays.isNotEmpty()) byDays else listOf(monBasedDay(startCal))
                    val startDow = monBasedDay(startCal)
                    val weekAnchor = (startCal.clone() as Calendar).apply {
                        add(Calendar.DAY_OF_MONTH, -(startDow - 1))
                    }
                    var step = 0
                    while (step < 60) {
                        val weekBase = (weekAnchor.clone() as Calendar).apply {
                            add(Calendar.DAY_OF_MONTH, step * interval * 7)
                        }
                        if (weekBase.timeInMillis > effectiveUntil + 7 * 86_400_000L) break
                        var stopped = false
                        for (d in targetDays) {
                            val occ = (weekBase.clone() as Calendar).apply {
                                add(Calendar.DAY_OF_MONTH, d - 1)
                            }
                            if (occ.timeInMillis < startCal.timeInMillis) continue
                            if (occ.timeInMillis > effectiveUntil) {
                                stopped = true
                                break
                            }
                            if (countLimit != null && generatedCount >= countLimit) {
                                stopped = true
                                break
                            }
                            addIfAllowed(occ)
                            generatedCount++
                        }
                        if (stopped) break
                        step++
                    }
                }
            }

            // RDATE additions
            for (rLine in rdates) {
                val param = rLine.substringBefore(":")
                val values = rLine.substringAfter(":").split(",")
                for (v in values) {
                    parseIcsDateTime(param, v)?.let { inst ->
                        val cal = if (inst.isDateOnly && !startInst.isDateOnly) {
                            (inst.calBeijing.clone() as Calendar).apply {
                                set(Calendar.HOUR_OF_DAY, startCal.get(Calendar.HOUR_OF_DAY))
                                set(Calendar.MINUTE, startCal.get(Calendar.MINUTE))
                                set(Calendar.SECOND, startCal.get(Calendar.SECOND))
                            }
                        } else {
                            inst.calBeijing
                        }
                        addIfAllowed(cal)
                    }
                }
            }

            return results.sortedBy { it.timeInMillis }
        }

        fun flushEvent() {
            val title = unescapeIcs(summary).trim()
            if (title.isEmpty() || Regex("^第\\d+周$").matches(title)) return
            val descUnescaped = unescapeIcs(description)
            val locUnescaped = unescapeIcs(location)

            val startParam = dtStartLine.substringBefore(":")
            val startVal = dtStartLine.substringAfter(":", "")
            val startInst = parseIcsDateTime(startParam, startVal) ?: return

            val endInst: ParsedIcsInstant? = if (dtEndLine.contains(":")) {
                parseIcsDateTime(dtEndLine.substringBefore(":"), dtEndLine.substringAfter(":"))
            } else null

            val durationMs = when {
                endInst != null && endInst.calBeijing.timeInMillis > startInst.calBeijing.timeInMillis ->
                    endInst.calBeijing.timeInMillis - startInst.calBeijing.timeInMillis
                durationLine.isNotBlank() ->
                    parseDurationMillis(durationLine) ?: if (startInst.isDateOnly) 86_400_000L else 100 * 60_000L
                startInst.isDateOnly -> 86_400_000L
                else -> 100 * 60_000L
            }

            val descTeacher = Regex("教师[:：]\\s*([^\\n]+)").find(descUnescaped)?.groupValues?.getOrNull(1)?.trim()
            val descRoom = Regex("地点[:：]\\s*([^\\n]+)").find(descUnescaped)?.groupValues?.getOrNull(1)?.trim()
            val (room, teacher) = sanitizeLocationAndTeacher(locUnescaped, descTeacher, descRoom)

            val occurrences = expandOccurrences(startInst, rrule, rdateLines, exdateLines)
            if (occurrences.isEmpty()) return

            // Practice all-day event (`【实践】`)
            if (startInst.isDateOnly && title.startsWith("【实践】")) {
                val pracWeeks = mutableSetOf<Int>()
                val spanDays = ((durationMs + 43_200_000L) / 86_400_000L).toInt().coerceAtLeast(1)
                for (occ in occurrences) {
                    for (dOff in 0 until spanDays) {
                        val dayCal = (occ.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, dOff) }
                        val wk = weekNumberFor(dayCal)
                        if (wk in 1..30) pracWeeks.add(wk)
                    }
                }
                upsertCourseSlot(
                    cleanTitle = title.removePrefix("【实践】").trim(),
                    teacher = teacher,
                    room = room,
                    day = null,
                    secCsv = "",
                    weeks = pracWeeks.toList(),
                    wkTypeHint = "all"
                )
                return
            }

            val cleanTitle = title.replace("(单周)", "").replace("(双周)", "").trim()
            val wkTypeHint = when {
                title.contains("(单周)") -> "odd"
                title.contains("(双周)") -> "even"
                else -> "all"
            }

            // General all-day event (non-banner, non-practice) -> map each covered day to sections 1..8
            if (startInst.isDateOnly) {
                val spanDays = ((durationMs + 43_200_000L) / 86_400_000L).toInt().coerceIn(1, 31)
                val allDaySecCsv = (1..8).joinToString(",")
                for (occ in occurrences) {
                    for (dOff in 0 until spanDays) {
                        val dayCal = (occ.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, dOff) }
                        val wk = weekNumberFor(dayCal)
                        if (wk in 1..30) {
                            upsertCourseSlot(
                                cleanTitle = cleanTitle,
                                teacher = teacher,
                                room = room,
                                day = monBasedDay(dayCal),
                                secCsv = allDaySecCsv,
                                weeks = listOf(wk),
                                wkTypeHint = wkTypeHint
                            )
                        }
                    }
                }
                return
            }

            // Timed events (including multi-day splitting across calendar days in Asia/Shanghai)
            for (occStart in occurrences) {
                val occEnd = Calendar.getInstance(BEIJING_TZ).apply {
                    timeInMillis = occStart.timeInMillis + durationMs
                }
                val startMid = midnightBeijing(occStart)
                val endMid = midnightBeijing(occEnd)
                val endMinsOnLastDay = occEnd.get(Calendar.HOUR_OF_DAY) * 60 + occEnd.get(Calendar.MINUTE)
                val lastDayCal = if (endMinsOnLastDay == 0 && occEnd.timeInMillis > occStart.timeInMillis) {
                    (endMid.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -1) }
                } else {
                    endMid
                }

                val daySpan = Math.round((lastDayCal.timeInMillis - startMid.timeInMillis) / 86_400_000.0)
                    .toInt()
                    .coerceIn(0, 14)

                for (dOff in 0..daySpan) {
                    val segDay = (startMid.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, dOff) }
                    val wk = weekNumberFor(segDay)
                    if (wk !in 1..30) continue

                    val segStartMin = if (dOff == 0) {
                        occStart.get(Calendar.HOUR_OF_DAY) * 60 + occStart.get(Calendar.MINUTE)
                    } else {
                        8 * 60 // 08:00
                    }
                    val segEndMin = if (dOff == daySpan) {
                        if (endMinsOnLastDay == 0) 22 * 60 + 40 else endMinsOnLastDay
                    } else {
                        22 * 60 + 40 // 22:40
                    }
                    val s1 = minutesToSection(segStartMin, isEnd = false)
                    val s2 = minutesToSection(segEndMin, isEnd = true).coerceAtLeast(s1)
                    upsertCourseSlot(
                        cleanTitle = cleanTitle,
                        teacher = teacher,
                        room = room,
                        day = monBasedDay(segDay),
                        secCsv = (s1..s2).joinToString(","),
                        weeks = listOf(wk),
                        wkTypeHint = wkTypeHint
                    )
                }
            }
        }

        for (line in lines) {
            when {
                line == "BEGIN:VEVENT" -> {
                    inEvent = true
                    summary = ""
                    location = ""
                    description = ""
                    dtStartLine = ""
                    dtEndLine = ""
                    durationLine = ""
                    rrule = ""
                    rdateLines.clear()
                    exdateLines.clear()
                }
                line == "END:VEVENT" -> {
                    if (inEvent) flushEvent()
                    inEvent = false
                }
                inEvent -> {
                    when {
                        line.startsWith("SUMMARY") -> summary = line.substringAfter(":")
                        line.startsWith("LOCATION") -> location = line.substringAfter(":")
                        line.startsWith("DESCRIPTION") -> description = line.substringAfter(":")
                        line.startsWith("DTSTART") -> dtStartLine = line
                        line.startsWith("DTEND") -> dtEndLine = line
                        line.startsWith("DURATION") -> durationLine = line.substringAfter(":")
                        line.startsWith("RRULE") -> rrule = line.substringAfter(":")
                        line.startsWith("RDATE") -> rdateLines.add(line)
                        line.startsWith("EXDATE") -> exdateLines.add(line)
                    }
                }
            }
        }
        return out
    }

    /**
     * Checks if a Zhengfang selectable course time text (e.g. "星期三第3-4节{1-16周}")
     * conflicts with any course in the student's current semester schedule.
     */
    fun hasScheduleConflict(timeInfo: String, currentCourses: List<CourseEntity>): Boolean {
        if (timeInfo.isBlank() || currentCourses.isEmpty()) return false
        val dayMap = mapOf("一" to 1, "二" to 2, "三" to 3, "四" to 4, "五" to 5, "六" to 6, "日" to 7, "天" to 7)
        val regex = Regex("星期([一二三四五六日天]).*?第(\\d+)(?:-(\\d+))?节")
        val matches = regex.findAll(timeInfo).toList()
        if (matches.isEmpty()) return false

        for (m in matches) {
            val day = dayMap[m.groupValues[1]] ?: continue
            val s1 = m.groupValues[2].toIntOrNull() ?: continue
            val s2 = m.groupValues[3].toIntOrNull() ?: s1
            val slotSet = (s1..s2).toSet()
            val hit = currentCourses.any { c ->
                !c.isPracticeCourse && c.day == day && c.sections.any { it in slotSet }
            }
            if (hit) return true
        }
        return false
    }
}
