package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.data.local.CourseEntity
import java.text.Normalizer

// Unified Calm Campus Brand Accent
val BrandPrimary = Color(0xFF2B5CE6)
val BrandPrimaryDark = Color(0xFF5B86FF)

// Semantic Status Accents
val ProBlue = Color(0xFF2B5CE6)
val ProGreen = Color(0xFF16A34A)
val ProRed = Color(0xFFDC2626)
val ProOrange = Color(0xFFEA580C)
val ProPurple = Color(0xFF7C3AED)
val ProCyan = Color(0xFF0891B2)
val ProIndigo = Color(0xFF4F46E5)
val ProSky = Color(0xFF0284C7)

// Light Theme Surfaces
val LightBg = Color(0xFFF5F6FA)
val LightCard = Color(0xFFFFFFFF)
val LightCardSecondary = Color(0xFFEDF0F7)
val LightTextPrimary = Color(0xFF0F172A)
val LightTextSecondary = Color(0xFF475569)
val LightTextTertiary = Color(0xFF64748B)
val LightBorder = Color(0x160F172A)

// Dark Theme Surfaces
val DarkBg = Color(0xFF101318)
val DarkCard = Color(0xFF1B1F27)
val DarkCardSecondary = Color(0xFF262C37)
val DarkTextPrimary = Color(0xFFF8FAFC)
val DarkTextSecondary = Color(0xFFCBD5E1)
val DarkTextTertiary = Color(0xFF94A3B8)
val DarkBorder = Color(0x1EFFFFFF)

// Terminal Sheet Colors
val TerminalBg = Color(0xFF0F1117)
val TerminalBorder = Color(0xFF242834)
val TerminalTimestamp = Color(0xFF8B949E)

/**
 * 10-color Light/Dark adaptive Morandi course card palette aligned 1:1 with iOS indices 0..9.
 */
data class MorandiCourseStyle(
    val index: Int,
    val label: String,
    val lightBg: Color,
    val lightFg: Color,
    val darkBg: Color,
    val darkFg: Color,
    val accent: Color
) {
    fun bg(isDark: Boolean): Color = if (isDark) darkBg else lightBg
    fun fg(isDark: Boolean): Color = if (isDark) darkFg else lightFg
    fun border(isDark: Boolean): Color =
        if (isDark) accent.copy(alpha = 0.42f) else accent.copy(alpha = 0.34f)
}

val MorandiCoursePalette: List<MorandiCourseStyle> = listOf(
    MorandiCourseStyle(
        index = 0, label = "雾霭蓝",
        lightBg = Color(0xFFE3ECFA), lightFg = Color(0xFF1E3A6E),
        darkBg = Color(0xFF1F2D42), darkFg = Color(0xFFBDD4F8),
        accent = Color(0xFF5A86C8)
    ),
    MorandiCourseStyle(
        index = 1, label = "豆沙绿",
        lightBg = Color(0xFFE0F0EB), lightFg = Color(0xFF1B4B3F),
        darkBg = Color(0xFF1D3630), darkFg = Color(0xFFB3DDD0),
        accent = Color(0xFF4F9A84)
    ),
    MorandiCourseStyle(
        index = 2, label = "奶杏橘",
        lightBg = Color(0xFFF9EAD9), lightFg = Color(0xFF6B3E16),
        darkBg = Color(0xFF3E2D1D), darkFg = Color(0xFFF2CFA8),
        accent = Color(0xFFC98B52)
    ),
    MorandiCourseStyle(
        index = 3, label = "烟熏紫",
        lightBg = Color(0xFFECE5F8), lightFg = Color(0xFF422C6B),
        darkBg = Color(0xFF2E2540), darkFg = Color(0xFFD5C4F2),
        accent = Color(0xFF8B6EC0)
    ),
    MorandiCourseStyle(
        index = 4, label = "干枯玫瑰",
        lightBg = Color(0xFFF8E3E7), lightFg = Color(0xFF6E2534),
        darkBg = Color(0xFF3F2329), darkFg = Color(0xFFF1BEC8),
        accent = Color(0xFFC46A7B)
    ),
    MorandiCourseStyle(
        index = 5, label = "海盐青",
        lightBg = Color(0xFFDFF0F6), lightFg = Color(0xFF18495B),
        darkBg = Color(0xFF1B343E), darkFg = Color(0xFFB2DCEB),
        accent = Color(0xFF4D96B2)
    ),
    MorandiCourseStyle(
        index = 6, label = "灰靛蓝",
        lightBg = Color(0xFFE5E7FA), lightFg = Color(0xFF2A316E),
        darkBg = Color(0xFF242744), darkFg = Color(0xFFC5C9F7),
        accent = Color(0xFF6871C4)
    ),
    MorandiCourseStyle(
        index = 7, label = "苔藓绿",
        lightBg = Color(0xFFE8F1DF), lightFg = Color(0xFF354F1C),
        darkBg = Color(0xFF28371E), darkFg = Color(0xFFC8E0B1),
        accent = Color(0xFF779E54)
    ),
    MorandiCourseStyle(
        index = 8, label = "燕麦黄",
        lightBg = Color(0xFFF7F0D6), lightFg = Color(0xFF5F4A14),
        darkBg = Color(0xFF3A321C), darkFg = Color(0xFFEDE0A8),
        accent = Color(0xFFBD9E49)
    ),
    MorandiCourseStyle(
        index = 9, label = "丁香粉",
        lightBg = Color(0xFFF4E4F2), lightFg = Color(0xFF5D2656),
        darkBg = Color(0xFF392337), darkFg = Color(0xFFE8C0E3),
        accent = Color(0xFFB36DAB)
    )
)

fun morandiStyleAt(index: Int): MorandiCourseStyle {
    val size = MorandiCoursePalette.size
    val safe = ((index % size) + size) % size
    return MorandiCoursePalette[safe]
}

/**
 * Normalizes a course name for cross-platform matching & canonical keys:
 * strips decorative markers, full/half-width brackets, punctuation, and whitespace, then lowercases.
 */
fun normalizeCourseNameForMatch(name: String): String {
    val nfc = Normalizer.normalize(name, Normalizer.Form.NFC)
    return nfc
        .replace(Regex("[★○●◇◆☆□■△▲·•]"), "")
        .replace(Regex("[（(][^）)]*[）)]"), "")
        .replace(Regex("[\\s\\-_—–:：,，.。/／\\\\]+"), "")
        .trim()
        .lowercase()
}

/**
 * Canonical cross-platform key shared with iOS for grouping sibling slots & persisting color overrides.
 */
fun canonicalCourseKey(name: String, teacher: String): String {
    val normName = normalizeCourseNameForMatch(name)
    val cleanTeacher = Normalizer.normalize(teacher, Normalizer.Form.NFC)
        .trim()
        .takeIf { it.isNotEmpty() && it != "未知教师" }
        ?.lowercase()
        ?: ""
    return if (cleanTeacher.isNotEmpty()) "$normName|$cleanTeacher" else normName
}

fun pickCourseStyleIndex(key: String): Int {
    var hash = 0
    for (ch in key) {
        hash = ch.code + ((hash shl 5) - hash)
    }
    return (hash and 0x7FFFFFFF) % MorandiCoursePalette.size
}

/**
 * Graph-coloring assignment ensuring spatially adjacent courses on the timetable grid
 * (same day consecutive sections, or adjacent days overlapping sections) receive distinct
 * Morandi colors whenever possible, while strictly honoring user [overrides].
 */
fun assignNonAdjacentCourseStyles(
    courses: List<CourseEntity>,
    overrides: Map<String, Int> = emptyMap()
): Map<String, MorandiCourseStyle> {
    if (courses.isEmpty()) return emptyMap()
    val paletteSize = MorandiCoursePalette.size

    // Collect canonical keys and adjacency graph
    val keyByCourseId = mutableMapOf<Long, String>()
    val allKeys = LinkedHashSet<String>()
    val adjacency = mutableMapOf<String, MutableSet<String>>()

    for (c in courses) {
        val k = canonicalCourseKey(c.name, c.teacher)
        keyByCourseId[c.id] = k
        allKeys.add(k)
        adjacency.getOrPut(k) { mutableSetOf() }
    }

    val scheduled = courses.filter { !it.isPracticeCourse && it.day != null && it.sections.isNotEmpty() }
    for (i in scheduled.indices) {
        val a = scheduled[i]
        val ka = keyByCourseId[a.id] ?: continue
        val dayA = a.day ?: continue
        val minA = a.sections.first()
        val maxA = a.sections.last()
        val weeksA = a.weeks.toSet()

        for (j in i + 1 until scheduled.size) {
            val b = scheduled[j]
            val kb = keyByCourseId[b.id] ?: continue
            if (ka == kb) continue
            val dayB = b.day ?: continue
            val weeksB = b.weeks
            // Must share at least one week (or if weeks empty, assume shared)
            if (weeksA.isNotEmpty() && weeksB.isNotEmpty() && weeksB.none { it in weeksA }) continue

            val minB = b.sections.first()
            val maxB = b.sections.last()

            val sameDayTouch = dayA == dayB && (minA <= maxB + 1 && minB <= maxA + 1)
            val adjDayOverlap = kotlin.math.abs(dayA - dayB) == 1 && (minA <= maxB && minB <= maxA)
            if (sameDayTouch || adjDayOverlap) {
                adjacency.getOrPut(ka) { mutableSetOf() }.add(kb)
                adjacency.getOrPut(kb) { mutableSetOf() }.add(ka)
            }
        }
    }

    val assigned = mutableMapOf<String, Int>()

    // 1. Lock explicit user overrides first
    for (k in allKeys) {
        val ov = overrides[k]
        if (ov != null && ov in 0 until paletteSize) {
            assigned[k] = ov
        }
    }

    // 2. Greedy DSATUR-like ordering: highest degree first, deterministic tie-break by key
    val remaining = allKeys
        .filter { !assigned.containsKey(it) }
        .sortedWith(compareByDescending<String> { adjacency[it]?.size ?: 0 }.thenBy { it })

    for (k in remaining) {
        val usedByNeighbors = adjacency[k].orEmpty().mapNotNull { assigned[it] }.toSet()
        val preferred = pickCourseStyleIndex(k)
        var chosen = preferred
        if (chosen in usedByNeighbors) {
            for (step in 1 until paletteSize) {
                val cand = (preferred + step) % paletteSize
                if (cand !in usedByNeighbors) {
                    chosen = cand
                    break
                }
            }
        }
        assigned[k] = chosen
    }

    return assigned.mapValues { (_, idx) -> morandiStyleAt(idx) }
}

// Legacy convenience color helper preserved for any non-timetable accents
val CourseCardPalette = MorandiCoursePalette.map { it.accent }

fun pickCourseColor(courseName: String): Color {
    return morandiStyleAt(pickCourseStyleIndex(normalizeCourseNameForMatch(courseName))).accent
}
