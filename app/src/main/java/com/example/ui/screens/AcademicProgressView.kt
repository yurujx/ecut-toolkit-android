package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AcademicProgressSnapshot
import com.example.data.local.CreditRequirementNode
import com.example.data.local.PlanCourseItem
import com.example.data.local.PlanCourseStatus
import com.example.ui.components.EmptySyncStateCard
import com.example.ui.theme.ProBlue
import com.example.ui.theme.ProGreen
import com.example.ui.theme.ProOrange
import com.example.ui.theme.ProPurple
import com.example.ui.theme.ProRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AcademicProgressView(
    snapshot: AcademicProgressSnapshot?,
    isLoading: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onOpenWebPage: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    var statusFilter by remember { mutableStateOf<PlanCourseStatus?>(null) }
    var expandedNodeIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    if (snapshot == null && !isLoading) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EmptySyncStateCard(
                icon = Icons.Default.School,
                title = "暂无学业进度快照",
                subtitle = "从正方「学生学业情况查询 (N105515)」同步你的培养方案毕业学分要求、官方 GPA 与未修/在读课程清单，同步后支持离线查看。",
                buttonLabel = "同步学业进度",
                accentColor = primary,
                onActionClick = onRefresh,
                secondaryLabel = "直接打开教务学业原页",
                onSecondaryClick = onOpenWebPage
            )
            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    fontSize = 12.sp,
                    color = ProRed,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        }
        return
    }

    if (snapshot == null && isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(color = primary)
                Text("正在从正方教务解析培养方案与毕业学分…", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }

    val snap = snapshot ?: return
    val matchesStatus: (PlanCourseItem, PlanCourseStatus?) -> Boolean = { item, filter ->
        when (filter) {
            null -> true
            PlanCourseStatus.PASSED -> item.status == PlanCourseStatus.PASSED || item.status == PlanCourseStatus.REPLACED
            else -> item.status == filter
        }
    }
    val visibleNodes = remember(snap, statusFilter) {
        if (statusFilter == null) {
            snap.nodes
        } else {
            snap.nodes.filter { node ->
                node.courses.any { matchesStatus(it, statusFilter) }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Official Graduation Progress & GPA Hero Card
            item(key = "progress_hero") {
                AcademicProgressHeroCard(
                    snapshot = snap,
                    isLoading = isLoading,
                    onRefresh = onRefresh
                )
            }

            // 2. Course Status Filter Pills
            item(key = "progress_filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val chips = listOf(
                        null to "全部模块 (${snap.nodes.size})",
                        PlanCourseStatus.UNTAKEN to "未修 (${snap.plannedUntaken})",
                        PlanCourseStatus.IN_PROGRESS to "在读 (${snap.plannedInProgress})",
                        PlanCourseStatus.FAILED to "未过 (${snap.plannedFailed})",
                        PlanCourseStatus.PASSED to "已通过 (${snap.plannedPassed})"
                    )
                    chips.forEach { (st, label) ->
                        val active = statusFilter == st
                        val tint = when (st) {
                            PlanCourseStatus.UNTAKEN -> ProOrange
                            PlanCourseStatus.IN_PROGRESS -> ProBlue
                            PlanCourseStatus.FAILED -> ProRed
                            PlanCourseStatus.PASSED -> ProGreen
                            else -> primary
                        }
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .clickable { statusFilter = st }
                                .testTag("progress_filter_${st?.name?.lowercase() ?: "all"}"),
                            shape = RoundedCornerShape(99.dp),
                            color = if (active) tint.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                            border = if (active) BorderStroke(0.9.dp, tint.copy(alpha = 0.55f)) else null
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) tint else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                item(key = "progress_err") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = ProRed.copy(alpha = 0.10f)
                    ) {
                        Text(
                            text = errorMessage,
                            fontSize = 12.sp,
                            color = ProRed,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            if (visibleNodes.isEmpty()) {
                item(key = "empty_nodes") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "该状态下暂无培养方案课程",
                            fontSize = 13.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(visibleNodes, key = { it.id }) { node ->
                    val filteredCourses = remember(node.courses, statusFilter) {
                        if (statusFilter == null) node.courses
                        else node.courses.filter { matchesStatus(it, statusFilter) }
                    }
                    val expanded = expandedNodeIds.contains(node.id) || statusFilter != null
                    CreditNodeCard(
                        node = node,
                        courses = filteredCourses,
                        expanded = expanded,
                        onToggleExpand = {
                            expandedNodeIds = if (expandedNodeIds.contains(node.id)) {
                                expandedNodeIds - node.id
                            } else {
                                expandedNodeIds + node.id
                            }
                        }
                    )
                }
            }
        }

        // Bottom Refresh & Web Fallback Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onRefresh,
                modifier = Modifier.weight(1f).testTag("refresh_academic_progress_btn"),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("同步最新进度", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            }
            OutlinedButton(
                onClick = onOpenWebPage,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("查看教务原页", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            }
        }
    }
}

@Composable
private fun AcademicProgressHeroCard(
    snapshot: AcademicProgressSnapshot,
    isLoading: Boolean,
    onRefresh: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val creditPct = if (snapshot.totalRequiredCredits > 0.0) {
        (snapshot.totalEarnedCredits / snapshot.totalRequiredCredits).toFloat().coerceIn(0f, 1f)
    } else 0f
    val fmtTime = remember(snapshot.updatedAtMillis) {
        SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(snapshot.updatedAtMillis))
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "教务官方毕业进度",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "离线快照 · 更新于 $fmtTime",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    color = primary.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onRefresh() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.6.dp, color = primary)
                        }
                        Text(
                            text = "官方 GPA ${snapshot.officialGpa}",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = primary
                        )
                    }
                }
            }

            if (snapshot.totalRequiredCredits > 0.0) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "已修学分 ${String.format(Locale.US, "%.1f", snapshot.totalEarnedCredits)} / ${String.format(Locale.US, "%.1f", snapshot.totalRequiredCredits)}",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${(creditPct * 100).toInt()}%",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (creditPct >= 1f) ProGreen else primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { creditPct },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = if (creditPct >= 1f) ProGreen else primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ProgressMiniBadge("已过", "${snapshot.plannedPassed}", ProGreen, Modifier.weight(1f))
                ProgressMiniBadge("在读", "${snapshot.plannedInProgress}", ProBlue, Modifier.weight(1f))
                ProgressMiniBadge("未修", "${snapshot.plannedUntaken}", ProOrange, Modifier.weight(1f))
                ProgressMiniBadge("未过", "${snapshot.plannedFailed}", ProRed, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ProgressMiniBadge(label: String, value: String, tint: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(9.dp),
        color = tint.copy(alpha = 0.09f)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = value, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = tint)
            Text(text = label, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CreditNodeCard(
    node: CreditRequirementNode,
    courses: List<PlanCourseItem>,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val indentDp = (node.depth.coerceIn(0, 3) * 10).dp
    val barColor = if (node.passed) ProGreen else primary

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indentDp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onToggleExpand() },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = node.title,
                            fontSize = if (node.depth == 0) 14.sp else 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (node.passed) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "已达标",
                                tint = ProGreen,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    val creditPart = if (node.requiredCredits > 0.0) {
                        "已获 ${String.format(Locale.US, "%.1f", node.earnedCredits)} / 要求 ${String.format(Locale.US, "%.1f", node.requiredCredits)} 学分"
                    } else if (node.earnedCredits > 0.0) {
                        "已获 ${String.format(Locale.US, "%.1f", node.earnedCredits)} 学分"
                    } else {
                        "学分要求模块"
                    }
                    val coursePart = if (courses.isNotEmpty()) " · ${courses.size} 门课" else ""
                    Text(
                        text = creditPart + coursePart,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (courses.isNotEmpty()) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "收起" else "展开",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (node.requiredCredits > 0.0) {
                LinearProgressIndicator(
                    progress = { node.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = barColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded && courses.isNotEmpty()) {
                Column(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                    courses.forEach { course ->
                        PlanCourseRow(course)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanCourseRow(course: PlanCourseItem) {
    val statusTint = when (course.status) {
        PlanCourseStatus.PASSED -> ProGreen
        PlanCourseStatus.IN_PROGRESS -> ProBlue
        PlanCourseStatus.UNTAKEN -> ProOrange
        PlanCourseStatus.FAILED -> ProRed
        PlanCourseStatus.REPLACED -> ProPurple
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = course.courseName,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val metaParts = buildList {
                if (course.credit > 0.0) add("${course.credit} 学分")
                if (course.nature.isNotBlank()) add(course.nature)
                if (course.score.isNotBlank()) add("成绩 ${course.score}")
                if (course.termLabel.isNotBlank()) add(course.termLabel)
            }
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString(" · "),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            color = statusTint.copy(alpha = 0.14f),
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(
                text = course.status.label,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = statusTint,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
            )
        }
    }
}
