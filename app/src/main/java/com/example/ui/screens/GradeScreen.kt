package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AcademicProgressSnapshot
import com.example.data.local.GradeEntity
import com.example.data.local.GradeNatureCategory
import com.example.data.local.GradeSortKey
import com.example.data.local.GradeStats
import com.example.data.local.SemesterOption
import com.example.ui.components.EmptySyncStateCard
import com.example.ui.components.FloatingToastPill
import com.example.ui.theme.ProBlue
import com.example.ui.theme.ProGreen
import com.example.ui.theme.ProOrange
import com.example.ui.theme.ProPurple
import com.example.ui.theme.ProRed
import com.example.viewmodel.EcutViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GradeScreen(
    viewModel: EcutViewModel,
    allGrades: List<GradeEntity>,
    selectedSemKeys: Set<String>,
    semExpanded: Boolean,
    selectedNatures: Set<GradeNatureCategory>,
    excludeFail: Boolean,
    searchQuery: String,
    sortKey: GradeSortKey?,
    sortAsc: Boolean,
    expandedGradeId: Long?,
    toastMsg: Pair<String, String>?,
    selectedSubTab: Int,
    onSelectSubTab: (Int) -> Unit,
    academicProgress: AcademicProgressSnapshot?,
    isLoadingAcademicProgress: Boolean,
    academicProgressError: String?,
    onRequestTranscriptPdf: (isA3: Boolean, formatLabel: String) -> Unit
) {
    val context = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    var showPdfFormatDialog by remember { mutableStateOf(false) }

    val semesterOptions = remember(allGrades) { viewModel.getSemesterOptions(allGrades) }

    val semScopedGrades = remember(allGrades, selectedSemKeys) {
        if (selectedSemKeys.isEmpty()) allGrades
        else allGrades.filter { selectedSemKeys.contains(it.semKey) }
    }
    val natureCounts = remember(semScopedGrades) {
        GradeNatureCategory.entries.associateWith { cat ->
            semScopedGrades.count { it.natureCategory == cat }
        }
    }
    val failCountInScope = remember(semScopedGrades, selectedNatures) {
        semScopedGrades.count { selectedNatures.contains(it.natureCategory) && it.isFail }
    }

    val visibleGrades = remember(
        allGrades, selectedSemKeys, selectedNatures, excludeFail, searchQuery, sortKey, sortAsc
    ) {
        viewModel.computeFilteredGrades(
            allGrades, selectedSemKeys, selectedNatures, excludeFail, searchQuery, sortKey, sortAsc
        )
    }
    val stats = remember(visibleGrades, failCountInScope) {
        viewModel.computeGradeStats(visibleGrades, failCountInScope)
    }
    val semLabel = remember(selectedSemKeys, semesterOptions) {
        viewModel.currentSemLabel(selectedSemKeys, semesterOptions)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Segmented Switcher: 成绩单 | 学业进度
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                listOf(0 to "成绩单", 1 to "学业进度").forEach { (idx, label) ->
                    val active = selectedSubTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) primary else Color.Transparent)
                            .clickable { onSelectSubTab(idx) }
                            .padding(vertical = 7.dp)
                            .testTag("grade_subtab_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (selectedSubTab == 1) {
                AcademicProgressView(
                    snapshot = academicProgress,
                    isLoading = isLoadingAcademicProgress,
                    errorMessage = academicProgressError,
                    onRefresh = { viewModel.fetchAcademicProgressNow() },
                    onOpenWebPage = { viewModel.openAcademicProgressWebPage() }
                )
            } else if (allGrades.isEmpty()) {
                EmptySyncStateCard(
                    icon = Icons.Default.BarChart,
                    title = "暂无成绩记录",
                    subtitle = "登录后将自动从正方教务拉取全部历史学期成绩，支持多学期合并统计 GPA、必/限/任/公 + 除挂筛选、官方成绩单 PDF 与 Excel 导出。",
                    buttonLabel = "登录教务并拉取成绩",
                    accentColor = primary,
                    onActionClick = { viewModel.syncFromJwglxtNow() }
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "gpa_hero") {
                        GpaHeroCard(stats = stats)
                    }

                    if (semesterOptions.isNotEmpty()) {
                        item(key = "sem_filter") {
                            SemesterFilterBar(
                                semesterOptions = semesterOptions,
                                selectedSemKeys = selectedSemKeys,
                                semExpanded = semExpanded,
                                onQuickMode = { mode -> viewModel.setGradeSemesterQuickMode(mode, semesterOptions) },
                                onToggleExpand = { viewModel.toggleSemExpanded() },
                                onToggleSemChip = { key -> viewModel.toggleSemesterChip(key) }
                            )
                        }
                    }

                    item(key = "search_and_natures") {
                        GradeSearchAndNatureBar(
                            searchQuery = searchQuery,
                            selectedNatures = selectedNatures,
                            natureCounts = natureCounts,
                            excludeFail = excludeFail,
                            failCount = failCountInScope,
                            onQueryChange = { viewModel.setGradeSearchQuery(it) },
                            onToggleNature = { viewModel.toggleGradeNature(it) },
                            onToggleExcludeFail = { viewModel.toggleExcludeFail() }
                        )
                    }

                    // Touch-friendly horizontal sort chips
                    item(key = "sort_chips") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "排序",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 2.dp)
                            )
                            listOf(
                                GradeSortKey.SCORE to "成绩",
                                GradeSortKey.POINT to "绩点",
                                GradeSortKey.CREDIT to "学分",
                                GradeSortKey.CREDIT_POINT to "学分绩点",
                                GradeSortKey.NAME to "名称"
                            ).forEach { (key, label) ->
                                val active = sortKey == key
                                val arrow = if (active) (if (sortAsc) " ↑" else " ↓") else ""
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(99.dp))
                                        .clickable { viewModel.toggleGradeSort(key) },
                                    color = if (active) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(99.dp),
                                    border = if (active) BorderStroke(0.8.dp, primary.copy(alpha = 0.55f)) else null
                                ) {
                                    Text(
                                        text = label + arrow,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (visibleGrades.isEmpty()) {
                        item(key = "empty_filtered") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (selectedNatures.isEmpty()) {
                                        "请至少勾选一个课程性质（必 / 限 / 任 / 公）"
                                    } else if (searchQuery.isNotBlank()) {
                                        "未找到匹配 \"$searchQuery\" 的课程"
                                    } else {
                                        "当前筛选下暂无课程"
                                    },
                                    fontSize = 13.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(visibleGrades, key = { it.id }) { grade ->
                            MobileGradeCard(
                                grade = grade,
                                isExpanded = expandedGradeId == grade.id,
                                onClick = { viewModel.toggleExpandedGrade(grade.id) }
                            )
                        }
                    }
                }

                // Bottom Actions: 官方 PDF | 同步 | 导出 Excel
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { showPdfFormatDialog = true },
                        modifier = Modifier.weight(1f).testTag("official_pdf_btn"),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = ProRed, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("官方PDF", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = { viewModel.syncFromJwglxtNow() },
                        modifier = Modifier.weight(0.85f).testTag("reload_grades_btn"),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("同步", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    Button(
                        onClick = { viewModel.exportGradesExcel(context, visibleGrades, semLabel) },
                        modifier = Modifier.weight(1.15f).testTag("export_grades_excel_btn"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = primary),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Excel (${visibleGrades.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }

        FloatingToastPill(
            toast = toastMsg,
            onDismiss = { viewModel.dismissGradeToast() },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    if (showPdfFormatDialog) {
        OfficialTranscriptFormatDialog(
            onDismiss = { showPdfFormatDialog = false },
            onConfirm = { isA3, formatLabel ->
                showPdfFormatDialog = false
                onRequestTranscriptPdf(isA3, formatLabel)
            }
        )
    }
}

private fun natureCategoryColor(category: GradeNatureCategory): Color = when (category) {
    GradeNatureCategory.REQUIRED -> ProRed
    GradeNatureCategory.LIMITED -> ProOrange
    GradeNatureCategory.ELECTIVE -> ProBlue
    GradeNatureCategory.PUBLIC -> ProPurple
}

@Composable
private fun MobileGradeCard(
    grade: GradeEntity,
    isExpanded: Boolean,
    onClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val cat = grade.natureCategory
    val badgeColor = natureCategoryColor(cat)
    val scoreAccent = when {
        grade.isFail -> ProRed
        grade.scoreNum >= 90.0 -> ProGreen
        grade.scoreNum >= 80.0 -> primary
        else -> ProOrange
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = if (isExpanded) BorderStroke(0.8.dp, primary.copy(alpha = 0.55f)) else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = grade.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            color = badgeColor.copy(alpha = 0.13f),
                            shape = RoundedCornerShape(5.dp)
                        ) {
                            Text(
                                text = cat.fullLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                            )
                        }
                    }

                    Text(
                        text = "${grade.credit} 学分  ·  绩点 ${grade.point}  ·  学分绩点 ${grade.creditPoint}",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    color = scoreAccent.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = grade.score,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = scoreAccent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "学期：${grade.semLabel}   ·   课程代码：${grade.kch.ifBlank { "-" }}",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "性质：${grade.nature}   ·   考核方式：${grade.khfs.ifBlank { "-" }}",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GpaHeroCard(stats: GradeStats) {
    val pct = (stats.gpaNumeric / 5f).coerceIn(0f, 1f)
    val animatedPct by animateFloatAsState(
        targetValue = pct,
        animationSpec = tween(durationMillis = 750),
        label = "gpa_ring"
    )
    val ringColor = when {
        stats.gpaNumeric >= 3.5f -> ProGreen
        stats.gpaNumeric >= 2.5f -> MaterialTheme.colorScheme.primary
        stats.gpaNumeric >= 1.5f -> ProOrange
        else -> ProRed
    }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier.size(66.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeW = 5.5.dp.toPx()
                    drawCircle(
                        color = trackColor,
                        style = Stroke(width = strokeW)
                    )
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * animatedPct,
                        useCenter = false,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stats.gpa,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "GPA",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    MiniStatItem(value = "${stats.totalCredit}", label = "总学分 (${stats.count}门)", modifier = Modifier.weight(1f))
                    MiniStatItem(value = stats.avgPoint, label = "平均绩点", modifier = Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    MiniStatItem(value = stats.arithAvg, label = "算术均分", modifier = Modifier.weight(1f))
                    MiniStatItem(value = stats.weightedAvg, label = "加权均分", modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MiniStatItem(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = value,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SemesterFilterBar(
    semesterOptions: List<SemesterOption>,
    selectedSemKeys: Set<String>,
    semExpanded: Boolean,
    onQuickMode: (String) -> Unit,
    onToggleExpand: () -> Unit,
    onToggleSemChip: (String) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val latestKey = semesterOptions.lastOrNull()?.key ?: ""
    val latestYear = latestKey.substringBefore("|")
    val yearKeys = semesterOptions.filter { it.key.startsWith("$latestYear|") }.map { it.key }.toSet()

    val isRecent = selectedSemKeys == setOf(latestKey)
    val isYear = selectedSemKeys == yearKeys && yearKeys.isNotEmpty()
    val isAll = selectedSemKeys.isEmpty()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    Triple("recent", "本学期", isRecent),
                    Triple("year", "本学年", isYear),
                    Triple("all", "全部", isAll)
                ).forEach { (mode, label, active) ->
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onQuickMode(mode) }
                            .testTag("sem_mode_$mode"),
                        color = if (active) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = label,
                            textAlign = TextAlign.Center,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (active) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 7.dp)
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onToggleExpand() }
                        .testTag("sem_expand_btn"),
                    color = if (semExpanded) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (semExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "展开全部学期",
                            tint = if (semExpanded) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = semExpanded) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    semesterOptions.forEach { opt ->
                        val active = selectedSemKeys.contains(opt.key)
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onToggleSemChip(opt.key) },
                            color = if (active) primary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = opt.label,
                                fontSize = 11.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Clean Search Input + 4 independent multi-select course nature checkboxes (必 · 限 · 任 · 公)
 * PLUS independent 除挂 (Exclude Fail) toggle chip.
 */
@Composable
private fun GradeSearchAndNatureBar(
    searchQuery: String,
    selectedNatures: Set<GradeNatureCategory>,
    natureCounts: Map<GradeNatureCategory, Int>,
    excludeFail: Boolean,
    failCount: Int,
    onQueryChange: (String) -> Unit,
    onToggleNature: (GradeNatureCategory) -> Unit,
    onToggleExcludeFail: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Search Row + Independent 除挂 Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )

                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "搜索课程名 / 拼音 / 课程号",
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(primary),
                            modifier = Modifier.fillMaxWidth().testTag("grade_search_input")
                        )
                    }

                    if (searchQuery.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface)
                                .clickable { onQueryChange("") },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "清除搜索", modifier = Modifier.size(12.dp))
                        }
                    }
                }

                // Independent 除挂 Toggle Chip
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .clickable { onToggleExcludeFail() }
                        .testTag("exclude_fail_toggle"),
                    shape = RoundedCornerShape(9.dp),
                    color = if (excludeFail) ProRed.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(
                        width = if (excludeFail) 1.dp else 0.5.dp,
                        color = if (excludeFail) ProRed.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "除挂",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (excludeFail) ProRed else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (failCount > 0) {
                            Text(
                                text = "$failCount",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (excludeFail) ProRed else ProRed.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            // 4 Independent Multi-Select Nature Filter Checkboxes: 必 / 限 / 任 / 公
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GradeNatureCategory.entries.forEach { cat ->
                    val checked = selectedNatures.contains(cat)
                    val tint = natureCategoryColor(cat)
                    val cnt = natureCounts[cat] ?: 0
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .clickable { onToggleNature(cat) }
                            .testTag("nature_filter_${cat.name.lowercase()}"),
                        shape = RoundedCornerShape(9.dp),
                        color = if (checked) tint.copy(alpha = 0.13f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(
                            width = if (checked) 1.dp else 0.5.dp,
                            color = if (checked) tint.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 7.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(15.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (checked) tint else Color.Transparent),
                                contentAlignment = Alignment.Center
                            ) {
                                if (checked) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(11.dp)
                                    )
                                } else {
                                    Surface(
                                        modifier = Modifier.size(15.dp),
                                        shape = RoundedCornerShape(4.dp),
                                        color = Color.Transparent,
                                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
                                    ) {}
                                }
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = cat.shortLabel,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (checked) tint else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (cnt > 0) {
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = "$cnt",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (checked) tint.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
