package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CourseEntity
import com.example.data.local.GrabTargetEntity
import com.example.data.local.LogLevel
import com.example.data.local.SelectableCourseItem
import com.example.data.local.SelectableTabItem
import com.example.data.local.TerminalLog
import com.example.ui.components.FloatingToastPill
import com.example.ui.theme.ProBlue
import com.example.ui.theme.ProCyan
import com.example.ui.theme.ProGreen
import com.example.ui.theme.ProOrange
import com.example.ui.theme.ProRed
import com.example.util.ScheduleAndExportUtils
import com.example.viewmodel.EcutViewModel

/**
 * Calm Indigo Course Selection Screen:
 * - Default Tab 0: 自主选课 (Real Zhengfang `/xsxk/` browser with category tabs, search,
 *   仅看有余量, 隐藏与当前课表冲突, 1-tap 选课 / confirm-dialog 退选 / 加捡漏).
 * - Secondary Tab 1: 捡漏监控 (Priority target queue, countdown timer, polling).
 * - Bottom single-line live status bar expanding into a ModalBottomSheet log drawer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GrabberScreen(
    viewModel: EcutViewModel,
    currentSemesterCourses: List<CourseEntity>,
    selectableTabs: List<SelectableTabItem>,
    selectableCourses: List<SelectableCourseItem>,
    selectableNotice: String,
    isLoadingSelectable: Boolean,
    selectableSearchQuery: String,
    onlyAvailableFilter: Boolean,
    hideConflictFilter: Boolean,
    targets: List<GrabTargetEntity>,
    isRunning: Boolean,
    attempts: Int,
    autoRefresh: Boolean,
    refreshIntervalSec: Int,
    countdownRemainingSec: Int,
    countdownTotalSec: Int,
    terminalLogs: List<TerminalLog>,
    toastMsg: Pair<String, String>?,
    onBack: (() -> Unit)? = null
) {
    val primary = MaterialTheme.colorScheme.primary
    var subTab by rememberSaveable { mutableIntStateOf(0) } // 0 = 自主选课 (default), 1 = 捡漏监控
    var showLogDrawer by remember { mutableStateOf(false) }
    var showAddTargetSheet by remember { mutableStateOf(false) }
    var pendingDropCourse by remember { mutableStateOf<SelectableCourseItem?>(null) }

    val pendingCount = targets.count { it.status == "PENDING" }
    val lastLog = terminalLogs.lastOrNull()

    if (onBack != null) {
        BackHandler { onBack() }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("grabber_screen"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = if (onBack != null) {
                Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            } else {
                Modifier.fillMaxSize()
            }
        ) {
            if (onBack != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .height(52.dp)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onBack, modifier = Modifier.testTag("grabber_back_btn")) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                            }
                            Text(
                                text = "自主选课与监控",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (isRunning) {
                                Surface(
                                    color = ProGreen.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(99.dp),
                                    modifier = Modifier.padding(end = 8.dp)
                                ) {
                                    Text(
                                        text = "监控运行中",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ProGreen,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }

            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Calm Indigo Segmented Switcher: 自主选课 | 捡漏监控
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                listOf(
                    0 to "自主选课",
                    1 to if (isRunning) "捡漏监控 · 运行中" else "捡漏监控 ($pendingCount)"
                ).forEach { (idx, label) ->
                    val active = subTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) primary else Color.Transparent)
                            .clickable { subTab = idx }
                            .padding(vertical = 7.dp)
                            .testTag("grabber_subtab_$idx"),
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

            // 2. Main Tab Body
            if (subTab == 0) {
                SelfSelectionBrowserBody(
                    viewModel = viewModel,
                    currentSemesterCourses = currentSemesterCourses,
                    tabs = selectableTabs,
                    courses = selectableCourses,
                    notice = selectableNotice,
                    isLoading = isLoadingSelectable,
                    searchQuery = selectableSearchQuery,
                    onlyAvailable = onlyAvailableFilter,
                    hideConflict = hideConflictFilter,
                    onRequestDrop = { pendingDropCourse = it },
                    modifier = Modifier.fillMaxWidth().weight(1f)
                )
            } else {
                MonitorQueueBody(
                    viewModel = viewModel,
                    targets = targets,
                    isRunning = isRunning,
                    attempts = attempts,
                    autoRefresh = autoRefresh,
                    refreshIntervalSec = refreshIntervalSec,
                    countdownRemainingSec = countdownRemainingSec,
                    countdownTotalSec = countdownTotalSec,
                    onOpenAddSheet = { showAddTargetSheet = true },
                    modifier = Modifier.fillMaxWidth().weight(1f)
                )
            }

            // 3. Compact Single-Line Live Log Strip (tap to expand drawer)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showLogDrawer = true }
                    .testTag("open_log_drawer_btn"),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Terminal,
                        contentDescription = null,
                        tint = if (isRunning) ProGreen else primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (lastLog != null) {
                            "${lastLog.time}  ${lastLog.message}"
                        } else {
                            "选课运行日志（点击展开详情）"
                        },
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Default.ExpandLess,
                        contentDescription = "展开日志",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        FloatingToastPill(
            toast = toastMsg,
            onDismiss = { viewModel.dismissGrabberToast() },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
            }
        }
    }

    // Confirm Drop Dialog
    pendingDropCourse?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDropCourse = null },
            title = { Text("确认退选课程？", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "确定要退选「${item.name}」（${item.teacher}）吗？退选后名额可能立即被他人选走。",
                    fontSize = 13.5.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDropCourse = null
                        viewModel.directSelectOrDropCourse(item, isDrop = true)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ProRed),
                    shape = RoundedCornerShape(9.dp)
                ) {
                    Text("确认退选", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDropCourse = null }) {
                    Text("取消")
                }
            }
        )
    }

    // Expandable Full Terminal Log Drawer
    if (showLogDrawer) {
        ModalBottomSheet(
            onDismissRequest = { showLogDrawer = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("选课实时日志 (${terminalLogs.size})", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { viewModel.clearTerminalLogs() }) {
                        Text("清空", color = ProRed, fontWeight = FontWeight.SemiBold)
                    }
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF10131A)
                ) {
                    if (terminalLogs.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("暂无运行日志", color = Color(0xFF8B949E), fontSize = 12.5.sp)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            items(terminalLogs.reversed(), key = { it.id }) { log ->
                                val tint = when (log.level) {
                                    LogLevel.SUCCESS -> ProGreen
                                    LogLevel.WARNING -> ProOrange
                                    LogLevel.ERROR -> ProRed
                                    LogLevel.INFO -> ProCyan
                                }
                                Text(
                                    text = "${log.time}  ${log.message}",
                                    color = tint,
                                    fontSize = 11.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Add Grab Target Bottom Sheet
    if (showAddTargetSheet) {
        AddGrabTargetBottomSheet(
            onAdd = { code, prio, replace, timeF, teacherF ->
                val ok = viewModel.addGrabTarget(code, prio, replace, timeF, teacherF)
                if (ok) showAddTargetSheet = false
            },
            onDismiss = { showAddTargetSheet = false }
        )
    }
}

@Composable
private fun SelfSelectionBrowserBody(
    viewModel: EcutViewModel,
    currentSemesterCourses: List<CourseEntity>,
    tabs: List<SelectableTabItem>,
    courses: List<SelectableCourseItem>,
    notice: String,
    isLoading: Boolean,
    searchQuery: String,
    onlyAvailable: Boolean,
    hideConflict: Boolean,
    onRequestDrop: (SelectableCourseItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary

    val courseConflictMap = remember(courses, currentSemesterCourses) {
        courses.associate { c ->
            c.id to ScheduleAndExportUtils.hasScheduleConflict(c.timeInfo, currentSemesterCourses)
        }
    }

    val filtered = remember(courses, searchQuery, onlyAvailable, hideConflict, courseConflictMap) {
        val q = searchQuery.trim().lowercase()
        courses.filter { c ->
            if (onlyAvailable && !c.canSelect) return@filter false
            if (hideConflict && (courseConflictMap[c.id] == true) && !c.isSelected) return@filter false
            if (q.isNotEmpty()) {
                val hay = "${c.name} ${c.kch} ${c.teacher} ${c.timeInfo} ${c.location}".lowercase()
                if (!hay.contains(q)) return@filter false
            }
            true
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Action & Filter Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { viewModel.fetchSelectableCoursesNow() },
                        modifier = Modifier.weight(1f).testTag("fetch_selectable_btn"),
                        shape = RoundedCornerShape(9.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = primary),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(if (isLoading) "拉取中…" else "拉取可选列表", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }

                    OutlinedButton(
                        onClick = { viewModel.openGrabberPageInWeb() },
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("选课原页", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                // Category Tabs from Zhengfang `#nav_tab`
                if (tabs.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        tabs.forEach { t ->
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { viewModel.selectSelectableTab(t.index) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (t.isActive) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                border = if (t.isActive) BorderStroke(0.8.dp, primary.copy(alpha = 0.55f)) else null
                            ) {
                                Text(
                                    text = t.name,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (t.isActive) FontWeight.Bold else FontWeight.Medium,
                                    color = if (t.isActive) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                // Search + Quick Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "搜课程名 / 教师 / 星期时间",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                maxLines = 1
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { viewModel.setSelectableSearchQuery(it) },
                            singleLine = true,
                            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp),
                            cursorBrush = SolidColor(primary),
                            modifier = Modifier.fillMaxWidth().testTag("selectable_search_input")
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface)
                                .clickable { viewModel.setSelectableSearchQuery("") },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "清除", modifier = Modifier.size(12.dp))
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterToggleChip(
                        label = "仅看有余量",
                        active = onlyAvailable,
                        tint = ProGreen,
                        onClick = { viewModel.setOnlyAvailableFilter(!onlyAvailable) },
                        modifier = Modifier.testTag("filter_only_available")
                    )
                    FilterToggleChip(
                        label = "隐藏与当前课表冲突",
                        active = hideConflict,
                        tint = ProOrange,
                        onClick = { viewModel.setHideConflictFilter(!hideConflict) },
                        modifier = Modifier.testTag("filter_hide_conflict")
                    )
                }
            }
        }

        // Course List or Graceful Notice
        if (filtered.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth().weight(1f),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (courses.isEmpty()) "暂无可选课程列表" else "当前筛选下无匹配课程",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = notice,
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { item ->
                    val hasConflict = courseConflictMap[item.id] == true && !item.isSelected
                    SelectableCourseCard(
                        item = item,
                        hasConflict = hasConflict,
                        onSelect = { viewModel.directSelectOrDropCourse(item, isDrop = false) },
                        onDrop = { onRequestDrop(item) },
                        onAddMonitor = { viewModel.addSelectableCourseToMonitor(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterToggleChip(
    label: String,
    active: Boolean,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(8.dp),
        color = if (active) tint.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = if (active) BorderStroke(0.8.dp, tint.copy(alpha = 0.55f)) else null
    ) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) tint else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun SelectableCourseCard(
    item: SelectableCourseItem,
    hasConflict: Boolean,
    onSelect: () -> Unit,
    onDrop: () -> Unit,
    onAddMonitor: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(13.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = item.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (item.credit.isNotBlank()) {
                            Surface(
                                color = primary.copy(alpha = 0.11f),
                                shape = RoundedCornerShape(5.dp)
                            ) {
                                Text(
                                    text = "${item.credit}学分",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = primary,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = "${item.teacher}  ·  容量 ${item.capacityText}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = buildString {
                            append(item.timeInfo)
                            if (item.location.isNotBlank()) append("  ·  ${item.location}")
                        },
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                when {
                    item.isSelected -> {
                        OutlinedButton(
                            onClick = onDrop,
                            shape = RoundedCornerShape(9.dp),
                            border = BorderStroke(0.9.dp, ProRed.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("退选", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ProRed)
                        }
                    }
                    item.canSelect -> {
                        Button(
                            onClick = onSelect,
                            shape = RoundedCornerShape(9.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = primary),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text("选课", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    else -> {
                        OutlinedButton(
                            onClick = onAddMonitor,
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.AddAlert, contentDescription = null, tint = ProOrange, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("加捡漏", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = ProOrange)
                        }
                    }
                }
            }

            if (hasConflict) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(7.dp))
                        .background(ProOrange.copy(alpha = 0.11f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = ProOrange, modifier = Modifier.size(13.dp))
                    Text(
                        text = "提示：上课时间可能与当前学期已同步课表冲突",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = ProOrange
                    )
                }
            }
        }
    }
}

@Composable
private fun MonitorQueueBody(
    viewModel: EcutViewModel,
    targets: List<GrabTargetEntity>,
    isRunning: Boolean,
    attempts: Int,
    autoRefresh: Boolean,
    refreshIntervalSec: Int,
    countdownRemainingSec: Int,
    countdownTotalSec: Int,
    onOpenAddSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val pendingCount = targets.count { it.status == "PENDING" }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Control Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(13.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MonitorStatPill(
                        label = "状态",
                        value = if (isRunning) "监控中" else "待机",
                        tint = if (isRunning) ProGreen else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    MonitorStatPill(
                        label = "轮询次数",
                        value = "$attempts",
                        tint = primary,
                        modifier = Modifier.weight(1f)
                    )
                    MonitorStatPill(
                        label = "待选 / 总数",
                        value = "$pendingCount / ${targets.size}",
                        tint = if (pendingCount > 0) ProOrange else ProGreen,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { if (isRunning) viewModel.stopGrabber() else viewModel.startGrabber() },
                        modifier = Modifier.weight(1f).testTag("toggle_grabber_btn"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = if (isRunning) ProRed else primary)
                    ) {
                        Icon(
                            imageVector = if (isRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(if (isRunning) "停止监控" else "开始捡漏监控", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }

                    OutlinedButton(
                        onClick = onOpenAddSheet,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("add_grab_target_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("加目标", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }
                }

                // Auto Refresh & Quick Countdown Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("自动刷新 (${refreshIntervalSec}s)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Switch(
                            checked = autoRefresh,
                            onCheckedChange = { viewModel.setAutoRefresh(it) },
                            colors = SwitchDefaults.colors(checkedTrackColor = primary)
                        )
                    }

                    if (countdownRemainingSec > 0 && countdownTotalSec > 0) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { viewModel.cancelCountdownSchedule() },
                            color = ProOrange.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Timer, contentDescription = null, tint = ProOrange, modifier = Modifier.size(14.dp))
                                Text("${countdownRemainingSec}s 后开抢 (点取消)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = ProOrange)
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(10 to "10s定时", 60 to "1分定时").forEach { (sec, label) ->
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .clickable { viewModel.startCountdownSchedule(sec) },
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(7.dp)
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Queue List
        if (targets.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth().weight(1f),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("暂无捡漏监控目标", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = "可在「自主选课」中将已满课程一键「加捡漏」，或点击右上角「加目标」手动填写课程代码。",
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(targets, key = { it.id }) { target ->
                    val done = target.status == "SELECTED"
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = if (done) ProGreen.copy(alpha = 0.14f) else primary.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(7.dp)
                            ) {
                                Text(
                                    text = "P${target.priority}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (done) ProGreen else primary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(target.code, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                val details = buildList {
                                    if (target.teacherFilterCsv.isNotBlank()) add("教师:${target.teacherFilterCsv}")
                                    if (target.timeFilterCsv.isNotBlank()) add("时间:${target.timeFilterCsv}")
                                }
                                if (details.isNotEmpty()) {
                                    Text(
                                        text = details.joinToString(" · "),
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (done) {
                                Icon(Icons.Default.CheckCircle, contentDescription = "已选上", tint = ProGreen, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { viewModel.deleteGrabTarget(target) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "移除", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonitorStatPill(label: String, value: String, tint: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = value, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = tint)
            Text(text = label, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddGrabTargetBottomSheet(
    onAdd: (code: String, priority: Int, replaceCode: String, timeFilter: String, teacherFilter: String) -> Unit,
    onDismiss: () -> Unit
) {
    var code by remember { mutableStateOf("") }
    var priority by remember { mutableIntStateOf(1) }
    var teacherFilter by remember { mutableStateOf("") }
    var timeFilter by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("添加捡漏监控课程", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = code,
                onValueChange = { code = it },
                label = { Text("课程名称或课程代码") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = teacherFilter,
                onValueChange = { teacherFilter = it },
                label = { Text("指定教师关键词（可选）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = timeFilter,
                onValueChange = { timeFilter = it },
                label = { Text("指定时间关键词（可选，如 星期三）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("优先级：P$priority", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { p ->
                        val active = priority == p
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { priority = p },
                            color = if (active) ProBlue else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "P$p",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
            Button(
                onClick = { onAdd(code, priority, "", timeFilter, teacherFilter) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("加入捡漏监控队列", fontWeight = FontWeight.Bold)
            }
        }
    }
}
