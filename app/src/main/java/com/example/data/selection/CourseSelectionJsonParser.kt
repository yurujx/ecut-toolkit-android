package com.example.data.selection

import org.json.JSONArray
import org.json.JSONObject

data class SelectionSnapshotResult(
    val meta: SelectionRoundMeta,
    val tabs: List<SelectionTabItem>,
    val courses: List<SelectionCourseGroup>,
    val chosen: List<ChosenCourseItem>,
    val notice: String,
    val sessionExpired: Boolean = false,
    val isAppendPage: Boolean = false
)

/**
 * Parses Android WebView JS bridge JSON payloads for Zhengfang V-9.0 course selection.
 */
object CourseSelectionJsonParser {

    fun parseSnapshot(jsonStr: String): SelectionSnapshotResult {
        val root = JSONObject(jsonStr)
        val notice = root.optString("notice").trim()
        val sessionExpired = root.optBoolean("sessionExpired", false)
        val isAppendPage = root.optBoolean("isAppendPage", false)

        val metaObj = root.optJSONObject("meta") ?: JSONObject()
        val meta = SelectionRoundMeta(
            xkxnm = metaObj.optString("xkxnm").trim(),
            xkxqm = metaObj.optString("xkxqm").trim(),
            yearLabel = metaObj.optString("xkxnmc").trim(),
            termLabel = metaObj.optString("xkxqmc").trim(),
            roundCode = metaObj.optString("xklc").trim(),
            roundName = metaObj.optString("xklcmc").trim(),
            startTime = metaObj.optString("xkkssj").trim(),
            endTime = metaObj.optString("xkjssj").trim(),
            isSelectable = metaObj.optString("iskxk") == "1",
            isInWindow = metaObj.optString("isinxksj") == "1",
            allowDrop = metaObj.optString("sfktk") == "1",
            isForbidden = metaObj.optString("jzxkf") == "1",
            selectedCredits = metaObj.optString("yxxfs").ifBlank { metaObj.optString("zxfs").ifBlank { "0" } },
            maxCredits = metaObj.optString("xkzgxf").trim(),
            minCredits = metaObj.optString("minCredits").ifBlank { "0" },
            selectedCount = metaObj.optInt("selectedCount", 0),
            currentTabCode = metaObj.optString("kklxdm").trim(),
            currentTabName = metaObj.optString("kklxmc").trim(),
            currentXkkzId = metaObj.optString("xkkz_id").trim(),
            studentCampusId = metaObj.optString("xqh_id").trim(),
            crossCampusPromptEnabled = metaObj.optString("kxqxktskg") == "1" && metaObj.optString("sfkxq") == "1",
            defaultGradeFilterLabel = metaObj.optString("defaultGradeFilter").trim(),
            hasMore = root.optBoolean("hasMore", false),
            loadedPageEnd = root.optInt("loadedPageEnd", 0)
        )

        val tabs = mutableListOf<SelectionTabItem>()
        val tabArr = root.optJSONArray("tabs") ?: JSONArray()
        for (i in 0 until tabArr.length()) {
            val t = tabArr.optJSONObject(i) ?: continue
            val onclickArgs = CourseSelectionParser.parseQueryCourseOnclick(t.optString("onclick"))
            val kklxdm = t.optString("kklxdm").ifBlank { onclickArgs.getOrNull(0).orEmpty() }
            val xkkzId = t.optString("xkkzId").ifBlank { onclickArgs.getOrNull(1).orEmpty() }
            val njdmId = t.optString("njdmId").ifBlank { onclickArgs.getOrNull(2).orEmpty() }
            val zyhId = t.optString("zyhId").ifBlank { onclickArgs.getOrNull(3).orEmpty() }
            val xkkzXh = t.optString("xkkzXh").ifBlank { onclickArgs.getOrNull(4).orEmpty() }
            tabs.add(
                SelectionTabItem(
                    index = t.optInt("index", i),
                    name = t.optString("name").ifBlank { "类别${i + 1}" },
                    kklxdm = kklxdm,
                    xkkzId = xkkzId,
                    njdmId = njdmId,
                    zyhId = zyhId,
                    xkkzXh = xkkzXh,
                    isActive = t.optBoolean("active", false)
                )
            )
        }

        val chosen = parseChosenArray(root.optJSONArray("chosen"))
        val chosenKchIds = chosen.map { it.kchId }.toSet()

        val courses = mutableListOf<SelectionCourseGroup>()
        val cArr = root.optJSONArray("courses") ?: JSONArray()
        for (i in 0 until cArr.length()) {
            val c = cArr.optJSONObject(i) ?: continue
            val kchId = c.optString("kchId").trim()
            if (kchId.isEmpty()) continue
            val skeletons = mutableListOf<SelectionClassSkeleton>()
            val sArr = c.optJSONArray("skeletonClasses") ?: JSONArray()
            for (j in 0 until sArr.length()) {
                val s = sArr.optJSONObject(j) ?: continue
                val jxbId = s.optString("jxbId").trim()
                if (jxbId.isEmpty()) continue
                skeletons.add(
                    SelectionClassSkeleton(
                        jxbId = jxbId,
                        jxbmc = s.optString("jxbmc").trim(),
                        jxbzls = s.optString("jxbzls").toIntOrNull() ?: s.optInt("jxbzls", 1),
                        selectedCount = s.optString("yxzrs").toIntOrNull() ?: s.optInt("yxzrs", 0),
                        kklxdm = s.optString("kklxdm").trim(),
                        jxbzb = s.optString("jxbzb").trim()
                    )
                )
            }
            courses.add(
                SelectionCourseGroup(
                    kchId = kchId,
                    kch = c.optString("kch").trim(),
                    name = c.optString("name").trim().ifBlank { kchId },
                    credit = c.optString("credit").trim(),
                    kklxdm = c.optString("kklxdm").trim(),
                    cxbj = c.optString("cxbj", "0").trim(),
                    fxbj = c.optString("fxbj", "0").trim(),
                    xxkbj = c.optString("xxkbj", "0").trim(),
                    isRecommended = c.optString("sftj") == "1",
                    isSelected = kchId in chosenKchIds,
                    skeletonClasses = skeletons
                )
            )
        }

        val resolvedMeta = meta.copy(
            selectedCount = if (chosen.isNotEmpty()) chosen.map { it.kchId }.distinct().size else meta.selectedCount
        )

        return SelectionSnapshotResult(
            meta = resolvedMeta,
            tabs = tabs,
            courses = courses,
            chosen = chosen,
            notice = notice,
            sessionExpired = sessionExpired,
            isAppendPage = isAppendPage
        )
    }

    fun parseChosenArray(arr: JSONArray?): List<ChosenCourseItem> {
        if (arr == null) return emptyList()
        val out = mutableListOf<ChosenCourseItem>()
        val seenJxb = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val jxbId = o.optString("jxb_id").trim()
            if (jxbId.isEmpty() || !seenJxb.add(jxbId)) continue
            val (tNames, tTitles) = CourseSelectionParser.parseJsxx(o.optString("jsxx"))
            val yxzrs = o.optString("yxzrs").toIntOrNull() ?: o.optInt("yxzrs", 0)
            val tktjrs = o.optString("tktjrs").toIntOrNull() ?: o.optInt("tktjrs", 0)
            val zckz = o.optString("zckz")
            val bdzcbj = o.optString("bdzcbj")
            val zcxkbj = !(zckz == "1" && bdzcbj != "2" && bdzcbj != "3")
            val sfxkbj = o.optString("sfxkbj") == "1" || o.optString("bhbcyxkjxb") == "1"
            val canDrop = (o.optString("sfktk") == "1" || o.optString("zntgpk") == "1") &&
                yxzrs > tktjrs &&
                o.optString("isInxksj") == "1" &&
                sfxkbj &&
                zcxkbj

            out.add(
                ChosenCourseItem(
                    kchId = o.optString("kch_id").trim(),
                    tKchId = o.optString("t_kch_id").ifBlank { o.optString("kch_id") }.trim(),
                    kch = o.optString("kch").trim(),
                    name = o.optString("kcmc").trim(),
                    credit = o.optString("xf").ifBlank { o.optString("jxbxf") }.trim(),
                    jxbId = jxbId,
                    doJxbId = o.optString("do_jxb_id").trim(),
                    jxbmc = o.optString("jxbmc").trim(),
                    jxbzls = o.optString("jxbzls").toIntOrNull() ?: o.optInt("jxbzls", 1),
                    teacherNames = tNames,
                    teacherTitles = tTitles,
                    scheduleTime = CourseSelectionParser.cleanHtmlText(o.optString("sksj")),
                    location = CourseSelectionParser.cleanHtmlText(o.optString("jxdd")),
                    isConfirmedSelected = o.optString("sxbj") == "1",
                    isSelfSelected = o.optString("zixf") == "1",
                    canDrop = canDrop,
                    xkkzId = o.optString("xkkz_id").trim(),
                    kklxdm = o.optString("kklxdm").trim(),
                    cxbj = o.optString("cxbj", "0").trim(),
                    selectedCount = yxzrs
                )
            )
        }
        return out
    }

    fun parseCourseDetails(
        jsonStr: String,
        group: SelectionCourseGroup,
        chosenMap: Map<String, ChosenCourseItem>,
        studentCampusId: String,
        crossCampusPromptEnabled: Boolean
    ): Pair<List<SelectionTeachingClass>, Boolean> {
        val root = JSONObject(jsonStr)
        if (root.optBoolean("sessionExpired", false)) {
            return emptyList<SelectionTeachingClass>() to true
        }
        val arr = root.optJSONArray("items") ?: JSONArray()
        val skeletonById = group.skeletonClasses.associateBy { it.jxbId }
        val result = mutableListOf<SelectionTeachingClass>()

        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val jxbId = o.optString("jxb_id").trim()
            if (jxbId.isEmpty()) continue
            val sk = skeletonById[jxbId]
            val (tNames, tTitles) = CourseSelectionParser.parseJsxx(o.optString("jsxx"))
            val chosenItem = chosenMap[jxbId]
            val campusId = o.optString("xqh_id").trim()
            val isCrossCampus = crossCampusPromptEnabled &&
                studentCampusId.isNotBlank() &&
                campusId.isNotBlank() &&
                campusId != studentCampusId

            result.add(
                SelectionTeachingClass(
                    jxbId = jxbId,
                    doJxbId = o.optString("do_jxb_id").trim(),
                    kchId = group.kchId,
                    kch = group.kch,
                    courseName = group.name,
                    jxbmc = o.optString("jxbmc").ifBlank { sk?.jxbmc.orEmpty() }.ifBlank { jxbId },
                    jxbzls = sk?.jxbzls ?: (o.optString("jxbzls").toIntOrNull() ?: 1),
                    teacherNames = tNames,
                    teacherTitles = tTitles,
                    scheduleTime = CourseSelectionParser.cleanHtmlText(o.optString("sksj")),
                    location = CourseSelectionParser.cleanHtmlText(o.optString("jxdd")),
                    credit = o.optString("xf").ifBlank { group.credit }.trim(),
                    selectedCount = o.optString("yxzrs").toIntOrNull()
                        ?: o.optInt("yxzrs", sk?.selectedCount ?: 0),
                    capacity = o.optString("jxbrl").toIntOrNull() ?: o.optInt("jxbrl", 0),
                    remark = CourseSelectionParser.cleanHtmlText(o.optString("xkbz")),
                    teachingMode = o.optString("jxms").trim(),
                    courseCategory = o.optString("kclbmc").trim(),
                    courseNature = o.optString("kcxzmc").trim(),
                    courseBelong = o.optString("kcgsmc").trim(),
                    department = o.optString("kkxymc").trim(),
                    campusName = o.optString("xqumc").trim(),
                    campusId = campusId,
                    classComposition = o.optString("jxbzc").trim(),
                    cxbj = group.cxbj,
                    xxkbj = group.xxkbj,
                    kklxdm = sk?.kklxdm?.ifBlank { group.kklxdm } ?: group.kklxdm,
                    isSelected = chosenItem != null,
                    canDrop = chosenItem?.canDrop ?: false,
                    isCrossCampus = isCrossCampus
                )
            )
        }
        return result to false
    }
}
