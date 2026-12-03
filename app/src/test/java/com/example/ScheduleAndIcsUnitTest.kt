package com.example

import com.example.data.local.CourseEntity
import com.example.ui.theme.MorandiCoursePalette
import com.example.ui.theme.assignNonAdjacentCourseStyles
import com.example.ui.theme.canonicalCourseKey
import com.example.ui.theme.normalizeCourseNameForMatch
import com.example.util.NotificationScheduler
import com.example.util.ScheduleAndExportUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests (no Robolectric SDK download required) verifying:
 * - RFC 5545 ICS exporter (VTIMEZONE, TZID=Asia/Shanghai, clean LOCATION, escaping, UTC UNTIL)
 * - RFC 5545 ICS parser (UTC Z -> Asia/Shanghai, RRULE INTERVAL/COUNT/BYDAY/DAILY, EXDATE, RDATE,
 *   DURATION, multi-day splitting, all-day -> 1..8, sanitizeLocationAndTeacher)
 * - 10-color Morandi palette, canonicalCourseKey, and non-adjacent graph coloring
 * - Deterministic syncId-based reminderRequestCode in disjoint range [600_000, 1_999_999]
 */
class ScheduleAndIcsUnitTest {

    @Test
    fun `ics exporter emits VTIMEZONE TZID clean LOCATION escaping and UTC UNTIL`() {
        val course = CourseEntity(
            id = 1,
            year = 2026,
            term = 1,
            name = "线性代数,A",
            teacher = "赵老师",
            position = "3-101",
            day = 1,
            sectionsCsv = "1,2",
            weeksCsv = "1,2,3",
            weekType = "all",
            originalWeeks = "1-3周"
        )
        val ics = ScheduleAndExportUtils.buildIcsContent(
            courses = listOf(course),
            firstMondayStr = "2026-09-07",
            includeBanner = false,
            includePrac = false,
            totalWeeks = 18
        )
        assertTrue(ics.contains("BEGIN:VTIMEZONE"))
        assertTrue(ics.contains("TZID:Asia/Shanghai"))
        assertTrue(ics.contains("DTSTART;TZID=Asia/Shanghai:20260907T080000"))
        assertTrue(ics.contains("LOCATION:3-101\r\n"))
        assertFalse(ics.contains("LOCATION:3-101 赵老师"))
        assertTrue(ics.contains("SUMMARY:线性代数\\,A"))
        assertTrue(Regex("RRULE:FREQ=WEEKLY;UNTIL=\\d{8}T\\d{6}Z").containsMatchIn(ics))
    }

    @Test
    fun `ics parser handles UTC Z, RRULE INTERVAL COUNT BYDAY, EXDATE RDATE, DURATION, multi-day, and all day`() {
        val ics = listOf(
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            // Event 1: UTC 00:00Z -> Beijing 08:00 (section 1-2), WEEKLY INTERVAL=2 COUNT=3 (weeks 1,3,5)
            // minus week 3 via EXDATE plus week 6 via RDATE -> weeks [1, 5, 6]
            "BEGIN:VEVENT",
            "SUMMARY:编译原理",
            "LOCATION:3-201 陈老师",
            "DESCRIPTION:教师:陈老师",
            "DTSTART:20260907T000000Z",
            "DURATION:PT1H40M",
            "RRULE:FREQ=WEEKLY;INTERVAL=2;COUNT=3",
            "EXDATE;TZID=Asia/Shanghai:20260921T080000",
            "RDATE;TZID=Asia/Shanghai:20261012T080000",
            "END:VEVENT",
            // Event 2: Non-banner all-day event on Week 1 Tue -> sections 1..8
            "BEGIN:VEVENT",
            "SUMMARY:新生军训",
            "LOCATION:南区操场",
            "DTSTART;VALUE=DATE:20260908",
            "DTEND;VALUE=DATE:20260909",
            "END:VEVENT",
            // Event 3: BYDAY MO,WE in week 1
            "BEGIN:VEVENT",
            "SUMMARY:英语读写",
            "LOCATION:外语楼102",
            "DTSTART;TZID=Asia/Shanghai:20260907T140000",
            "DTEND;TZID=Asia/Shanghai:20260907T154000",
            "RRULE:FREQ=WEEKLY;BYDAY=MO,WE;COUNT=2",
            "END:VEVENT",
            // Event 4: Multi-day timed event spanning Thu 19:00 -> Fri 11:40 in week 1
            "BEGIN:VEVENT",
            "SUMMARY:黑客松",
            "LOCATION:创新中心",
            "DTSTART;TZID=Asia/Shanghai:20260910T190000",
            "DTEND;TZID=Asia/Shanghai:20260911T114000",
            "END:VEVENT",
            "END:VCALENDAR"
        ).joinToString("\r\n")

        val parsed = ScheduleAndExportUtils.parseImportedScheduleIcs(ics, 2026, 1, "2026-09-07")

        val compiler = parsed.first { it.name == "编译原理" }
        assertEquals(1, compiler.day)
        assertEquals("1,2", compiler.sectionsCsv)
        assertEquals("3-201", compiler.position)
        assertEquals("陈老师", compiler.teacher)
        assertEquals(listOf(1, 5, 6), compiler.weeks)

        val allDay = parsed.first { it.name == "新生军训" }
        assertEquals(2, allDay.day)
        assertEquals("1,2,3,4,5,6,7,8", allDay.sectionsCsv)
        assertEquals(listOf(1), allDay.weeks)

        val englishSlots = parsed.filter { it.name == "英语读写" }
        assertEquals(setOf(1, 3), englishSlots.mapNotNull { it.day }.toSet())
        assertTrue(englishSlots.all { it.sectionsCsv == "5,6" })

        val hackathon = parsed.filter { it.name == "黑客松" }.sortedBy { it.day }
        assertEquals(2, hackathon.size)
        assertEquals(4, hackathon[0].day)
        assertEquals("9,10,11,12", hackathon[0].sectionsCsv)
        assertEquals(5, hackathon[1].day)
        assertEquals("1,2,3,4", hackathon[1].sectionsCsv)
    }

    @Test
    fun `sanitizeLocationAndTeacher strips legacy trailing teacher suffix`() {
        val (room1, teacher1) = ScheduleAndExportUtils.sanitizeLocationAndTeacher("3-101 张三", "张三", null)
        assertEquals("3-101", room1)
        assertEquals("张三", teacher1)

        val (room2, teacher2) = ScheduleAndExportUtils.sanitizeLocationAndTeacher("核工楼403 李四", null, null)
        assertEquals("核工楼403", room2)
        assertEquals("李四", teacher2)
    }

    @Test
    fun `morandi graph coloring separates adjacent courses and honors user overrides`() {
        assertEquals(10, MorandiCoursePalette.size)
        assertEquals("高等数学", normalizeCourseNameForMatch("★高等数学（上）"))
        assertEquals("高等数学|张老师", canonicalCourseKey("★高等数学（上）", "张老师"))

        val c1 = CourseEntity(
            id = 1, year = 2026, term = 1, name = "高等数学", teacher = "张老师",
            position = "3-101", day = 1, sectionsCsv = "1,2", weeksCsv = "1,2",
            weekType = "all", originalWeeks = "1-2周"
        )
        val c2 = CourseEntity(
            id = 2, year = 2026, term = 1, name = "大学英语", teacher = "李老师",
            position = "3-102", day = 1, sectionsCsv = "3,4", weeksCsv = "1,2",
            weekType = "all", originalWeeks = "1-2周"
        )
        val c3 = CourseEntity(
            id = 3, year = 2026, term = 1, name = "计算机基础", teacher = "王老师",
            position = "3-103", day = 2, sectionsCsv = "1,2", weeksCsv = "1,2",
            weekType = "all", originalWeeks = "1-2周"
        )

        val k1 = canonicalCourseKey(c1.name, c1.teacher)
        val k2 = canonicalCourseKey(c2.name, c2.teacher)
        val k3 = canonicalCourseKey(c3.name, c3.teacher)

        val styles = assignNonAdjacentCourseStyles(listOf(c1, c2, c3), overrides = mapOf(k1 to 4))
        assertEquals(4, styles[k1]?.index)
        assertNotEquals(styles[k1]?.index, styles[k2]?.index)
        assertNotEquals(styles[k1]?.index, styles[k3]?.index)
    }

    @Test
    fun `reminderRequestCode is deterministic and in disjoint custom range`() {
        val uuid = "a8c2e0f1-4d5b-4a7e-9c12-3f4e5d6c7b8a"
        val code1 = NotificationScheduler.reminderRequestCode(uuid)
        val code2 = NotificationScheduler.reminderRequestCode(uuid)
        assertEquals(code1, code2)
        assertTrue(code1 in 600_000..1_999_999)
    }
}
