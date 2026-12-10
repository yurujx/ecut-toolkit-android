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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.FilterAltOff
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CourseEntity
import com.example.data.local.GrabTargetEntity
import com.example.data.local.LogLevel
import com.example.data.local.SessionState
import com.example.data.local.TerminalLog
import com.example.data.selection.ChosenCourseItem
import com.example.data.selection.PendingSelectionConfirm
import com.example.data.selection.SelectionCourseGroup
import com.example.data.selection.SelectionRoundMeta
import com.example.data.selection.SelectionTabItem
import com.example.ui.components.FloatingToastPill
import com.example.ui.theme.ProGreen
import com.example.ui.theme.ProOrange
import com.example.ui.theme.ProRed
import com.example.viewmodel.EcutViewModel

/**
 * Native ECUT Zhengfang V-9.0 (`N253512`) Course Selection, Chosen Course Management,
 * and Direct-API Seat Grabber Screen.
 */
@Composable
fun GrabberScreen(
    viewModel: EcutViewModel,
    sessionState: SessionState,
    currentSemesterCourses: List<CourseEntity>,
    selectionMeta: SelectionRoundMeta?,
    selectionTabs: List<SelectionTabItem>,
    selectionCourses: List<SelectionCourseGroup>,
    chosenCourses: List<ChosenCourseItem>,
    selectionNotice: String,
    isLoadingSelection: Boolean,
    isLoadingMoreSelection: Boolean,
    selectableSearchQuery: String,
    onlyAvailableFilter: Boolean,
    clearGradeFilter: Boolean,
    hideConflictFilter: Boolean,
    expandedCourseKchIds: Set<String>,
    busyJxbId: String?,
    pendingSelectionConfirm: PendingSelectionConfirm?,
    targets: List<GrabTargetEntity>,
    isRunning: Boolean,
    attempts: Int,
    refreshIntervalSec: Int,
    countdownRemainingSec: Int,
    terminalLogs: List<TerminalLog>,
    toastMsg: Pair<String, String>?,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val cs = MaterialTheme.colorScheme
    var selectedMode by rememberSaveable { mutableIntStateOf(0) } // 0: 可选课程, 1: 已选课程, 2: 捡漏监控
    var showAddTargetSheet by remember { mutableStateOf(false) }
    var showLogsDrawer by remember { mutableStateOf(false) }
    var pendingDropTarget by remember { mutableStateOf<DropConfirmTarget?>(null) }

    // Auto-fetch once when entering while already logged into Zhengfang
    LaunchedEffect(sessionState) {
        if (sessionState == SessionState.LIVE_JWGLXT &&
            selectionMeta == null &&
            selectionCourses.isEmpty() &&
            chosenCourses.isEmpty() &&
            !isLoadingSelection
        ) {
            viewModel.fetchCourseSelectionNow(isAppend = false)
        }
    }

    val filteredGroups = remember(selectionCourses, selectableSearchQuery) {
        val q = selectableSearchQuery.trim().lowercase()
        if (q.isEmpty()) selectionCourses
        else selectionCourses.filter { grp ->
            grp.name.lowercase().contains(q) ||
                grp.kch.lowercase().contains(q) ||
                grp.classes.any { cls ->
                    cls.teacherNames.lowercase().contains(q) ||
                        cls.jxbmc.lowercase().contains(q) ||
                        cls.scheduleTime.lowercase().contains(q)
                }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Surface(
                color = cs.surface,
                shadowElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("grabber_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回"
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "自主选课与捡漏",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface
                        )
                        Text(
                            text = "正方 V-9.0 原生协议 · 选课 / 退课 / 余量监控",
                            fontSize = 11.sp,
                            color = cs.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { viewModel.fetchCourseSelectionNow(isAppend = false) },
                        enabled = !isLoadingSelection,
                        modifier = Modifier.testTag("selection_top_refresh")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "刷新选课数据",
                            tint = cs.primary
                        )
                    }
                }
            }

            // Main scrollable body
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "round_hero") {
                    SelectionRoundStatusHeroCard(
                        meta = selectionMeta,
                        chosenCount = chosenCourses.size,
                        loadedCourseCount = selectionCourses.size,
                        isLoading = isLoadingSelection,
                        onRefresh = { viewModel.fetchCourseSelectionNow(isAppend = false) },
                        onOpenWeb = { viewModel.openGrabberPageInWeb() }
                    )
                }

                // 3-way segmented mode bar
                item(key = "mode_switcher") {
                    SelectionModeSegmentedBar(
                        selectedMode = selectedMode,
                        chosenCount = chosenCourses.size,
                        targetCount = targets.size,
                        isGrabberRunning = isRunning,
                        onSelectMode = { selectedMode = it }
                    )
                }

                when (selectedMode) {
                    0 -> {
                        // Category tabs row (supports both multi-tab and single-tab rounds)
                        if (selectionTabs.isNotEmpty()) {
                            item(key = "category_tabs") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    selectionTabs.forEach { tab ->
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (tab.isActive) cs.primary else cs.surface,
                                            border = BorderStroke(
                                                1.dp,
                                                if (tab.isActive) cs.primary else cs.outline.copy(alpha = 0.7f)
                                            ),
                                            modifier = Modifier
                                                .clickable { viewModel.selectSelectionTab(tab) }
                                                .testTag("selection_cat_tab_${tab.index}")
                                        ) {
                                            Text(
                                                text = tab.name,
                                                fontSize = 12.sp,
                                                fontWeight = if (tab.isActive) FontWeight.Bold else FontWeight.Medium,
                                                color = if (tab.isActive) Color.White else cs.onSurface,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Server-backed search bar + filter chips
                        item(key = "search_and_filters") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SelectionSearchRow(
                                    query = selectableSearchQuery,
                                    isLoading = isLoadingSelection,
                                    onQueryChange = { viewModel.setSelectableSearchQuery(it) },
                                    onSubmitServerSearch = { viewModel.fetchCourseSelectionNow(isAppend = false) }
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = onlyAvailableFilter,
                                        onClick = { viewModel.setOnlyAvailableFilter(!onlyAvailableFilter) },
                                        label = { Text("仅看有余量", fontSize = 12.sp) },
                                        modifier = Modifier.testTag("filter_only_available"),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ProGreen.copy(alpha = 0.16f),
                                            selectedLabelColor = ProGreen
                                        )
                                    )
                                    val defaultGradeLabel = selectionMeta?.defaultGradeFilterLabel.orEmpty()
                                    val gradeChipLabel = when {
                                        clearGradeFilter -> "已解锁：不限年级"
                                        defaultGradeLabel.isNotBlank() -> "不限年级（当前$defaultGradeLabel）"
                                        else -> "不限年级"
                                    }
                                    FilterChip(
                                        selected = clearGradeFilter,
                                        onClick = { viewModel.toggleClearGradeFilter() },
                                        label = { Text(gradeChipLabel, fontSize = 12.sp) },
                                        modifier = Modifier.testTag("filter_clear_grade"),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = cs.primaryContainer,
                                            selectedLabelColor = cs.primary
                                        )
                                    )
                                    FilterChip(
                                        selected = hideConflictFilter,
                                        onClick = { viewModel.setHideConflictFilter(!hideConflictFilter) },
                                        label = { Text("隐藏课表冲突", fontSize = 12.sp) },
                                        modifier = Modifier.testTag("filter_hide_conflict"),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ProOrange.copy(alpha = 0.16f),
                                            selectedLabelColor = ProOrange
                                        )
                                    )
                                }
                            }
                        }

                        if (filteredGroups.isEmpty()) {
                            item(key = "empty_available") {
                                SelectionEmptyStateCard(
                                    notice = selectionNotice,
                                    isLoading = isLoadingSelection,
                                    hasDefaultGradeFilter = !selectionMeta?.defaultGradeFilterLabel.isNullOrBlank() && !clearGradeFilter,
                                    chosenCount = chosenCourses.size,
                                    onRetry = { viewModel.fetchCourseSelectionNow(isAppend = false) },
                                    onTryClearGrade = { viewModel.toggleClearGradeFilter() },
                                    onViewChosen = { selectedMode = 1 },
                                    onOpenWeb = { viewModel.openGrabberPageInWeb() }
                                )
                            }
                        } else {
                            items(filteredGroups, key = { it.kchId }) { group ->
                                SelectionCourseGroupCard(
                                    group = group,
                                    isExpanded = group.kchId in expandedCourseKchIds,
                                    currentSemesterCourses = currentSemesterCourses,
                                    hideConflictFilter = hideConflictFilter,
                                    onlyAvailableFilter = onlyAvailableFilter,
                                    busyJxbId = busyJxbId,
                                    onToggleExpand = { viewModel.toggleCourseGroupExpanded(group) },
                                    onRefreshDetails = { viewModel.refreshCourseGroupDetails(group) },
                                    onSelectClass = { cls -> viewModel.requestSelectTeachingClass(cls) },
                                    onRequestDrop = { target -> pendingDropTarget = target },
                                    onAddToMonitor = { cls -> viewModel.addTeachingClassToMonitor(cls) }
                                )
                            }

                            if (selectionMeta?.hasMore == true) {
                                item(key = "load_more_footer") {
                                    OutlinedButton(
                                        onClick = { viewModel.fetchCourseSelectionNow(isAppend = true) },
                                        enabled = !isLoadingMoreSelection,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(44.dp)
                                            .testTag("selection_load_more_btn"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        if (isLoadingMoreSelection) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("加载更多课程中…", fontSize = 13.sp)
                                        } else {
                                            Text("加载下一页课程", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        if (chosenCourses.isEmpty()) {
                            item(key = "empty_chosen") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = cs.surface,
                                    border = BorderStroke(1.dp, cs.outline.copy(alpha = 0.7f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = cs.primary.copy(alpha = 0.65f),
                                            modifier = Modifier.size(34.dp)
                                        )
                                        Text(
                                            text = "当前暂无已选课程记录",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "已选列表直接同步自正方教务「已选课程」接口，即使当前选课分类无可选课也可随时查看与退选。",
                                            fontSize = 12.sp,
                                            color = cs.onSurfaceVariant
                                        )
                                        Button(
                                            onClick = { viewModel.fetchCourseSelectionNow(isAppend = false) },
                                            enabled = !isLoadingSelection,
                                            shape = RoundedCornerShape(11.dp)
                                        ) {
                                            Text("同步已选课程", fontSize = 13.sp)
                                        }
                                    }
                                }
                            }
                        } else {
                            items(chosenCourses, key = { it.jxbId }) { item ->
                                ChosenCourseCard(
                                    item = item,
                                    isBusy = busyJxbId == item.jxbId,
                                    onRequestDrop = { target -> pendingDropTarget = target }
                                )
                            }
                        }
                    }

                    2 -> {
                        item(key = "grabber_control_card") {
                            GrabberMonitorControlCard(
                                isRunning = isRunning,
                                attempts = attempts,
                                refreshIntervalSec = refreshIntervalSec,
                                countdownRemainingSec = countdownRemainingSec,
                                targetCount = targets.size,
                                onToggleRun = {
                                    if (isRunning) viewModel.stopGrabber()
                                    else viewModel.startGrabber()
                                },
                                onSelectInterval = { viewModel.setRefreshIntervalSec(it) },
                                onStartCountdown = { viewModel.startCountdownSchedule(it) },
                                onCancelCountdown = { viewModel.cancelCountdownSchedule() },
                                onAddTarget = { showAddTargetSheet = true }
                            )
                        }

                        if (targets.isEmpty()) {
                            item(key = "empty_targets") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = cs.surface,
                                    border = BorderStroke(1.dp, cs.outline.copy(alpha = 0.7f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(22.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text("监控队列为空", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "点击「添加目标」录入课程号/课程名，或在「可选课程」中将已满教学班一键加入捡漏队列。",
                                            fontSize = 12.sp,
                                            color = cs.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(targets, key = { it.id }) { target ->
                                GrabTargetItemCard(
                                    target = target,
                                    onDelete = { viewModel.deleteGrabTarget(target) }
                                )
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }

            // Bottom live log summary strip (respects navigation bar insets)
            Surface(
                color = cs.surface,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showLogsDrawer = true }
                    .testTag("selection_log_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Terminal,
                        contentDescription = "查看日志",
                        tint = if (isRunning) ProGreen else cs.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    val latest = terminalLogs.lastOrNull()
                    Text(
                        text = latest?.let { "[${it.time}] ${it.message}" }
                            ?: "直连正方 V-9.0 协议就绪 · 点击展开实时日志",
                        fontSize = 12.sp,
                        color = when (latest?.level) {
                            LogLevel.SUCCESS -> ProGreen
                            LogLevel.WARNING -> ProOrange
                            LogLevel.ERROR -> ProRed
                            else -> cs.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Default.ExpandLess,
                        contentDescription = "展开日志抽屉",
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Toast pill overlay
        FloatingToastPill(
            toast = toastMsg,
            onDismiss = { viewModel.dismissGrabberToast() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 58.dp)
        )
    }

    // Drop confirmation dialog
    pendingDropTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDropTarget = null },
            title = { Text("确认退选该课程？", fontWeight = FontWeight.Bold) },
            text = {
                Text("确定向正方教务提交退选「${target.courseName}」（教师：${target.teacherNames}）吗？退选后名额可能会立即被其他同学选走。")
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDropTarget = null
                        viewModel.dropSelectedCourse(
                            kchId = target.kchId,
                            jxbId = target.jxbId,
                            doJxbId = target.doJxbId,
                            jxbzls = target.jxbzls,
                            xkkzId = target.xkkzId,
                            kklxdm = target.kklxdm,
                            courseName = target.courseName
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ProRed)
                ) {
                    Text("确认退选")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDropTarget = null }) {
                    Text("取消")
                }
            }
        )
    }

    // Server conflict / cross-campus confirmation dialog
    pendingSelectionConfirm?.let { confirm ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissPendingSelection() },
            title = { Text(confirm.title, fontWeight = FontWeight.Bold) },
            text = { Text(confirm.message) },
            confirmButton = {
                Button(onClick = { viewModel.confirmPendingSelection() }) {
                    Text("仍然继续选课")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissPendingSelection() }) {
                    Text("取消")
                }
            }
        )
    }

    if (showAddTargetSheet) {
        AddGrabTargetBottomSheet(
            onAdd = { code, priority, teacher, time ->
                viewModel.addGrabTarget(
                    code = code,
                    priority = priority,
                    replaceCode = "",
                    timeFilter = time,
                    teacherFilter = teacher
                )
            },
            onDismiss = { showAddTargetSheet = false }
        )
    }

    if (showLogsDrawer) {
        SelectionLogsBottomSheet(
            logs = terminalLogs,
            onClear = { viewModel.clearTerminalLogs() },
            onDismiss = { showLogsDrawer = false }
        )
    }
}

@Composable
private fun SelectionModeSegmentedBar(
    selectedMode: Int,
    chosenCount: Int,
    targetCount: Int,
    isGrabberRunning: Boolean,
    onSelectMode: (Int) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val items = listOf(
        Triple(0, "可选课程", "tab_available"),
        Triple(1, if (chosenCount > 0) "已选 ($chosenCount)" else "已选课程", "tab_chosen"),
        Triple(2, if (isGrabberRunning) "监控中" else if (targetCount > 0) "捡漏 ($targetCount)" else "捡漏监控", "tab_monitor")
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = cs.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items.forEach { (idx, label, tag) ->
                val active = selectedMode == idx
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectMode(idx) }
                        .testTag(tag),
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) cs.surface else Color.Transparent,
                    shadowElevation = if (active) 1.dp else 0.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) {
                                if (idx == 2 && isGrabberRunning) ProGreen else cs.primary
                            } else {
                                cs.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionSearchRow(
    query: String,
    isLoading: Boolean,
    onQueryChange: (String) -> Unit,
    onSubmitServerSearch: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(13.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.outline.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = cs.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = "课程号 / 课程名 / 教师姓名（支持教务服务端检索）",
                        fontSize = 13.sp,
                        color = cs.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = cs.onSurface, fontSize = 13.sp),
                    cursorBrush = SolidColor(cs.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmitServerSearch() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("selection_search_input")
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = {
                        onQueryChange("")
                        onSubmitServerSearch()
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "清除搜索", modifier = Modifier.size(16.dp))
                }
            }
            TextButton(
                onClick = onSubmitServerSearch,
                enabled = !isLoading,
                modifier = Modifier.testTag("selection_search_submit"),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
            ) {
                Text("查询", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SelectionEmptyStateCard(
    notice: String,
    isLoading: Boolean,
    hasDefaultGradeFilter: Boolean,
    chosenCount: Int,
    onRetry: () -> Unit,
    onTryClearGrade: () -> Unit,
    onViewChosen: () -> Unit,
    onOpenWeb: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.outline.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = cs.primary.copy(alpha = 0.7f),
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = notice.ifBlank { "当前分类下暂无可选课程" },
                fontSize = 13.sp,
                color = cs.onSurface,
                lineHeight = 19.sp
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (hasDefaultGradeFilter) {
                    Button(
                        onClick = onTryClearGrade,
                        enabled = !isLoading,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.FilterAltOff, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("不限年级重试", fontSize = 12.sp)
                    }
                } else {
                    Button(
                        onClick = onRetry,
                        enabled = !isLoading,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("重新拉取", fontSize = 12.sp)
                    }
                }
                if (chosenCount > 0) {
                    OutlinedButton(
                        onClick = onViewChosen,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("查看已选 ($chosenCount)", fontSize = 12.sp)
                    }
                } else {
                    OutlinedButton(
                        onClick = onOpenWeb,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("看原页", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun GrabberMonitorControlCard(
    isRunning: Boolean,
    attempts: Int,
    refreshIntervalSec: Int,
    countdownRemainingSec: Int,
    targetCount: Int,
    onToggleRun: () -> Unit,
    onSelectInterval: (Int) -> Unit,
    onStartCountdown: (Int) -> Unit,
    onCancelCountdown: () -> Unit,
    onAddTarget: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = cs.surface,
        border = BorderStroke(
            1.dp,
            if (isRunning) ProGreen.copy(alpha = 0.65f) else cs.outline.copy(alpha = 0.7f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
                        text = if (isRunning) "直连 API 监控运行中（第 $attempts 轮）"
                        else if (countdownRemainingSec > 0) "倒计时开抢：${countdownRemainingSec}s"
                        else "原生接口捡漏引擎",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isRunning) ProGreen else cs.onSurface
                    )
                    Text(
                        text = "直接请求正方余量接口，发现空位自动提交选课（已内置 ≥3s 安全间隔）",
                        fontSize = 11.sp,
                        color = cs.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (isRunning) ProGreen else cs.outline)
                )
            }

            // Polling interval selector pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("轮询间隔", fontSize = 12.sp, color = cs.onSurfaceVariant)
                listOf(3, 5, 10, 15).forEach { sec ->
                    val selected = refreshIntervalSec == sec
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) cs.primary else cs.surfaceVariant,
                        modifier = Modifier.clickable { onSelectInterval(sec) }
                    ) {
                        Text(
                            text = "${sec}s",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) Color.White else cs.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onToggleRun,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRunning) ProRed else cs.primary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .testTag("grabber_start_stop_button"),
                    shape = RoundedCornerShape(11.dp)
                ) {
                    Icon(
                        imageVector = if (isRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isRunning) "停止监控" else "开始监控 ($targetCount)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = onAddTarget,
                    modifier = Modifier
                        .height(42.dp)
                        .testTag("grabber_add_target_button"),
                    shape = RoundedCornerShape(11.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "添加目标", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("添加目标", fontSize = 13.sp)
                }
            }

            // Countdown row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.Timer, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(14.dp))
                Text("定时开抢", fontSize = 11.sp, color = cs.onSurfaceVariant)
                if (countdownRemainingSec > 0) {
                    TextButton(
                        onClick = onCancelCountdown,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text("取消倒计时 (${countdownRemainingSec}s)", fontSize = 11.sp, color = ProRed)
                    }
                } else {
                    listOf(10 to "10秒后", 60 to "1分钟后").forEach { (sec, label) ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = cs.surfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.clickable { onStartCountdown(sec) }
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                color = cs.onSurface,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GrabTargetItemCard(
    target: GrabTargetEntity,
    onDelete: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isDone = target.status == "SELECTED"
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = cs.surface,
        border = BorderStroke(
            1.dp,
            if (isDone) ProGreen.copy(alpha = 0.55f) else cs.outline.copy(alpha = 0.7f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmallTagBadge(
                        text = "P${target.priority}",
                        color = if (isDone) ProGreen else cs.primary
                    )
                    Text(
                        text = target.code,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = cs.onSurface
                    )
                    SmallTagBadge(
                        text = if (isDone) "已选上" else "监控中",
                        color = if (isDone) ProGreen else ProOrange
                    )
                }
                val details = listOfNotNull(
                    target.teacherFilterCsv.takeIf { it.isNotBlank() }?.let { "教师: $it" },
                    target.timeFilterCsv.takeIf { it.isNotBlank() }?.let { "时间: $it" }
                ).joinToString(" · ")
                if (details.isNotBlank()) {
                    Text(
                        text = details,
                        fontSize = 11.sp,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "删除监控目标",
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}
