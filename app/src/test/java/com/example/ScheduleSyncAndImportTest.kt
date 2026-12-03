package com.example

import com.example.data.local.CourseEntity
import com.example.util.ScheduleAndExportUtils
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Robolectric unit tests verifying Android `org.json` round-trip serialization & import
 * (including `isManual` preservation, dual keys, top-level JSONArray, and metadata detection).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ScheduleSyncAndImportTest {

    @Test
    fun `json round trip preserves isManual dual keys and metadata`() {
        val official = CourseEntity(
            id = 1,
            year = 2026,
            term = 1,
            name = "高等数学A",
            teacher = "张教授",
            position = "3-101",
            day = 1,
            sectionsCsv = "1,2",
            weeksCsv = "1,2,3,4",
            weekType = "all",
            originalWeeks = "1-4周",
            isManual = false,
            syncId = "11111111-1111-4111-8111-111111111111",
            updatedAtMillis = 1730000000000L
        )
        val manual = CourseEntity(
            id = 2,
            year = 2026,
            term = 1,
            name = "自定义研讨",
            teacher = "李老师",
            position = "软件楼303",
            day = 3,
            sectionsCsv = "5,6",
            weeksCsv = "1,3,5",
            weekType = "odd",
            originalWeeks = "1-5周(单)",
            isManual = true,
            syncId = "22222222-2222-4222-8222-222222222222",
            updatedAtMillis = 1730000005000L
        )

        val json = ScheduleAndExportUtils.buildScheduleJsonContent(listOf(official, manual), 2026, 1)
        val root = JSONObject(json)
        val arr = root.getJSONArray("courses")
        assertEquals(2, arr.length())
        assertEquals("1,2", arr.getJSONObject(0).getString("sections"))
        assertEquals("1,2", arr.getJSONObject(0).getString("sectionsCsv"))
        assertEquals("1,2,3,4", arr.getJSONObject(0).getString("weeks"))
        assertEquals("1,2,3,4", arr.getJSONObject(0).getString("weeksCsv"))
        assertFalse(arr.getJSONObject(0).getBoolean("isManual"))
        assertTrue(arr.getJSONObject(1).getBoolean("isManual"))

        val parsed = ScheduleAndExportUtils.parseImportedScheduleJsonWithMeta(json, 2025, 2)
        assertEquals(2026, parsed.detectedYear)
        assertEquals(1, parsed.detectedTerm)
        assertEquals(2, parsed.courses.size)
        assertFalse(parsed.courses[0].isManual)
        assertTrue(parsed.courses[1].isManual)
        assertEquals("11111111-1111-4111-8111-111111111111", parsed.courses[0].syncId)
    }

    @Test
    fun `json parser accepts top level JSONArray without crashing`() {
        val rawArray = """
            [
              {
                "name": "大学物理",
                "teacher": "王老师",
                "position": "2-204",
                "day": 2,
                "sectionsCsv": "3,4",
                "weeksCsv": "1,2,3",
                "isManual": false
              }
            ]
        """.trimIndent()

        val result = ScheduleAndExportUtils.parseImportedScheduleJsonWithMeta(rawArray, 2026, 1)
        assertEquals(1, result.courses.size)
        assertEquals("大学物理", result.courses[0].name)
        assertEquals("3,4", result.courses[0].sectionsCsv)
        assertFalse(result.courses[0].isManual)
    }
}
