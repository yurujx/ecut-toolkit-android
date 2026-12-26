package com.example.data.local

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class PingjiaoStats(
    val unrated: Int = 0,
    val saved: Int = 0,
    val submitted: Int = 0
)

enum class PingjiaoFilter(val label: String) {
    PENDING("待评"),
    SUBMITTED("已提交"),
    ALL("全部")
}

enum class PingjiaoFillPreset(val label: String) {
    ANTI_SAME_SCORE("防同分优选"),
    ALL_EXCELLENT("全优 (100分)"),
    TEXT_ONLY("仅填评语")
}

data class PingjiaoFormOption(
    val value: String,
    val label: String,
    val score: Double,
    val pfdjdmxmbId: String = "",
    val pfdjdmbId: String = ""
)

data class PingjiaoQuestion(
    val index: Int,
    val title: String,
    val categoryTitle: String,
    val radioName: String,
    val weight: Double,
    val options: List<PingjiaoFormOption>,
    val selectedOptionIndex: Int = -1
) {
    val selectedOption: PingjiaoFormOption?
        get() = options.getOrNull(selectedOptionIndex)
}

data class PingjiaoFormDetail(
    val courseId: String,
    val courseName: String,
    val teacherName: String,
    val isSubmitted: Boolean,
    val commentFieldName: String = "py",
    val comment: String = "",
    val questions: List<PingjiaoQuestion> = emptyList(),
    val hiddenFields: Map<String, String> = emptyMap(),
    val warningMessage: String = ""
) {
    /**
     * Computes estimated total score based on question weights (if present and positive)
     * or unweighted average across answered questions.
     */
    val estimatedScore: Double?
        get() {
            val answered = questions.filter { it.selectedOption != null }
            if (answered.isEmpty()) return null
            val weightSum = questions.sumOf { if (it.weight > 0.0) it.weight else 0.0 }
            return if (weightSum > 0.0) {
                val weighted = answered.sumOf { q ->
                    val w = if (q.weight > 0.0) q.weight else 0.0
                    (q.selectedOption?.score ?: 0.0) * w
                }
                if (weightSum <= 1.05) weighted else (weighted / weightSum)
            } else {
                answered.mapNotNull { it.selectedOption?.score }.average()
            }
        }

    val allQuestionsAnswered: Boolean
        get() = questions.isNotEmpty() && questions.all { it.selectedOptionIndex in it.options.indices }
}

/**
 * Pure-Kotlin parser & form fill helper for Zhengfang `N401605` teaching evaluation APIs.
 */
object PingjiaoProtocolParser {

    /**
     * Parses `{ items: [...], stats: { wpgs, bcgs, tjgs } }` or raw JSON array returned by
     * `xspj_cxXspjIndex.html?doType=query&gnmkdm=N401605` / DOM fallback.
     */
    fun parseListAndStats(jsonStr: String): Pair<List<PingjiaoCourseItem>, PingjiaoStats> {
        val trimmed = jsonStr.trim()
        val itemsArr: JSONArray
        var statsObj: JSONObject? = null
        if (trimmed.startsWith("[")) {
            itemsArr = JSONArray(trimmed)
        } else {
            val root = JSONObject(trimmed)
            itemsArr = root.optJSONArray("items")
                ?: root.optJSONArray("rows")
                ?: root.optJSONArray("list")
                ?: JSONArray()
            statsObj = root.optJSONObject("stats")
        }

        val out = mutableListOf<PingjiaoCourseItem>()
        for (i in 0 until itemsArr.length()) {
            val obj = itemsArr.optJSONObject(i) ?: continue
            val jxbId = obj.optString("jxb_id").ifBlank { obj.optString("jxbId") }.trim()
            val jghId = obj.optString("jgh_id").ifBlank { obj.optString("jghId") }.trim()
            val kchId = obj.optString("kch_id").ifBlank { obj.optString("kchId") }.trim()
            val xsdm = obj.optString("xsdm").trim()
            val pjmbmcbId = obj.optString("pjmbmcb_id").ifBlank { obj.optString("pjmbmcbId") }.trim()
            val sfcjlrjs = obj.optString("sfcjlrjs").ifBlank { "1" }.trim()

            val compositeId = when {
                jxbId.isNotEmpty() && jghId.isNotEmpty() -> "${jxbId}_${jghId}"
                jxbId.isNotEmpty() -> jxbId
                else -> obj.optString("id").ifBlank { "row_$i" }
            }

            val courseName = obj.optString("kcmc")
                .ifBlank { obj.optString("courseName") }
                .trim()
            if (courseName.isEmpty()) continue

            val teacherName = obj.optString("jzgmc")
                .ifBlank { obj.optString("teacherName") }
                .ifBlank { obj.optString("xm") }
                .trim()
                .ifEmpty { "授课教师" }

            val category = obj.optString("pjlxmc")
                .ifBlank { obj.optString("category") }
                .ifBlank { obj.optString("kcxzmc") }
                .trim()
                .ifEmpty { "学生评价" }

            val rawTjzt = obj.optString("tjzt").trim()
            val rawStatus = obj.optString("tjztmc")
                .ifBlank { obj.optString("pjztmc") }
                .ifBlank { obj.optString("status") }
                .trim()

            val resolvedStatus = when {
                rawStatus.isNotEmpty() -> rawStatus
                rawTjzt == "1" -> "已提交"
                rawTjzt == "0" -> "未提交"
                else -> "未评"
            }
            val resolvedTjzt = when {
                rawTjzt.isNotEmpty() -> rawTjzt
                resolvedStatus.contains("已提交") -> "1"
                else -> "0"
            }

            out.add(
                PingjiaoCourseItem(
                    id = compositeId,
                    courseName = courseName,
                    teacherName = teacherName,
                    courseCategory = category,
                    status = resolvedStatus,
                    questionCount = obj.optInt("questionCount", 0),
                    jxbId = jxbId,
                    kchId = kchId,
                    jghId = jghId,
                    xsdm = xsdm,
                    pjmbmcbId = pjmbmcbId,
                    tjzt = resolvedTjzt,
                    sfcjlrjs = sfcjlrjs
                )
            )
        }

        val stats = if (statsObj != null) {
            PingjiaoStats(
                unrated = statsObj.optInt("wpgs", out.count { it.status == "未评" }),
                saved = statsObj.optInt("bcgs", out.count { it.isSaved }),
                submitted = statsObj.optInt("tjgs", out.count { it.isSubmitted })
            )
        } else {
            PingjiaoStats(
                unrated = out.count { !it.isSubmitted && !it.isSaved },
                saved = out.count { it.isSaved },
                submitted = out.count { it.isSubmitted }
            )
        }
        return out to stats
    }

    /**
     * Parses structured questionnaire JSON extracted from `xspj_cxXspjDisplay.html`.
     */
    fun parseFormDetail(jsonStr: String, fallbackItem: PingjiaoCourseItem?): PingjiaoFormDetail {
        val root = JSONObject(jsonStr)
        val hiddenFields = LinkedHashMap<String, String>()
        root.optJSONObject("hiddenFields")?.let { hf ->
            val keys = hf.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                hiddenFields[k] = hf.optString(k, "")
            }
        }

        val qArr = root.optJSONArray("questions") ?: JSONArray()
        val questions = mutableListOf<PingjiaoQuestion>()
        for (i in 0 until qArr.length()) {
            val qObj = qArr.optJSONObject(i) ?: continue
            val oArr = qObj.optJSONArray("options") ?: JSONArray()
            val options = mutableListOf<PingjiaoFormOption>()
            for (j in 0 until oArr.length()) {
                val oObj = oArr.optJSONObject(j) ?: continue
                options.add(
                    PingjiaoFormOption(
                        value = oObj.optString("value"),
                        label = oObj.optString("label").ifBlank { "选项${j + 1}" },
                        score = oObj.optDouble("score", 0.0).takeIf { it.isFinite() } ?: 0.0,
                        pfdjdmxmbId = oObj.optString("pfdjdmxmbId"),
                        pfdjdmbId = oObj.optString("pfdjdmbId")
                    )
                )
            }
            if (options.isEmpty()) continue
            questions.add(
                PingjiaoQuestion(
                    index = i,
                    title = qObj.optString("title").ifBlank { "评价指标 ${i + 1}" },
                    categoryTitle = qObj.optString("categoryTitle").trim(),
                    radioName = qObj.optString("radioName").ifBlank { "q_$i" },
                    weight = qObj.optDouble("weight", 0.0).takeIf { it.isFinite() } ?: 0.0,
                    options = options,
                    selectedOptionIndex = qObj.optInt("selectedIndex", -1)
                )
            )
        }

        return PingjiaoFormDetail(
            courseId = root.optString("courseId").ifBlank { fallbackItem?.id.orEmpty() },
            courseName = root.optString("courseName").ifBlank { fallbackItem?.courseName.orEmpty() },
            teacherName = root.optString("teacherName").ifBlank { fallbackItem?.teacherName.orEmpty() },
            isSubmitted = root.optBoolean("isSubmitted", fallbackItem?.isSubmitted ?: false),
            commentFieldName = root.optString("commentFieldName").ifBlank { "py" },
            comment = root.optString("comment", ""),
            questions = questions,
            hiddenFields = hiddenFields,
            warningMessage = root.optString("warningMessage", "")
        )
    }

    /**
     * Applies a fill preset to [form]. When [preset] is `ANTI_SAME_SCORE` and there are `>= 2`
     * questions (`xzgs >= 2`), automatically downgrades the lowest-weight (or last) question with
     * at least 2 options from index 0 to index 1 so Zhengfang's anti-same-score check passes.
     */
    fun applyFillPreset(
        form: PingjiaoFormDetail,
        preset: PingjiaoFillPreset,
        praiseText: String
    ): PingjiaoFormDetail {
        if (preset == PingjiaoFillPreset.TEXT_ONLY) {
            return form.copy(comment = praiseText)
        }
        val questions = form.questions
        val downgradeIdx = if (preset == PingjiaoFillPreset.ANTI_SAME_SCORE && questions.size >= 2) {
            questions
                .withIndex()
                .filter { it.value.options.size >= 2 }
                .minByOrNull { (_, q) -> if (q.weight > 0.0) q.weight else Double.MAX_VALUE }
                ?.index
                ?: (questions.lastIndex)
        } else {
            -1
        }
        val updated = questions.mapIndexed { idx, q ->
            val targetIdx = if (idx == downgradeIdx && q.options.size >= 2) 1 else 0
            q.copy(selectedOptionIndex = targetIdx.coerceIn(0, (q.options.size - 1).coerceAtLeast(0)))
        }
        return form.copy(
            questions = updated,
            comment = praiseText.ifBlank { form.comment }
        )
    }

    fun formatEstimatedScore(score: Double?): String {
        if (score == null || !score.isFinite()) return "--"
        return String.format(Locale.US, "%.1f", score)
    }
}
