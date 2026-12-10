package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CourseEntity
import com.example.data.local.LogLevel
import com.example.data.local.TerminalLog
import com.example.data.selection.ChosenCourseItem
import com.example.data.selection.CourseSelectionParser
import com.example.data.selection.SelectionCourseGroup
import com.example.data.selection.SelectionRoundMeta
import com.example.data.selection.SelectionTeachingClass
import com.example.ui.theme.ProBlue
import com.example.ui.theme.ProCyan
import com.example.ui.theme.ProGreen
import com.example.ui.theme.ProOrange
import com.example.ui.theme.ProRed

data class DropConfirmTarget(
    val kchId: String,
    val jxbId: String,
    val doJxbId: String,
    val jxbzls: Int,
    val xkkzId: String,
    val kklxdm: String,
    val courseName: String,
    val teacherNames: String
)

/**
 * Top round metadata & credit status card for Zhengfang V-9.0 (`N253512`).
 */
@Composable
fun SelectionRoundStatusHeroCard(
    meta: SelectionRoundMeta?,
    chosenCount: Int,
    loadedCourseCount: Int,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onOpenWeb: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isLiveOpen = meta != null && meta.isSelectable && meta.isInWindow
    val statusText = when {
        isLoading -> "同步中…"
        meta == null -> "未拉取"
        meta.isForbidden -> "受限"
        isLiveOpen -> "开放选课中"
        meta.isSelectable -> "未在时段"
        else -> "暂未开放"
    }
    val statusColor = when {
        isLoading -> cs.primary
        meta == null -> cs.onSurfaceVariant
        isLiveOpen -> ProGreen
        else -> ProOrange
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.outline.copy(alpha = 0.7f)),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            cs.primaryContainer.copy(alpha = 0.42f),
                            cs.surface
                        )
                    )
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = meta?.semesterDisplay?.ifBlank { "正方自主选课 · N253512" }
                            ?: "正方自主选课 · N253512",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val windowTxt = meta?.timeWindowCompact.orEmpty()
                    if (windowTxt.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "时段 $windowTxt",
                            fontSize = 11.sp,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = statusColor.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = statusText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor
                        )
                    }
                }
            }

            // Credit & count metrics strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val creditValue = buildString {
                    append(meta?.selectedCredits?.ifBlank { "0" } ?: "0")
                    val maxC = meta?.maxCredits.orEmpty()
                    if (maxC.isNotBlank() && maxC != "0") {
                        append(" / ").append(maxC)
                    }
                }
                RoundMetricPill(
                    label = "已选学分",
                    value = creditValue,
                    accent = cs.primary,
                    modifier = Modifier.weight(1.2f)
                )
                RoundMetricPill(
                    label = "已选课程",
                    value = "$chosenCount 门",
                    accent = ProGreen,
                    modifier = Modifier.weight(1f)
                )
                RoundMetricPill(
                    label = "本类候选",
                    value = "$loadedCourseCount 门",
                    accent = ProCyan,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRefresh,
                    enabled = !isLoading,
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .testTag("selection_fetch_button"),
                    shape = RoundedCornerShape(11.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "拉取课程", modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isLoading) "拉取中…" else "拉取本轮课程",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                OutlinedButton(
                    onClick = onOpenWeb,
                    modifier = Modifier
                        .height(40.dp)
                        .testTag("selection_open_web_button"),
                    shape = RoundedCornerShape(11.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = "打开选课原页", modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("选课原页", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun RoundMetricPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(11.dp),
        color = cs.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            Text(text = label, fontSize = 10.sp, color = cs.onSurfaceVariant)
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = value,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Expandable course group card (`kch_id`). Clicking lazily fetches teaching class details
 * (`do_jxb_id`, teachers, schedules, rooms, live capacity) via `zzxkyzbjk_cxJxbWithKchZzxkYzb.html`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectionCourseGroupCard(
    group: SelectionCourseGroup,
    isExpanded: Boolean,
    currentSemesterCourses: List<CourseEntity>,
    hideConflictFilter: Boolean,
    onlyAvailableFilter: Boolean,
    busyJxbId: String?,
    onToggleExpand: () -> Unit,
    onRefreshDetails: () -> Unit,
    onSelectClass: (SelectionTeachingClass) -> Unit,
    onRequestDrop: (DropConfirmTarget) -> Unit,
    onAddToMonitor: (SelectionTeachingClass) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("selection_course_group_${group.kchId}"),
        shape = RoundedCornerShape(16.dp),
        color = cs.surface,
        border = BorderStroke(
            width = if (isExpanded) 1.3.dp else 1.dp,
            color = if (group.isSelected) ProGreen.copy(alpha = 0.5f)
            else if (isExpanded) cs.primary.copy(alpha = 0.5f)
            else cs.outline.copy(alpha = 0.7f)
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header row (minimum 48dp height touch target)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = group.name,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (group.credit.isNotBlank()) {
                            SmallTagBadge(text = "${group.credit}学分", color = cs.primary)
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (group.kch.isNotBlank()) {
                            Text(
                                text = group.kch,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${group.classCount.coerceAtLeast(1)} 个教学班",
                            fontSize = 11.sp,
                            color = cs.onSurfaceVariant
                        )
                        if (group.isSelected) {
                            SmallTagBadge(text = "已选", color = ProGreen)
                        }
                        if (group.isRetake) {
                            SmallTagBadge(text = "重修", color = ProOrange)
                        }
                        if (group.hasPrerequisite) {
                            SmallTagBadge(text = "含先修", color = ProRed)
                        }
                        if (group.isRecommended) {
                            SmallTagBadge(text = "推荐", color = ProBlue)
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "收起教学班" else "展开教学班",
                    tint = cs.onSurfaceVariant
                )
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(cs.surfaceVariant.copy(alpha = 0.25f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (group.isLoadingDetails) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "正在加载实时余量与教师课表…",
                                fontSize = 12.sp,
                                color = cs.onSurfaceVariant
                            )
                        }
                    } else if (group.classes.isEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "未加载到教学班详情",
                                fontSize = 12.sp,
                                color = cs.onSurfaceVariant
                            )
                            TextButton(onClick = onRefreshDetails) {
                                Text("重试加载", fontSize = 12.sp)
                            }
                        }
                    } else {
                        val visibleClasses = remember(group.classes, onlyAvailableFilter, hideConflictFilter, currentSemesterCourses) {
                            group.classes.filter { cls ->
                                if (onlyAvailableFilter && cls.isFull && !cls.isSelected) return@filter false
                                if (hideConflictFilter && !cls.isSelected) {
                                    val conflicts = CourseSelectionParser.findScheduleConflicts(cls.scheduleTime, currentSemesterCourses)
                                    if (conflicts.isNotEmpty()) return@filter false
                                }
                                true
                            }
                        }

                        if (visibleClasses.isEmpty()) {
                            Text(
                                text = "该课程下所有教学班均被当前筛选条件隐藏（已满或时间冲突）",
                                fontSize = 12.sp,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        } else {
                            visibleClasses.forEach { cls ->
                                TeachingClassRowItem(
                                    cls = cls,
                                    currentSemesterCourses = currentSemesterCourses,
                                    isBusy = busyJxbId == cls.jxbId,
                                    onSelect = { onSelectClass(cls) },
                                    onRequestDrop = {
                                        onRequestDrop(
                                            DropConfirmTarget(
                                                kchId = cls.kchId,
                                                jxbId = cls.jxbId,
                                                doJxbId = cls.doJxbId,
                                                jxbzls = cls.jxbzls,
                                                xkkzId = "",
                                                kklxdm = cls.kklxdm,
                                                courseName = cls.courseName,
                                                teacherNames = cls.teacherNames
                                            )
                                        )
                                    },
                                    onAddToMonitor = { onAddToMonitor(cls) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeachingClassRowItem(
    cls: SelectionTeachingClass,
    currentSemesterCourses: List<CourseEntity>,
    isBusy: Boolean,
    onSelect: () -> Unit,
    onRequestDrop: () -> Unit,
    onAddToMonitor: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val conflicts = remember(cls.scheduleTime, currentSemesterCourses) {
        CourseSelectionParser.findScheduleConflicts(cls.scheduleTime, currentSemesterCourses)
    }
    val progress = if (cls.capacity > 0) {
        (cls.selectedCount.toFloat() / cls.capacity.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val capColor = when {
        cls.isSelected -> ProGreen
        cls.isFull -> ProRed
        cls.remainingSeats in 1..5 -> ProOrange
        else -> ProGreen
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.outline.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Row 1: Teacher + campus + capacity pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = buildString {
                            append(cls.teacherNames)
                            if (cls.teacherTitles.isNotBlank()) append(" (${cls.teacherTitles})")
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (cls.isCrossCampus) {
                        SmallTagBadge(text = "跨校区", color = ProOrange)
                    } else if (cls.campusName.isNotBlank()) {
                        SmallTagBadge(text = cls.campusName, color = cs.onSurfaceVariant)
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = capColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = if (cls.isFull) "已满 ${cls.capacityText}" else "余 ${cls.remainingSeats} · ${cls.capacityText}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = capColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            // Capacity bar
            if (cls.capacity > 0) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = capColor,
                    trackColor = cs.surfaceVariant
                )
            }

            // Schedule & location
            if (cls.scheduleTime.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(13.dp)
                    )
                    Text(
                        text = cls.scheduleTime,
                        fontSize = 12.sp,
                        color = cs.onSurface,
                        lineHeight = 16.sp
                    )
                }
            }
            if (cls.location.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(13.dp)
                    )
                    Text(
                        text = cls.location,
                        fontSize = 12.sp,
                        color = cs.onSurfaceVariant,
                        lineHeight = 16.sp
                    )
                }
            }

            // Extra metadata line (teaching mode / remark / class name)
            val metaLine = listOfNotNull(
                cls.teachingMode.takeIf { it.isNotBlank() },
                cls.courseBelong.takeIf { it.isNotBlank() },
                cls.remark.takeIf { it.isNotBlank() }?.let { "备注: $it" }
            ).joinToString(" · ")
            if (metaLine.isNotBlank()) {
                Text(
                    text = metaLine,
                    fontSize = 11.sp,
                    color = cs.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Local schedule conflict alert
            if (conflicts.isNotEmpty() && !cls.isSelected) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ProOrange.copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "时间冲突",
                            tint = ProOrange,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "与本地课表冲突：${conflicts.joinToString("、")}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = ProOrange
                        )
                    }
                }
            }

            // Action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = cls.jxbmc,
                    fontSize = 10.sp,
                    color = cs.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))

                when {
                    cls.isSelected -> {
                        SmallTagBadge(text = "已选中", color = ProGreen)
                        if (cls.canDrop) {
                            Spacer(modifier = Modifier.width(6.dp))
                            OutlinedButton(
                                onClick = onRequestDrop,
                                enabled = !isBusy,
                                modifier = Modifier.height(36.dp),
                                shape = RoundedCornerShape(9.dp),
                                border = BorderStroke(1.dp, ProRed.copy(alpha = 0.55f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ProRed),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                            ) {
                                Text("退选", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    cls.requiresSubClassDialog -> {
                        OutlinedButton(
                            onClick = onSelect,
                            enabled = !isBusy,
                            modifier = Modifier.height(36.dp),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                        ) {
                            Text("原页选子班", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    cls.isFull -> {
                        OutlinedButton(
                            onClick = onAddToMonitor,
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("selection_add_monitor_${cls.jxbId}"),
                            shape = RoundedCornerShape(9.dp),
                            border = BorderStroke(1.dp, ProOrange.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ProOrange),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                        ) {
                            Icon(Icons.Default.AddAlert, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("加捡漏", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    else -> {
                        Button(
                            onClick = onSelect,
                            enabled = !isBusy && cls.canSelectDirectly,
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("selection_select_btn_${cls.jxbId}"),
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                            } else {
                                Text("选课", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Chosen course card for Tab 1 (`已选课程`), sourced from `zzxkyzb_cxZzxkYzbChoosedDisplay.html`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChosenCourseCard(
    item: ChosenCourseItem,
    isBusy: Boolean,
    onRequestDrop: (DropConfirmTarget) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chosen_course_card_${item.jxbId}"),
        shape = RoundedCornerShape(16.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.outline.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = item.name.ifBlank { item.jxbmc },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SmallTagBadge(
                            text = if (item.isConfirmedSelected) "已选上" else "待筛选",
                            color = if (item.isConfirmedSelected) ProGreen else ProOrange
                        )
                        SmallTagBadge(
                            text = if (item.isSelfSelected) "自选" else "系统配课",
                            color = if (item.isSelfSelected) cs.primary else cs.onSurfaceVariant
                        )
                        if (item.credit.isNotBlank()) {
                            SmallTagBadge(text = "${item.credit}学分", color = ProCyan)
                        }
                        if (item.kch.isNotBlank()) {
                            Text(
                                text = item.kch,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                if (item.canDrop) {
                    OutlinedButton(
                        onClick = {
                            onRequestDrop(
                                DropConfirmTarget(
                                    kchId = item.kchId,
                                    jxbId = item.jxbId,
                                    doJxbId = item.doJxbId,
                                    jxbzls = item.jxbzls,
                                    xkkzId = item.xkkzId,
                                    kklxdm = item.kklxdm,
                                    courseName = item.name.ifBlank { item.jxbmc },
                                    teacherNames = item.teacherNames
                                )
                            )
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("chosen_drop_btn_${item.jxbId}"),
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(1.dp, ProRed.copy(alpha = 0.55f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ProRed),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = ProRed
                            )
                        } else {
                            Text("退选", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = cs.surfaceVariant
                    ) {
                        Text(
                            text = "不可退",
                            fontSize = 11.sp,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = cs.outline.copy(alpha = 0.35f))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(Icons.Default.Person, contentDescription = null, tint = cs.primary, modifier = Modifier.size(14.dp))
                Text(
                    text = buildString {
                        append(item.teacherNames)
                        if (item.teacherTitles.isNotBlank()) append(" (${item.teacherTitles})")
                    },
                    fontSize = 12.sp,
                    color = cs.onSurface
                )
            }
            if (item.scheduleTime.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Default.Schedule, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp).size(13.dp))
                    Text(text = item.scheduleTime, fontSize = 12.sp, color = cs.onSurfaceVariant, lineHeight = 16.sp)
                }
            }
            if (item.location.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp).size(13.dp))
                    Text(text = item.location, fontSize = 12.sp, color = cs.onSurfaceVariant, lineHeight = 16.sp)
                }
            }
        }
    }
}

@Composable
fun SmallTagBadge(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.13f)
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddGrabTargetBottomSheet(
    onAdd: (code: String, priority: Int, teacherFilter: String, timeFilter: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var code by remember { mutableStateOf("") }
    var priorityStr by remember { mutableStateOf("1") }
    var teacher by remember { mutableStateOf("") }
    var timeFilter by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "添加精准捡漏目标",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "支持输入课程代码或课程关键词（如 大学体育、人工智能），可附加教师/星期条件精准锁定教学班。",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = code,
                onValueChange = { code = it },
                label = { Text("课程号 / 课程名（必填）") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_target_code_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = priorityStr,
                    onValueChange = { priorityStr = it.filter { ch -> ch.isDigit() } },
                    label = { Text("优先级 (1最高)") },
                    singleLine = true,
                    modifier = Modifier.weight(0.42f)
                )
                OutlinedTextField(
                    value = teacher,
                    onValueChange = { teacher = it },
                    label = { Text("指定教师（选填）") },
                    singleLine = true,
                    modifier = Modifier.weight(0.58f)
                )
            }
            OutlinedTextField(
                value = timeFilter,
                onValueChange = { timeFilter = it },
                label = { Text("时间关键词（如 星期二第3-4节，选填）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) { Text("取消") }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (code.isNotBlank()) {
                            onAdd(code.trim(), priorityStr.toIntOrNull() ?: 1, teacher.trim(), timeFilter.trim())
                            onDismiss()
                        }
                    },
                    enabled = code.isNotBlank(),
                    modifier = Modifier.testTag("confirm_add_target_button")
                ) {
                    Text("加入监控队列")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionLogsBottomSheet(
    logs: List<TerminalLog>,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Terminal, contentDescription = null, tint = cs.primary)
                    Text("选课与捡漏实时日志 (${logs.size})", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Row {
                    if (logs.isNotEmpty()) {
                        TextButton(onClick = onClear) { Text("清空") }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭日志")
                    }
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            if (logs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("暂无运行日志", fontSize = 13.sp, color = cs.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(logs.reversed()) { log ->
                        val color = when (log.level) {
                            LogLevel.SUCCESS -> ProGreen
                            LogLevel.WARNING -> ProOrange
                            LogLevel.ERROR -> ProRed
                            LogLevel.INFO -> cs.onSurfaceVariant
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = log.time,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = cs.onSurfaceVariant
                            )
                            Text(
                                text = log.message,
                                fontSize = 12.sp,
                                color = color,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
