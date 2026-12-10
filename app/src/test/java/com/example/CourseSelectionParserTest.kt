package com.example

import com.example.data.local.CourseEntity
import com.example.data.selection.CourseSelectionParser
import com.example.data.selection.SelectionRoundMeta
import com.example.data.selection.SelectionTeachingClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseSelectionParserTest {

    @Test
    fun parseJsxx_handlesSingleMultipleAndMissingFields() {
        assertEquals("张三" to "教授", CourseSelectionParser.parseJsxx("202001/张三/教授"))
        assertEquals(
            "张三、李四" to "教授、讲师",
            CourseSelectionParser.parseJsxx("202001/张三/教授;202002/李四/讲师")
        )
        assertEquals("王五" to "", CourseSelectionParser.parseJsxx("202003/王五/--"))
        assertEquals("待定" to "", CourseSelectionParser.parseJsxx(""))
        assertEquals("待定" to "", CourseSelectionParser.parseJsxx(null))
    }

    @Test
    fun cleanHtmlText_stripsBrTagsAndNormalizesWhitespace() {
        val raw = "星期一第1-2节{1-16周}<br/>星期三第3-4节{1-16周(单)}&nbsp;"
        assertEquals(
            "星期一第1-2节{1-16周} · 星期三第3-4节{1-16周(单)}",
            CourseSelectionParser.cleanHtmlText(raw)
        )
    }

    @Test
    fun parseSelectResponse_coversAllZhengfangFlags() {
        val ok1 = CourseSelectionParser.parseSelectResponse("1", "")
        assertTrue(ok1.isSuccess)
        assertFalse(ok1.isFull)

        val ok3 = CourseSelectionParser.parseSelectResponse("3", "")
        assertTrue(ok3.isSuccess)
        assertTrue(ok3.message.contains("免费学分"))

        val ok6 = CourseSelectionParser.parseSelectResponse("6", "")
        assertTrue(ok6.isSuccess)

        val full = CourseSelectionParser.parseSelectResponse("-1", "JXB123,KCH456,50")
        assertFalse(full.isSuccess)
        assertTrue(full.isFull)
        assertEquals(50, full.updatedSelectedCount)
        assertTrue(full.message.contains("50"))

        val conflict = CourseSelectionParser.parseSelectResponse("2", "与《高等数学》时间冲突")
        assertFalse(conflict.isSuccess)
        assertTrue(conflict.isTimeConflict)
        assertEquals("与《高等数学》时间冲突", conflict.message)

        val genericErr = CourseSelectionParser.parseSelectResponse("0", "已达到本轮选课学分上限")
        assertFalse(genericErr.isSuccess)
        assertNull(genericErr.updatedSelectedCount)
        assertEquals("已达到本轮选课学分上限", genericErr.message)
    }

    @Test
    fun parseDropResponse_coversStandardCodes() {
        assertTrue(CourseSelectionParser.parseDropResponse("1").first)
        assertTrue(CourseSelectionParser.parseDropResponse("\"1\"").first)
        assertFalse(CourseSelectionParser.parseDropResponse("2").first)
        assertTrue(CourseSelectionParser.parseDropResponse("4").second.contains("JS-8"))
        assertTrue(CourseSelectionParser.parseDropResponse("5").second.contains("JS-13"))
        assertEquals("该课程不允许退选", CourseSelectionParser.parseDropResponse("该课程不允许退选").second)
    }

    @Test
    fun parseQueryCourseOnclick_extractsAllFiveTabArguments() {
        val args = CourseSelectionParser.parseQueryCourseOnclick(
            "queryCourse(this,'10','XKKZ_001','2024','080901','1')"
        )
        assertEquals(listOf("10", "XKKZ_001", "2024", "080901", "1"), args)
    }

    @Test
    fun findScheduleConflicts_respectsDaySectionAndWeekRangeOverlap() {
        val existing = listOf(
            CourseEntity(
                year = 2026,
                term = 2,
                name = "高等数学A",
                teacher = "李教授",
                position = "教1-201",
                day = 1,
                sectionsCsv = "1,2",
                weeksCsv = "1,3,5,7,9,11,13,15",
                weekType = "odd",
                originalWeeks = "1-15周(单)"
            ),
            CourseEntity(
                year = 2026,
                term = 2,
                name = "大学物理实验",
                teacher = "张老师",
                position = "实验楼302",
                day = 3,
                sectionsCsv = "5,6",
                weeksCsv = "2,4,6,8",
                weekType = "even",
                originalWeeks = "2-8周(双)"
            )
        )

        // Same day & section, overlapping odd week -> conflict
        val c1 = CourseSelectionParser.findScheduleConflicts(
            "星期一第1-2节{1-16周}",
            existing
        )
        assertEquals(listOf("高等数学A"), c1)

        // Same day & section, non-overlapping even weeks -> NO conflict!
        val c2 = CourseSelectionParser.findScheduleConflicts(
            "星期一第1-2节{2-16周(双)}",
            existing
        )
        assertTrue(c2.isEmpty())

        // Different day -> NO conflict
        val c3 = CourseSelectionParser.findScheduleConflicts(
            "星期五第7-8节{1-16周}",
            existing
        )
        assertTrue(c3.isEmpty())
    }

    @Test
    fun matchesGrabTarget_filtersByCodeTeacherAndSchedule() {
        assertTrue(
            CourseSelectionParser.matchesGrabTarget(
                kch = "TY1001",
                courseName = "大学体育（羽毛球）",
                jxbmc = "(2026-2027-2)-TY1001-01",
                teacherNames = "王教练",
                scheduleTime = "星期二第3-4节{1-16周}",
                targetCode = "羽毛球",
                teacherFilters = listOf("王"),
                timeFilters = listOf("星期二")
            )
        )
        assertFalse(
            CourseSelectionParser.matchesGrabTarget(
                kch = "TY1001",
                courseName = "大学体育（羽毛球）",
                jxbmc = "(2026-2027-2)-TY1001-01",
                teacherNames = "李教练",
                scheduleTime = "星期二第3-4节{1-16周}",
                targetCode = "羽毛球",
                teacherFilters = listOf("王"),
                timeFilters = listOf("星期二")
            )
        )
    }

    @Test
    fun selectionModels_computedPropertiesAreAccurate() {
        val meta = SelectionRoundMeta(
            yearLabel = "2026-2027",
            termLabel = "2",
            roundName = "第1轮",
            startTime = "2026-12-08 07:00:00",
            endTime = "2026-12-14 23:59:55"
        )
        assertEquals("2026-2027学年 第2学期 · 第1轮", meta.semesterDisplay)
        assertEquals("26-12-08 07:00 ~ 26-12-14 23:59", meta.timeWindowCompact)

        val cls = SelectionTeachingClass(
            jxbId = "J1",
            doJxbId = "ENC_J1",
            kchId = "K1",
            kch = "CS101",
            courseName = "人工智能导论",
            jxbmc = "CS101-01",
            selectedCount = 48,
            capacity = 50
        )
        assertEquals(2, cls.remainingSeats)
        assertFalse(cls.isFull)
        assertTrue(cls.canSelectDirectly)
        assertEquals("48/50", cls.capacityText)
    }
}
