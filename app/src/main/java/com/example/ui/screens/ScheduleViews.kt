package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CourseEntity
import com.example.data.local.CourseReminderEntity
import com.example.ui.theme.MorandiCoursePalette
import com.example.ui.theme.MorandiCourseStyle
import com.example.ui.theme.ProGreen
import com.example.ui.theme.ProOrange
import com.example.ui.theme.ProRed
import com.example.ui.theme.canonicalCourseKey
import com.example.ui.theme.morandiStyleAt
import com.example.ui.theme.pickCourseStyleIndex
import com.example.util.ScheduleAndExportUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Full-width, fit-to-screen weekly timetable grid with ZERO horizontal scrolling.
 * - Adaptive 10-color Morandi Light/Dark palette with non-adjacent graph coloring.
 * - Exact per-slot reminder bell indicator ([highlightedCourseIds]) and day-header orange dot ([daysWithReminders]).
 * - Auto-expands to 12 sections when late evening courses, late evening reminders, or evening clock >= 20:40.
 * - Draws live current-time indicator on today's column.
 */
@Composable
fun WeekTimetableGrid(
    weekCourses: List<CourseEntity>,
    dayDates: List<Pair<String, Boolean>>,
    showWeekend: Boolean,
    fontScale: Float,
    courseStyles: Map<String, MorandiCourseStyle> = emptyMap(),
    highlightedCourseIds: Set<Long> = emptySet(),
    daysWithReminders: Set<Int> = emptySet(),
    forceExpandTo12Sections: Boolean = false,
    onCourseClick: (CourseEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val primary = MaterialTheme.colorScheme.primary
    val hasWeekendClass = remember(weekCourses) { weekCourses.any { (it.day ?: 0) >= 6 } }
    val dayCount = if (showWeekend || hasWeekendClass) 7 else 5
    val dayLabels = listOf("一", "二", "三", "四", "五", "六", "日")

    val maxSection = remember(weekCourses, forceExpandTo12Sections) {
        val highest = weekCourses.flatMap { it.sections }.maxOrNull() ?: 8
        if (highest > 10 || forceExpandTo12Sections) 12 else 10
    }

    val monthLabel = remember(dayDates) {
        val first = dayDates.firstOrNull()?.first ?: ""
        val m = first.substringBefore("/", "")
        if (m.isNotEmpty()) "${m}月" else ""
    }

    val clampedScale = fontScale.coerceIn(0.85f, 1.35f)
    val slotHeight = 62.dp * clampedScale.coerceIn(0.92f, 1.28f)
    val totalGridHeight = slotHeight * maxSection
    val timeRailWidth = 38.dp

    val gridLineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val periodBreakColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.9f)
    val columnLineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)

    val nowFraction = remember(maxSection) { computeCurrentSectionPosition(maxSection) }

    Column(modifier = modifier.fillMaxSize()) {
        // Sticky Day Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 2.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.width(timeRailWidth),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = monthLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            for (idx in 0 until dayCount) {
                val (dateStr, isToday) = dayDates.getOrElse(idx) { "" to false }
                val shortDate = dateStr.substringAfter("/", dateStr)
                val hasDayReminder = (idx + 1) in daysWithReminders
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 1.5.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isToday) primary else Color.Transparent)
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(1.5.dp)
                ) {
                    Text(
                        text = dayLabels[idx],
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isToday) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isToday) "今天" else shortDate,
                        fontSize = 10.sp,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                        color = if (isToday) Color.White.copy(alpha = 0.92f) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Box(
                        modifier = Modifier
                            .size(4.5.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    !hasDayReminder -> Color.Transparent
                                    isToday -> Color.White
                                    else -> ProOrange
                                }
                            )
                    )
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)

        // Vertically Scrollable Full-Width Timetable Body
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 2.dp, vertical = 4.dp)
        ) {
            // Left Section Rail
            Column(
                modifier = Modifier
                    .width(timeRailWidth)
                    .height(totalGridHeight)
                    .drawBehind {
                        val dash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                        for (sec in 1 until maxSection) {
                            val y = (size.height / maxSection) * sec
                            val isPeriodBreak = sec == 4 || sec == 8
                            drawLine(
                                color = if (isPeriodBreak) periodBreakColor else gridLineColor,
                                start = Offset(4.dp.toPx(), y),
                                end = Offset(size.width, y),
                                strokeWidth = if (isPeriodBreak) 1.2.dp.toPx() else 0.5.dp.toPx(),
                                pathEffect = if (isPeriodBreak) null else dash
                            )
                        }
                    }
            ) {
                for (sec in 1..maxSection) {
                    val secInfo = ScheduleAndExportUtils.SECTIONS.getOrNull(sec - 1)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(slotHeight)
                            .padding(vertical = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = secInfo?.startTime ?: "",
                            fontSize = 8.5.sp,
                            lineHeight = 9.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            maxLines = 1
                        )
                        Text(
                            text = "$sec",
                            fontSize = 12.5.sp,
                            lineHeight = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = secInfo?.endTime ?: "",
                            fontSize = 8.5.sp,
                            lineHeight = 9.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            maxLines = 1
                        )
                    }
                }
            }

            // Right Day Columns
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(totalGridHeight)
                    .drawBehind {
                        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        for (sec in 1 until maxSection) {
                            val y = (size.height / maxSection) * sec
                            val isPeriodBreak = sec == 4 || sec == 8
                            drawLine(
                                color = if (isPeriodBreak) periodBreakColor else gridLineColor,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = if (isPeriodBreak) 1.2.dp.toPx() else 0.5.dp.toPx(),
                                pathEffect = if (isPeriodBreak) null else dash
                            )
                        }
                        for (col in 1 until dayCount) {
                            val x = (size.width / dayCount) * col
                            drawLine(
                                color = columnLineColor,
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = 0.5.dp.toPx()
                            )
                        }
                    }
            ) {
                for (day in 1..dayCount) {
                    val isToday = dayDates.getOrNull(day - 1)?.second == true
                    val dayCourses = remember(weekCourses, day) {
                        weekCourses
                            .filter { it.day == day && it.sections.isNotEmpty() }
                            .sortedBy { it.sections.first() }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(if (isToday) primary.copy(alpha = 0.04f) else Color.Transparent)
                    ) {
                        val titleSp = ((if (dayCount == 5) 12.5f else 11.2f) * clampedScale).sp
                        val titleLineSp = ((if (dayCount == 5) 15.0f else 13.5f) * clampedScale).sp
                        val roomSp = ((if (dayCount == 5) 10.5f else 9.5f) * clampedScale).sp
                        val roomLineSp = ((if (dayCount == 5) 12.5f else 11.2f) * clampedScale).sp
                        val teacherSp = ((if (dayCount == 5) 10.0f else 9.0f) * clampedScale).sp

                        dayCourses.forEach { course ->
                            val startSec = (course.sections.firstOrNull() ?: 1).coerceIn(1, maxSection)
                            val endSec = (course.sections.lastOrNull() ?: startSec).coerceIn(startSec, maxSection)
                            val span = (endSec - startSec + 1).coerceAtLeast(1)
                            val key = canonicalCourseKey(course.name, course.teacher)
                            val style = courseStyles[key] ?: morandiStyleAt(pickCourseStyleIndex(key))
                            val bg = style.bg(isDark)
                            val fg = style.fg(isDark)
                            val borderColor = style.border(isDark)
                            val hasReminder = course.id in highlightedCourseIds

                            val blockTop = slotHeight * (startSec - 1) + 1.5.dp
                            val blockHeight = slotHeight * span - 3.dp
                            val showTeacher = (span >= 2 || dayCount == 5) &&
                                course.teacher.isNotBlank() &&
                                course.teacher != "未知教师"

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 1.5.dp)
                                    .offset(y = blockTop)
                                    .height(blockHeight)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onCourseClick(course) },
                                shape = RoundedCornerShape(8.dp),
                                color = bg,
                                border = BorderStroke(0.75.dp, borderColor)
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 4.dp, vertical = 4.5.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = course.cleanName,
                                            fontSize = titleSp,
                                            lineHeight = titleLineSp,
                                            fontWeight = FontWeight.Bold,
                                            color = fg,
                                            maxLines = if (span >= 3) 4 else if (span == 2) 3 else 2,
                                            overflow = TextOverflow.Ellipsis
                                        )

                                        Column(verticalArrangement = Arrangement.spacedBy(1.5.dp)) {
                                            if (course.position.isNotBlank() && course.position != "未指定地点") {
                                                Text(
                                                    text = "@${course.position}",
                                                    fontSize = roomSp,
                                                    lineHeight = roomLineSp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = fg.copy(alpha = 0.88f),
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (showTeacher) {
                                                Text(
                                                    text = course.teacher,
                                                    fontSize = teacherSp,
                                                    lineHeight = (teacherSp.value + 1.8f).sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = fg.copy(alpha = 0.72f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }

                                    // Exact slot reminder bell badge
                                    if (hasReminder) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(3.dp)
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(ProOrange),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.NotificationsActive,
                                                contentDescription = "有课程作业提醒",
                                                tint = Color.White,
                                                modifier = Modifier.size(9.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Live current-time indicator line on Today's column
                        if (isToday && nowFraction != null) {
                            val indicatorY = totalGridHeight * nowFraction
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset(y = indicatorY - 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(ProRed)
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(1.5.dp)
                                        .background(ProRed.copy(alpha = 0.85f))
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun computeCurrentSectionPosition(maxSection: Int): Float? {
    val now = Calendar.getInstance()
    val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
    val sections = ScheduleAndExportUtils.SECTIONS.take(maxSection)
    if (sections.isEmpty()) return null

    fun parseMin(hhmm: String): Int {
        val parts = hhmm.split(":")
        return (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (parts.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    val firstStart = parseMin(sections.first().startTime)
    val lastEnd = parseMin(sections.last().endTime)
    if (nowMin < firstStart || nowMin > lastEnd) return null

    for (i in sections.indices) {
        val sMin = parseMin(sections[i].startTime)
        val eMin = parseMin(sections[i].endTime)
        if (nowMin in sMin..eMin) {
            val within = (nowMin - sMin).toFloat() / (eMin - sMin).coerceAtLeast(1).toFloat()
            return ((i + within) / maxSection.toFloat()).coerceIn(0f, 1f)
        }
        if (i + 1 < sections.size) {
            val nextStart = parseMin(sections[i + 1].startTime)
            if (nowMin in (eMin + 1) until nextStart) {
                return ((i + 1).toFloat() / maxSection.toFloat()).coerceIn(0f, 1f)
            }
        }
    }
    return null
}

/**
 * Clean touch-friendly Day Schedule Card with Morandi palette, adjustable fontScale,
 * manual badge, and exact reminder indicator.
 */
@Composable
fun DayCourseCard(
    course: CourseEntity,
    fontScale: Float = 1.0f,
    style: MorandiCourseStyle? = null,
    hasReminder: Boolean = false,
    onClick: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val scale = fontScale.coerceIn(0.85f, 1.35f)
    val resolved = style ?: morandiStyleAt(pickCourseStyleIndex(canonicalCourseKey(course.name, course.teacher)))
    val accent = resolved.accent
    val fg = resolved.fg(isDark)
    val sortedSec = course.sections
    val sMin = sortedSec.firstOrNull() ?: 1
    val sMax = sortedSec.lastOrNull() ?: 2
    val sObj = ScheduleAndExportUtils.SECTIONS.getOrNull(sMin - 1)
    val eObj = ScheduleAndExportUtils.SECTIONS.getOrNull(sMax - 1)
    val secText = if (sMin == sMax) "第${sMin}节" else "第${sMin}-${sMax}节"
    val timeText = if (sObj != null && eObj != null) "${sObj.startTime}\n${eObj.endTime}" else "全天"

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.7.dp, resolved.border(isDark)),
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(accent)
            )
            Column(
                modifier = Modifier
                    .width(78.dp)
                    .background(resolved.bg(isDark).copy(alpha = 0.45f))
                    .padding(vertical = 14.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = secText,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = (13.5f * scale).sp,
                    color = fg
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = timeText,
                    fontSize = (11f * scale).sp,
                    lineHeight = (14.5f * scale).sp,
                    textAlign = TextAlign.Center,
                    color = fg.copy(alpha = 0.8f)
                )
            }
            Box(
                modifier = Modifier
                    .width(0.8.dp)
                    .fillMaxHeight()
                    .padding(vertical = 12.dp)
                    .background(MaterialTheme.colorScheme.outline)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = course.cleanName,
                        fontWeight = FontWeight.Bold,
                        fontSize = (15.5f * scale).sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (course.isManual) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(5.dp)
                        ) {
                            Text(
                                text = "手动",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                            )
                        }
                    }
                    if (hasReminder) {
                        Surface(
                            color = ProOrange.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = ProOrange, modifier = Modifier.size(11.dp))
                                Text("提醒", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ProOrange)
                            }
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                        Text(course.position, fontSize = (12.5f * scale).sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                        Text(course.teacher, fontSize = (12.5f * scale).sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    text = "周次：${course.originalWeeks}",
                    fontSize = (11.5f * scale).sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                )
            }
        }
    }
}

/**
 * Native Material 3 ModalBottomSheet showing:
 * - Pinned active reminders for the current week/day at TOP (tappable to edit)
 * - Full course details
 * - 10-color Morandi swatch picker (Auto + 0..9) persisted per canonicalCourseKey
 * - Sibling slots ("同名同师其他排课")
 * - Multi-scope Delete (single week / slot all weeks / all matching course+teacher slots)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseDetailBottomSheet(
    course: CourseEntity,
    currentWeek: Int,
    allSemesterCourses: List<CourseEntity> = emptyList(),
    selectedColorOverride: Int? = null,
    resolvedStyle: MorandiCourseStyle = morandiStyleAt(pickCourseStyleIndex(canonicalCourseKey(course.name, course.teacher))),
    pinnedActiveReminders: List<CourseReminderEntity> = emptyList(),
    otherReminders: List<CourseReminderEntity> = emptyList(),
    onSelectColorOverride: (Int?) -> Unit = {},
    onAddReminder: () -> Unit = {},
    onEditReminder: (CourseReminderEntity) -> Unit = {},
    onToggleReminderDone: (CourseReminderEntity) -> Unit = {},
    onDeleteReminder: (CourseReminderEntity) -> Unit = {},
    onEditCourse: (() -> Unit)? = null,
    onDeleteSingleWeek: (() -> Unit)? = null,
    onDeleteSlotAllWeeks: (() -> Unit)? = null,
    onDeleteAllMatchingTeacher: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accent = resolvedStyle.accent
    val primary = MaterialTheme.colorScheme.primary
    val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    val dayNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    val dayLabel = course.day?.let { dayNames.getOrNull(it - 1) } ?: "实践 / 实习课程"

    val sMin = course.sections.firstOrNull()
    val sMax = course.sections.lastOrNull()
    val timeDetail = if (sMin != null && sMax != null) {
        val sObj = ScheduleAndExportUtils.SECTIONS.getOrNull(sMin - 1)
        val eObj = ScheduleAndExportUtils.SECTIONS.getOrNull(sMax - 1)
        val range = if (sObj != null && eObj != null) " (${sObj.startTime} - ${eObj.endTime})" else ""
        val secTxt = if (sMin == sMax) "第${sMin}节" else "第${sMin}-${sMax}节"
        "$dayLabel · $secTxt$range"
    } else {
        "$dayLabel · 全天"
    }

    val siblingSlots = remember(course, allSemesterCourses) {
        val myKey = canonicalCourseKey(course.name, course.teacher)
        allSemesterCourses
            .filter { it.id != course.id && canonicalCourseKey(it.name, it.teacher) == myKey }
            .sortedWith(compareBy<CourseEntity> { it.day ?: 99 }.thenBy { it.sections.firstOrNull() ?: 99 })
    }

    val canDeleteSingleWeek = !course.isPracticeCourse &&
        course.weeks.contains(currentWeek) &&
        course.weeks.size > 1 &&
        onDeleteSingleWeek != null

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(13.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Text(
                        text = course.cleanName,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (course.isManual) {
                    Surface(
                        color = primary.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "手动课程",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = primary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Pinned Current-Week / Today Reminders at TOP of Detail Sheet
            if (pinnedActiveReminders.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = ProOrange.copy(alpha = if (isDark) 0.18f else 0.10f),
                    border = BorderStroke(0.8.dp, ProOrange.copy(alpha = 0.42f))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = ProOrange,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "本周待办提醒 (${pinnedActiveReminders.size}) · 点击编辑",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = ProOrange
                            )
                        }
                        pinnedActiveReminders.forEach { rem ->
                            CourseDetailReminderRow(
                                rem = rem,
                                fmt = fmt,
                                onEdit = {
                                    onDismiss()
                                    onEditReminder(rem)
                                },
                                onToggleDone = { onToggleReminderDone(rem) },
                                onDelete = { onDeleteReminder(rem) }
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)

            CourseDetailRow(Icons.Default.AccessTime, "上课时间", timeDetail, accent)
            CourseDetailRow(Icons.Default.LocationOn, "上课地点", course.position.ifBlank { "未指定地点" }, accent)
            CourseDetailRow(Icons.Default.Person, "授课教师", course.teacher.ifBlank { "未知教师" }, accent)
            CourseDetailRow(
                Icons.Default.CalendarMonth,
                "上课周次",
                course.originalWeeks + when (course.weekType) {
                    "odd" -> "（单周）"
                    "even" -> "（双周）"
                    else -> ""
                },
                accent
            )

            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)

            // Morandi Course Color Picker (Auto + 0..9 swatches)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Palette,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "课程配色（同课同师同步生效）",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isAuto = selectedColorOverride == null
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectColorOverride(null) }
                            .testTag("course_color_auto"),
                        shape = RoundedCornerShape(16.dp),
                        color = if (isAuto) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = if (isAuto) BorderStroke(1.2.dp, primary) else null
                    ) {
                        Text(
                            text = "自动",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isAuto) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    MorandiCoursePalette.forEach { swatch ->
                        val selected = selectedColorOverride == swatch.index
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(swatch.bg(isDark))
                                .border(
                                    width = if (selected) 2.2.dp else 1.dp,
                                    color = if (selected) swatch.fg(isDark) else swatch.accent.copy(alpha = 0.65f),
                                    shape = CircleShape
                                )
                                .clickable { onSelectColorOverride(swatch.index) }
                                .testTag("course_color_${swatch.index}"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = swatch.label,
                                    tint = swatch.fg(isDark),
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(swatch.accent)
                                )
                            }
                        }
                    }
                }
            }

            // Same Course + Same Teacher Sibling Schedule Slots
            if (siblingSlots.isNotEmpty()) {
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "同名同师其他排课 (${siblingSlots.size})",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    siblingSlots.forEach { sib ->
                        val sibDay = sib.day?.let { dayNames.getOrNull(it - 1) } ?: "实践"
                        val sibSec = if (sib.sections.isNotEmpty()) {
                            val f = sib.sections.first()
                            val l = sib.sections.last()
                            if (f == l) "第${f}节" else "第${f}-${l}节"
                        } else "全天"
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(9.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "$sibDay $sibSec · ${sib.position}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = sib.originalWeeks,
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Other Attached Reminders (other weeks / completed)
            if (otherReminders.isNotEmpty()) {
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "其他相关提醒 (${otherReminders.size}) · 点击编辑",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    otherReminders.forEach { rem ->
                        CourseDetailReminderRow(
                            rem = rem,
                            fmt = fmt,
                            onEdit = {
                                onDismiss()
                                onEditReminder(rem)
                            },
                            onToggleDone = { onToggleReminderDone(rem) },
                            onDelete = { onDeleteReminder(rem) }
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)

            Button(
                onClick = {
                    onDismiss()
                    onAddReminder()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("course_detail_add_reminder_btn"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = primary)
            ) {
                Icon(Icons.Default.AddAlert, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("添加作业 / 任务系统提醒", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            }

            if (onEditCourse != null || onDeleteSlotAllWeeks != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onEditCourse != null) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onEditCourse()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("编辑课程", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                    }
                    if (onDeleteSlotAllWeeks != null) {
                        OutlinedButton(
                            onClick = { showDeleteDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("course_detail_delete_btn"),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(0.8.dp, ProRed.copy(alpha = 0.5f))
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = ProRed, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("删除课程", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = ProRed)
                        }
                    }
                }
            }
        }
    }

    if (showDeleteDialog && onDeleteSlotAllWeeks != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("选择删除范围", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "课程「${course.cleanName}」($dayLabel · ${course.originalWeeks})",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (canDeleteSingleWeek) {
                        OutlinedButton(
                            onClick = {
                                showDeleteDialog = false
                                onDismiss()
                                onDeleteSingleWeek?.invoke()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(9.dp)
                        ) {
                            Text("仅删第 $currentWeek 周单次", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            showDeleteDialog = false
                            onDismiss()
                            onDeleteSlotAllWeeks()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(0.9.dp, ProRed.copy(alpha = 0.6f))
                    ) {
                        Text("删本时段全部周次 (${course.originalWeeks})", color = ProRed, fontWeight = FontWeight.Bold)
                    }
                    if (siblingSlots.isNotEmpty() && onDeleteAllMatchingTeacher != null) {
                        Button(
                            onClick = {
                                showDeleteDialog = false
                                onDismiss()
                                onDeleteAllMatchingTeacher()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(9.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ProRed)
                        ) {
                            Text("删同名同师全部排课 (共 ${siblingSlots.size + 1} 个时段)", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun CourseDetailReminderRow(
    rem: CourseReminderEntity,
    fmt: SimpleDateFormat,
    onEdit: () -> Unit,
    onToggleDone: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onEdit() },
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Checkbox(
                checked = rem.isDone,
                onCheckedChange = { onToggleDone() },
                colors = CheckboxDefaults.colors(checkedColor = ProGreen)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = rem.title,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    textDecoration = if (rem.isDone) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = fmt.format(Date(rem.triggerAtMillis)) +
                        (if (rem.leadMinutes > 0) " · 提前${rem.leadMinutes}分" else "") +
                        (if (rem.note.isNotBlank()) " · ${rem.note}" else ""),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "删除提醒", modifier = Modifier.size(17.dp))
            }
        }
    }
}

@Composable
private fun CourseDetailRow(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Column {
            Text(
                text = label,
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
