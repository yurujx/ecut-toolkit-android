package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CourseEntity
import com.example.data.local.CourseReminderEntity
import com.example.data.local.SemesterConfig
import com.example.ui.components.EmptySyncStateCard
import com.example.ui.components.FloatingToastPill
import com.example.ui.theme.ProGreen
import com.example.ui.theme.ProOrange
import com.example.ui.theme.assignNonAdjacentCourseStyles
import com.example.ui.theme.canonicalCourseKey
import com.example.ui.theme.morandiStyleAt
import com.example.ui.theme.normalizeCourseNameForMatch
import com.example.ui.theme.pickCourseStyleIndex
import com.example.util.ScheduleAndExportUtils
import com.example.viewmodel.EcutViewModel
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private data class SemesterSwitchPrompt(
    val targetYear: Int,
    val targetTerm: Int,
    val isNext: Boolean,
    val initialWeekOverride: Int,
    val initialDayOverride: Int? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    viewModel: EcutViewModel,
    selectedYear: Int,
    selectedTerm: Int,
    semesterConfig: SemesterConfig,
    previewWeek: Int,
    viewMode: String,
    selectedDayIdx: Int,
    fontScale: Float,
    courses: List<CourseEntity>,
    reminders: List<CourseReminderEntity>,
    courseColorOverrides: Map<String, Int> = emptyMap(),
    showWeekend: Boolean = true,
    preClassNotifyEnabled: Boolean,
    preClassLeadMinutes: Int,
    toastMsg: Pair<String, String>?,
    onRequestNotificationPermission: (() -> Unit) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val primary = MaterialTheme.colorScheme.primary

    var showSettingsSheet by remember { mutableStateOf(false) }
    var showWeekMenu by remember { mutableStateOf(false) }
    var showManualCourseSheet by remember { mutableStateOf(false) }
    var editingCourse by remember { mutableStateOf<CourseEntity?>(null) }
    var showRemindersHub by remember { mutableStateOf(false) }
    var showAddReminderSheet by remember { mutableStateOf(false) }
    var editingReminder by remember { mutableStateOf<CourseReminderEntity?>(null) }
    var reminderPresetCourse by remember { mutableStateOf("") }
    var reminderPresetTriggerMillis by remember { mutableStateOf<Long?>(null) }
    var inspectedCourse by remember { mutableStateOf<CourseEntity?>(null) }
    var semesterSwitchPrompt by remember { mutableStateOf<SemesterSwitchPrompt?>(null) }

    // Zero-permission SAF file picker for JSON / ICS schedule import
    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importScheduleFromUri(context, uri)
        }
    }

    val pendingReminders = remember(reminders) { reminders.filter { !it.isDone } }
    val courseStyles = remember(courses, courseColorOverrides) {
        assignNonAdjacentCourseStyles(courses, courseColorOverrides)
    }

    val (curAcademicY, curAcademicT) = remember { ScheduleAndExportUtils.getCurrentAcademicSemester() }
    val isCurrentSem = selectedYear == curAcademicY && selectedTerm == curAcademicT
    val weekStatus = remember(semesterConfig.firstMonday, semesterConfig.totalWeeks) {
        ScheduleAndExportUtils.getWeekStatus(semesterConfig.firstMonday, semesterConfig.totalWeeks)
    }

    val totalWeeks = semesterConfig.totalWeeks.coerceAtLeast(1)
    val weekPagerState = rememberPagerState(
        initialPage = (previewWeek - 1).coerceIn(0, totalWeeks - 1),
        pageCount = { totalWeeks }
    )

    LaunchedEffect(weekPagerState) {
        snapshotFlow { weekPagerState.currentPage + 1 }
            .distinctUntilChanged()
            .collect { wk ->
                if (wk != previewWeek) viewModel.setPreviewWeek(wk)
            }
    }

    // Instant scroll for dropdown / multi-week jumps; smooth animation only for ±1 adjacent steps
    LaunchedEffect(previewWeek, totalWeeks) {
        val target = (previewWeek - 1).coerceIn(0, totalWeeks - 1)
        if (weekPagerState.currentPage != target) {
            if (abs(weekPagerState.currentPage - target) > 1) {
                weekPagerState.scrollToPage(target)
            } else {
                weekPagerState.animateScrollToPage(target)
            }
        }
    }

    val dayPagerState = rememberPagerState(
        initialPage = selectedDayIdx.coerceIn(0, 6),
        pageCount = { 7 }
    )
    LaunchedEffect(dayPagerState) {
        snapshotFlow { dayPagerState.currentPage }
            .distinctUntilChanged()
            .collect { d ->
                if (d != selectedDayIdx) viewModel.setSelectedDayIndex(d)
            }
    }
    LaunchedEffect(selectedDayIdx) {
        if (dayPagerState.currentPage != selectedDayIdx) {
            dayPagerState.animateScrollToPage(selectedDayIdx)
        }
    }

    fun buildAdjacentSemesterPrompt(isNext: Boolean, forDayMode: Boolean): SemesterSwitchPrompt {
        val (nextY, nextT) = if (isNext) {
            if (selectedTerm == 1) selectedYear to 2 else (selectedYear + 1) to 1
        } else {
            if (selectedTerm == 2) selectedYear to 1 else (selectedYear - 1) to 2
        }
        return SemesterSwitchPrompt(
            targetYear = nextY,
            targetTerm = nextT,
            isNext = isNext,
            initialWeekOverride = if (isNext) 1 else -1,
            initialDayOverride = if (forDayMode) (if (isNext) 0 else 6) else null
        )
    }

    // Over-scroll edge drag detector on Week 1 left edge & Last Week right edge
    val edgeThresholdPx = with(density) { 68.dp.toPx() }
    val weekEdgeScrollConnection = remember(weekPagerState, totalWeeks, selectedYear, selectedTerm, edgeThresholdPx) {
        object : NestedScrollConnection {
            private var accumulated = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && semesterSwitchPrompt == null) {
                    val atFirst = weekPagerState.currentPage == 0 && available.x > 0f
                    val atLast = weekPagerState.currentPage == totalWeeks - 1 && available.x < 0f
                    if (atFirst || atLast) {
                        accumulated += available.x
                        if (accumulated >= edgeThresholdPx) {
                            accumulated = 0f
                            semesterSwitchPrompt = buildAdjacentSemesterPrompt(isNext = false, forDayMode = false)
                        } else if (accumulated <= -edgeThresholdPx) {
                            accumulated = 0f
                            semesterSwitchPrompt = buildAdjacentSemesterPrompt(isNext = true, forDayMode = false)
                        }
                    } else {
                        accumulated = 0f
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                accumulated = 0f
                return Velocity.Zero
            }
        }
    }

    // Over-scroll edge drag detector in Day mode (Week 1 Mon left edge / Last Week Sun right edge)
    val dayEdgeScrollConnection = remember(dayPagerState, previewWeek, totalWeeks, selectedYear, selectedTerm, edgeThresholdPx) {
        object : NestedScrollConnection {
            private var accumulated = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && semesterSwitchPrompt == null) {
                    val atFirstDayOfSem = previewWeek == 1 && dayPagerState.currentPage == 0 && available.x > 0f
                    val atLastDayOfSem = previewWeek == totalWeeks && dayPagerState.currentPage == 6 && available.x < 0f
                    if (atFirstDayOfSem || atLastDayOfSem) {
                        accumulated += available.x
                        if (accumulated >= edgeThresholdPx) {
                            accumulated = 0f
                            semesterSwitchPrompt = buildAdjacentSemesterPrompt(isNext = false, forDayMode = true)
                        } else if (accumulated <= -edgeThresholdPx) {
                            accumulated = 0f
                            semesterSwitchPrompt = buildAdjacentSemesterPrompt(isNext = true, forDayMode = true)
                        }
                    } else {
                        accumulated = 0f
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                accumulated = 0f
                return Velocity.Zero
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Clean Single-Row Schedule Control Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .clickable { showWeekMenu = true }
                                .testTag("week_selector_btn"),
                            color = primary.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(9.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "第 $previewWeek 周",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.5.sp,
                                    color = primary
                                )
                                if (isCurrentSem && weekStatus.inRange && previewWeek == weekStatus.week) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(ProGreen)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ExpandMore,
                                    contentDescription = "选择周次",
                                    tint = primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        DropdownMenu(expanded = showWeekMenu, onDismissRequest = { showWeekMenu = false }) {
                            Text(
                                text = "${selectedYear}-${selectedYear + 1} ${if (selectedTerm == 1) "上" else "下"}学期",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                            for (w in 1..totalWeeks) {
                                val cnt = courses.count { it.weeks.contains(w) }
                                val isCur = isCurrentSem && weekStatus.inRange && w == weekStatus.week
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "第 $w 周 ($cnt 门课${if (isCur) " · 本周" else ""})",
                                            fontWeight = if (w == previewWeek) FontWeight.Bold else FontWeight.Normal,
                                            color = if (w == previewWeek) primary else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        showWeekMenu = false
                                        viewModel.setPreviewWeek(w)
                                        scope.launch {
                                            weekPagerState.scrollToPage((w - 1).coerceIn(0, totalWeeks - 1))
                                        }
                                    }
                                )
                            }
                        }
                    }

                    if (!isCurrentSem || previewWeek != weekStatus.week) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { viewModel.jumpToCurrentWeekAndToday() }
                                .testTag("jump_this_week_btn"),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Default.MyLocation, contentDescription = "回到本周", tint = primary, modifier = Modifier.size(13.dp))
                                Text("本周", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = primary)
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val viewModes = listOf("week" to "周表", "day" to "日程")
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier.testTag("schedule_view_mode_segmented")
                    ) {
                        viewModes.forEachIndexed { idx, (mode, label) ->
                            val active = viewMode == mode
                            SegmentedButton(
                                selected = active,
                                onClick = { viewModel.setScheduleViewMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = viewModes.size),
                                icon = {},
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = primary.copy(alpha = 0.14f),
                                    activeContentColor = primary,
                                    inactiveContainerColor = MaterialTheme.colorScheme.surface,
                                    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("view_mode_$mode")
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { showSettingsSheet = true },
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("toggle_schedule_config_btn")
                    ) {
                        BadgedBox(
                            badge = {
                                if (pendingReminders.isNotEmpty()) {
                                    Badge(containerColor = ProOrange) {
                                        Text("${pendingReminders.size}", color = Color.White, fontSize = 9.sp)
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "课表设置、加课、提醒与导出",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Main Content Area
            if (courses.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    EmptySyncStateCard(
                        icon = Icons.Default.CalendarMonth,
                        title = "${selectedYear}-${selectedYear + 1} ${if (selectedTerm == 1) "上" else "下"}学期暂无课表",
                        subtitle = "登录正方教务自动同步真实课表，也可点击右上角课表设置手动添加课程或导入本地 JSON / ICS 文件。",
                        buttonLabel = "登录教务并同步课表",
                        accentColor = primary,
                        onActionClick = { viewModel.syncFromJwglxtNow() },
                        secondaryLabel = "导入本地 JSON / ICS 课表",
                        onSecondaryClick = {
                            importFileLauncher.launch(arrayOf("application/json", "text/calendar", "text/*", "*/*"))
                        }
                    )
                }
            } else if (viewMode == "week") {
                HorizontalPager(
                    state = weekPagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .nestedScroll(weekEdgeScrollConnection)
                ) { pageIndex ->
                    val pageWeek = pageIndex + 1
                    val pageDates = remember(semesterConfig.firstMonday, pageWeek) {
                        ScheduleAndExportUtils.getWeekDayDates(semesterConfig.firstMonday, pageWeek)
                    }
                    val pageWeekCourses = remember(courses, pageWeek) {
                        courses.filter { !it.isPracticeCourse && it.weeks.contains(pageWeek) }
                    }
                    val pagePractice = remember(courses, pageWeek) {
                        courses.filter { it.isPracticeCourse && it.weeks.contains(pageWeek) }.distinctBy { it.cleanName }
                    }
                    val pageWeekReminders = remember(pendingReminders, semesterConfig.firstMonday, pageWeek, totalWeeks) {
                        filterRemindersForWeek(pendingReminders, semesterConfig.firstMonday, pageWeek, totalWeeks)
                    }
                    val highlightedIds = remember(pageWeekCourses, pageWeekReminders, semesterConfig.firstMonday) {
                        computeExactWeekHighlightedCourseIds(pageWeekCourses, pageWeekReminders, semesterConfig.firstMonday)
                    }
                    val daysWithReminders = remember(pageWeekReminders, semesterConfig.firstMonday) {
                        computeDaysWithReminders(pageWeekReminders, semesterConfig.firstMonday)
                    }
                    val expandTo12 = remember(pageWeekReminders) {
                        shouldForceExpandTo12Sections(pageWeekReminders)
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        CompactReminderBanner(
                            reminders = pageWeekReminders,
                            onSetReminderDone = { rem, done -> viewModel.setReminderDone(rem, done) },
                            onEditReminder = { rem ->
                                editingReminder = rem
                                reminderPresetCourse = rem.courseName
                                reminderPresetTriggerMillis = rem.triggerAtMillis
                                showAddReminderSheet = true
                            }
                        )

                        WeekTimetableGrid(
                            weekCourses = pageWeekCourses,
                            dayDates = pageDates,
                            showWeekend = showWeekend,
                            fontScale = fontScale,
                            courseStyles = courseStyles,
                            highlightedCourseIds = highlightedIds,
                            daysWithReminders = daysWithReminders,
                            forceExpandTo12Sections = expandTo12,
                            onCourseClick = { inspectedCourse = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )

                        if (pagePractice.isNotEmpty()) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                color = primary.copy(alpha = 0.09f),
                                shape = RoundedCornerShape(9.dp),
                                border = BorderStroke(0.6.dp, primary.copy(alpha = 0.3f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { inspectedCourse = pagePractice.first() }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("实践课", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = primary)
                                    Text(
                                        text = pagePractice.joinToString(" · ") { "${it.cleanName}(${it.teacher})" },
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                val dayNames = listOf("一", "二", "三", "四", "五", "六", "日")
                val dayDates = remember(semesterConfig.firstMonday, previewWeek) {
                    ScheduleAndExportUtils.getWeekDayDates(semesterConfig.firstMonday, previewWeek)
                }
                val weekCourses = remember(courses, previewWeek) {
                    courses.filter { !it.isPracticeCourse && it.weeks.contains(previewWeek) }
                }
                val weekPendingReminders = remember(pendingReminders, semesterConfig.firstMonday, previewWeek, totalWeeks) {
                    filterRemindersForWeek(pendingReminders, semesterConfig.firstMonday, previewWeek, totalWeeks)
                }
                val weekHighlightedIds = remember(weekCourses, weekPendingReminders, semesterConfig.firstMonday) {
                    computeExactWeekHighlightedCourseIds(weekCourses, weekPendingReminders, semesterConfig.firstMonday)
                }
                val weekReminderDays = remember(weekPendingReminders, semesterConfig.firstMonday) {
                    computeDaysWithReminders(weekPendingReminders, semesterConfig.firstMonday)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    for (idx in 0..6) {
                        val hasCourse = weekCourses.any { it.day == idx + 1 }
                        val hasRem = (idx + 1) in weekReminderDays
                        val (dateStr, isToday) = dayDates.getOrElse(idx) { "" to false }
                        val isSelected = idx == dayPagerState.currentPage
                        val shortDate = dateStr.substringAfter("/", dateStr)

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .border(
                                    width = if (isToday && !isSelected) 1.2.dp else 0.dp,
                                    color = if (isToday && !isSelected) primary else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { scope.launch { dayPagerState.animateScrollToPage(idx) } }
                                .padding(vertical = 7.dp)
                                .testTag("day_tab_$idx"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = dayNames[idx],
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = shortDate,
                                fontSize = 10.sp,
                                color = if (isSelected) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(if (!hasCourse) Color.Transparent else if (isSelected) Color.White else primary)
                                )
                                if (hasRem) {
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(if (isSelected) Color.White else ProOrange)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)

                HorizontalPager(
                    state = dayPagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .nestedScroll(dayEdgeScrollConnection)
                ) { pageDay ->
                    val targetDay = pageDay + 1
                    val dayCourses = remember(weekCourses, targetDay) {
                        weekCourses
                            .filter { it.day == targetDay }
                            .sortedBy { it.sections.firstOrNull() ?: 1 }
                    }
                    val dayReminders = remember(weekPendingReminders, semesterConfig.firstMonday, targetDay) {
                        weekPendingReminders.filter { rem ->
                            reminderDayOfWeek(rem.triggerAtMillis) == targetDay
                        }
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        CompactReminderBanner(
                            reminders = dayReminders,
                            onSetReminderDone = { rem, done -> viewModel.setReminderDone(rem, done) },
                            onEditReminder = { rem ->
                                editingReminder = rem
                                reminderPresetCourse = rem.courseName
                                reminderPresetTriggerMillis = rem.triggerAtMillis
                                showAddReminderSheet = true
                            }
                        )

                        if (dayCourses.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = "周${dayNames[pageDay]}（${dayDates.getOrNull(pageDay)?.first ?: ""}）无排课",
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(dayCourses, key = { it.id }) { course ->
                                    val key = canonicalCourseKey(course.name, course.teacher)
                                    DayCourseCard(
                                        course = course,
                                        fontScale = fontScale,
                                        style = courseStyles[key],
                                        hasReminder = course.id in weekHighlightedIds,
                                        onClick = { inspectedCourse = course }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingToastPill(
            toast = toastMsg,
            onDismiss = { viewModel.dismissScheduleToast() },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    // Confirm Semester Switch Dialog triggered by edge over-scroll
    semesterSwitchPrompt?.let { prompt ->
        val semLabel = "${prompt.targetYear}-${prompt.targetYear + 1} ${if (prompt.targetTerm == 1) "上" else "下"}学期"
        AlertDialog(
            onDismissRequest = { semesterSwitchPrompt = null },
            title = {
                Text(
                    text = if (prompt.isNext) "切换到下一学期？" else "切换到上一学期？",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text("已滑到当前学期边界，是否切换至「$semLabel」？")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val p = prompt
                        semesterSwitchPrompt = null
                        viewModel.selectSemester(
                            year = p.targetYear,
                            term = p.targetTerm,
                            initialWeekOverride = p.initialWeekOverride,
                            initialDayOverride = p.initialDayOverride
                        )
                    }
                ) {
                    Text("确认切换", fontWeight = FontWeight.Bold, color = primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { semesterSwitchPrompt = null }) { Text("取消") }
            }
        )
    }

    inspectedCourse?.let { course ->
        val courseKey = canonicalCourseKey(course.name, course.teacher)
        val normCourse = normalizeCourseNameForMatch(course.name)
        val attached = reminders.filter {
            val rn = normalizeCourseNameForMatch(it.courseName)
            rn.isNotEmpty() && (rn == normCourse || rn.contains(normCourse) || normCourse.contains(rn))
        }
        val (pinned, others) = attached.partition { rem ->
            if (rem.isDone) return@partition false
            val wkDay = reminderWeekAndDay(rem.triggerAtMillis, semesterConfig.firstMonday, totalWeeks)
            wkDay != null && wkDay.first == previewWeek
        }
        val resolvedStyle = courseStyles[courseKey] ?: morandiStyleAt(pickCourseStyleIndex(courseKey))

        CourseDetailBottomSheet(
            course = course,
            currentWeek = previewWeek,
            allSemesterCourses = courses,
            selectedColorOverride = courseColorOverrides[courseKey],
            resolvedStyle = resolvedStyle,
            pinnedActiveReminders = pinned,
            otherReminders = others,
            onSelectColorOverride = { idx -> viewModel.setCourseColorOverride(courseKey, idx) },
            onAddReminder = {
                editingReminder = null
                reminderPresetCourse = course.cleanName
                reminderPresetTriggerMillis = computeCoursePresetTriggerMillis(course, semesterConfig.firstMonday, previewWeek)
                showAddReminderSheet = true
            },
            onEditReminder = { rem ->
                editingReminder = rem
                reminderPresetCourse = rem.courseName
                reminderPresetTriggerMillis = rem.triggerAtMillis
                showAddReminderSheet = true
            },
            onToggleReminderDone = { viewModel.toggleReminderDone(it) },
            onDeleteReminder = { viewModel.deleteReminder(it) },
            onEditCourse = {
                editingCourse = course
                showManualCourseSheet = true
            },
            onDeleteSingleWeek = { viewModel.deleteCourseSingleWeek(course, previewWeek) },
            onDeleteSlotAllWeeks = { viewModel.deleteCourse(course) },
            onDeleteAllMatchingTeacher = { viewModel.deleteAllMatchingCourses(course) },
            onDismiss = { inspectedCourse = null }
        )
    }

    if (showManualCourseSheet) {
        ManualCourseBottomSheet(
            editingCourse = editingCourse,
            totalWeeks = semesterConfig.totalWeeks,
            onSave = { id, name, teacher, pos, day, s1, s2, w1, w2, wType ->
                viewModel.addOrUpdateManualCourse(id, name, teacher, pos, day, s1, s2, w1, w2, wType)
            },
            onDismiss = {
                showManualCourseSheet = false
                editingCourse = null
            }
        )
    }

    if (showAddReminderSheet) {
        val currentEditing = editingReminder
        AddReminderBottomSheet(
            editingReminder = currentEditing,
            presetCourseName = reminderPresetCourse,
            presetTriggerMillis = reminderPresetTriggerMillis,
            onSave = { courseName, title, note, triggerMs, leadMins ->
                onRequestNotificationPermission {
                    if (currentEditing != null) {
                        viewModel.updateCourseReminder(currentEditing, courseName, title, note, triggerMs, leadMins)
                    } else {
                        viewModel.addCourseReminder(courseName, title, note, triggerMs, leadMins)
                    }
                }
            },
            onDismiss = {
                showAddReminderSheet = false
                editingReminder = null
                reminderPresetTriggerMillis = null
            }
        )
    }

    if (showRemindersHub) {
        RemindersHubBottomSheet(
            reminders = reminders,
            preClassNotifyEnabled = preClassNotifyEnabled,
            preClassLeadMinutes = preClassLeadMinutes,
            onTogglePreClassNotify = { enabled ->
                if (enabled) {
                    onRequestNotificationPermission { viewModel.setPreClassNotifyEnabled(true) }
                } else {
                    viewModel.setPreClassNotifyEnabled(false)
                }
            },
            onSelectPreClassLeadMinutes = { viewModel.setPreClassLeadMinutes(it) },
            onAddNewReminder = {
                editingReminder = null
                reminderPresetCourse = ""
                reminderPresetTriggerMillis = null
                showAddReminderSheet = true
            },
            onEditReminder = { rem ->
                editingReminder = rem
                reminderPresetCourse = rem.courseName
                reminderPresetTriggerMillis = rem.triggerAtMillis
                showAddReminderSheet = true
            },
            onToggleReminderDone = { viewModel.toggleReminderDone(it) },
            onDeleteReminder = { viewModel.deleteReminder(it) },
            onDismiss = { showRemindersHub = false }
        )
    }

    if (showSettingsSheet) {
        ScheduleSettingsBottomSheet(
            selectedYear = selectedYear,
            selectedTerm = selectedTerm,
            curAcademicY = curAcademicY,
            semesterConfig = semesterConfig,
            fontScale = fontScale,
            showWeekend = showWeekend,
            pendingReminderCount = pendingReminders.size,
            preClassNotifyEnabled = preClassNotifyEnabled,
            onToggleShowWeekend = { viewModel.setShowWeekend(it) },
            onAddManualCourse = {
                showSettingsSheet = false
                editingCourse = null
                showManualCourseSheet = true
            },
            onOpenRemindersHub = {
                showSettingsSheet = false
                showRemindersHub = true
            },
            onSelectSemester = { y, t -> viewModel.selectSemester(y, t) },
            onPickFirstMondayMillis = { millis -> viewModel.updateFirstMondayFromPickerMillis(millis) },
            onUpdateFontScale = { scale -> viewModel.updateScheduleFontScale(scale) },
            onUpdateTotalWeeks = { viewModel.updateTotalWeeks(it) },
            onToggleBanner = { viewModel.toggleScheduleBanner(it) },
            onTogglePrac = { viewModel.toggleSchedulePrac(it) },
            onTogglePreClassNotify = { enabled ->
                if (enabled) {
                    onRequestNotificationPermission { viewModel.setPreClassNotifyEnabled(true) }
                } else {
                    viewModel.setPreClassNotifyEnabled(false)
                }
            },
            onExportIcs = {
                showSettingsSheet = false
                viewModel.exportScheduleIcs(context)
            },
            onExportExcel = {
                showSettingsSheet = false
                viewModel.exportScheduleExcel(context)
            },
            onExportJson = {
                showSettingsSheet = false
                viewModel.exportScheduleJson(context)
            },
            onImportFile = {
                showSettingsSheet = false
                importFileLauncher.launch(arrayOf("application/json", "text/calendar", "text/*", "*/*"))
            },
            onDismiss = { showSettingsSheet = false }
        )
    }
}

// --- Exact Reminder Matching & Time Helpers ---

private fun reminderDayOfWeek(triggerAtMillis: Long): Int {
    val cal = Calendar.getInstance().apply { timeInMillis = triggerAtMillis }
    val dow = cal.get(Calendar.DAY_OF_WEEK)
    return if (dow == Calendar.SUNDAY) 7 else dow - 1
}

private fun reminderWeekAndDay(triggerAtMillis: Long, firstMondayStr: String, totalWeeks: Int): Pair<Int, Int>? {
    if (firstMondayStr.isBlank()) return null
    val startMon = ScheduleAndExportUtils.parseLocalDate(firstMondayStr)
    val cal = Calendar.getInstance().apply { timeInMillis = triggerAtMillis }
    val targetDayMidnight = Calendar.getInstance().apply {
        set(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val diffDays = Math.round((targetDayMidnight.timeInMillis - startMon.timeInMillis) / 86_400_000.0).toInt()
    val week = Math.floor(diffDays / 7.0).toInt() + 1
    if (week !in 1..totalWeeks.coerceAtLeast(1)) return null
    val dow = cal.get(Calendar.DAY_OF_WEEK)
    val day = if (dow == Calendar.SUNDAY) 7 else dow - 1
    return week to day
}

private fun filterRemindersForWeek(
    pendingReminders: List<CourseReminderEntity>,
    firstMondayStr: String,
    week: Int,
    totalWeeks: Int
): List<CourseReminderEntity> {
    return pendingReminders.filter { rem ->
        val wd = reminderWeekAndDay(rem.triggerAtMillis, firstMondayStr, totalWeeks)
        wd != null && wd.first == week
    }
}

private fun computeDaysWithReminders(
    weekReminders: List<CourseReminderEntity>,
    firstMondayStr: String
): Set<Int> {
    if (firstMondayStr.isBlank()) return emptySet()
    return weekReminders.map { reminderDayOfWeek(it.triggerAtMillis) }.toSet()
}

private fun shouldForceExpandTo12Sections(weekReminders: List<CourseReminderEntity>): Boolean {
    val eveningCutoff = 20 * 60 + 40 // 20:40 (end of section 10)
    val now = Calendar.getInstance()
    val nowMins = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
    if (nowMins >= eveningCutoff) return true
    return weekReminders.any { rem ->
        val c = Calendar.getInstance().apply { timeInMillis = rem.triggerAtMillis }
        c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE) >= eveningCutoff
    }
}

/**
 * Exact (week, day, nearest/next section) reminder bell matching:
 * Each pending reminder highlights ONLY the single closest matching course slot in that week,
 * eliminating false positives across all weeks and sibling slots.
 */
private fun computeExactWeekHighlightedCourseIds(
    weekCourses: List<CourseEntity>,
    weekReminders: List<CourseReminderEntity>,
    firstMondayStr: String
): Set<Long> {
    if (weekCourses.isEmpty() || weekReminders.isEmpty() || firstMondayStr.isBlank()) return emptySet()
    val highlighted = mutableSetOf<Long>()

    fun sectionStartMinute(sec: Int): Int {
        val hhmm = ScheduleAndExportUtils.SECTIONS.getOrNull(sec - 1)?.startTime ?: "08:00"
        val sp = hhmm.split(":")
        return (sp.getOrNull(0)?.toIntOrNull() ?: 8) * 60 + (sp.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    for (rem in weekReminders) {
        val remNorm = normalizeCourseNameForMatch(rem.courseName)
        if (remNorm.isEmpty()) continue

        val exactMatches = weekCourses.filter { normalizeCourseNameForMatch(it.name) == remNorm }
        val candidates = exactMatches.ifEmpty {
            weekCourses.filter {
                val cn = normalizeCourseNameForMatch(it.name)
                cn.isNotEmpty() && (cn.contains(remNorm) || remNorm.contains(cn))
            }
        }
        if (candidates.isEmpty()) continue

        val remCal = Calendar.getInstance().apply { timeInMillis = rem.triggerAtMillis }
        val remDay = reminderDayOfWeek(rem.triggerAtMillis)
        val remMin = remCal.get(Calendar.HOUR_OF_DAY) * 60 + remCal.get(Calendar.MINUTE)

        val sameDay = candidates.filter { it.day == remDay }
        val chosen = if (sameDay.isNotEmpty()) {
            // Prefer next upcoming/ongoing slot on the same day, else nearest earlier slot on the same day
            sameDay
                .filter { sectionStartMinute(it.sections.lastOrNull() ?: 1) + 45 >= remMin }
                .minByOrNull { sectionStartMinute(it.sections.firstOrNull() ?: 1) }
                ?: sameDay.minByOrNull { abs(sectionStartMinute(it.sections.firstOrNull() ?: 1) - remMin) }
        } else {
            // Otherwise pick the next upcoming slot later in the same week, or nearest slot in that week
            candidates
                .filter { (it.day ?: 8) > remDay }
                .minWithOrNull(compareBy<CourseEntity> { it.day ?: 8 }.thenBy { it.sections.firstOrNull() ?: 99 })
                ?: candidates.minByOrNull { abs((it.day ?: 1) - remDay) }
        }
        chosen?.let { highlighted.add(it.id) }
    }
    return highlighted
}

private fun computeCoursePresetTriggerMillis(
    course: CourseEntity,
    firstMondayStr: String,
    week: Int
): Long {
    val startMon = ScheduleAndExportUtils.parseLocalDate(firstMondayStr)
    val dayOffset = ((course.day ?: 1) - 1).coerceIn(0, 6)
    val firstSec = course.sections.firstOrNull() ?: 1
    val startTime = ScheduleAndExportUtils.SECTIONS.getOrNull(firstSec - 1)?.startTime ?: "08:00"
    val sp = startTime.split(":")
    val hour = sp.getOrNull(0)?.toIntOrNull() ?: 8
    val minute = sp.getOrNull(1)?.toIntOrNull() ?: 0
    return (startMon.clone() as Calendar).apply {
        add(Calendar.DAY_OF_MONTH, (week - 1) * 7 + dayOffset)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleSettingsBottomSheet(
    selectedYear: Int,
    selectedTerm: Int,
    curAcademicY: Int,
    semesterConfig: SemesterConfig,
    fontScale: Float,
    showWeekend: Boolean,
    pendingReminderCount: Int,
    preClassNotifyEnabled: Boolean,
    onToggleShowWeekend: (Boolean) -> Unit,
    onAddManualCourse: () -> Unit,
    onOpenRemindersHub: () -> Unit,
    onSelectSemester: (Int, Int) -> Unit,
    onPickFirstMondayMillis: (Long) -> Unit,
    onUpdateFontScale: (Float) -> Unit,
    onUpdateTotalWeeks: (Int) -> Unit,
    onToggleBanner: (Boolean) -> Unit,
    onTogglePrac: (Boolean) -> Unit,
    onTogglePreClassNotify: (Boolean) -> Unit,
    onExportIcs: () -> Unit,
    onExportExcel: () -> Unit,
    onExportJson: () -> Unit,
    onImportFile: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val primary = MaterialTheme.colorScheme.primary
    var showYearMenu by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "课表设置与工具",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val startCal = ScheduleAndExportUtils.parseLocalDate(semesterConfig.firstMonday)
                val endCal = (startCal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, semesterConfig.totalWeeks * 7 - 1) }
                val startStr = "${startCal.get(Calendar.MONTH) + 1}月${startCal.get(Calendar.DAY_OF_MONTH)}日"
                val endStr = "${endCal.get(Calendar.MONTH) + 1}月${endCal.get(Calendar.DAY_OF_MONTH)}日"
                Text(
                    text = "第1周 $startStr 起 · 共 ${semesterConfig.totalWeeks} 周至 $endStr",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = onAddManualCourse,
                    modifier = Modifier.weight(1f).testTag("schedule_add_course_btn"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("手动加课", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                }

                FilledTonalButton(
                    onClick = onOpenRemindersHub,
                    modifier = Modifier.weight(1f).testTag("schedule_reminders_btn"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (pendingReminderCount > 0) ProOrange.copy(alpha = 0.14f) else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (pendingReminderCount > 0) ProOrange else MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (pendingReminderCount > 0) "提醒与作业 ($pendingReminderCount)" else "提醒与作业",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("周表显示周末（7天 / 5天）", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        text = if (showWeekend) "当前显示周一至周日（7天）" else "当前仅显示周一至周五（5天）",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = showWeekend,
                    onCheckedChange = onToggleShowWeekend,
                    colors = SwitchDefaults.colors(checkedTrackColor = primary),
                    modifier = Modifier.testTag("toggle_weekend_btn")
                )
            }

            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)

            // Export & Import Actions
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onExportIcs,
                    modifier = Modifier.weight(1f).testTag("export_ics_btn"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = primary)
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("导出 ICS", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                }

                Button(
                    onClick = onExportExcel,
                    modifier = Modifier.weight(1f).testTag("export_schedule_excel_btn"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ProGreen)
                ) {
                    Icon(Icons.Default.TableView, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("导出 Excel", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onImportFile,
                    modifier = Modifier.weight(1f).testTag("import_schedule_file_btn"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("导入 JSON/ICS", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                }
                OutlinedButton(
                    onClick = onExportJson,
                    modifier = Modifier.weight(1f).testTag("export_schedule_json_btn"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("备份 JSON", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)

            // Font Size Adjustment Slider
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("课表字体大小", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${(fontScale * 100).roundToInt()}%",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = primary
                        )
                        if (abs(fontScale - 1.0f) > 0.02f) {
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onUpdateFontScale(1.0f) },
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "恢复默认",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
                Slider(
                    value = fontScale,
                    onValueChange = { onUpdateFontScale(it) },
                    valueRange = 0.85f..1.35f,
                    steps = 9,
                    colors = SliderDefaults.colors(
                        thumbColor = primary,
                        activeTrackColor = primary
                    ),
                    modifier = Modifier.testTag("schedule_font_slider")
                )
            }

            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)

            // Semester Year
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("目标学年", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Box {
                    OutlinedButton(onClick = { showYearMenu = true }, shape = RoundedCornerShape(8.dp)) {
                        Text("$selectedYear-${selectedYear + 1}学年", fontWeight = FontWeight.Bold)
                    }
                    DropdownMenu(expanded = showYearMenu, onDismissRequest = { showYearMenu = false }) {
                        for (yr in (curAcademicY + 1) downTo (curAcademicY - 3)) {
                            DropdownMenuItem(
                                text = { Text("$yr-${yr + 1}学年") },
                                onClick = {
                                    showYearMenu = false
                                    onSelectSemester(yr, selectedTerm)
                                }
                            )
                        }
                    }
                }
            }

            // Semester Term
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("学期分段", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(2.dp)
                ) {
                    listOf(1 to "上学期 (秋)", 2 to "下学期 (春)").forEach { (termVal, label) ->
                        val active = selectedTerm == termVal
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) MaterialTheme.colorScheme.surface else Color.Transparent)
                                .clickable { onSelectSemester(selectedYear, termVal) }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Native Calendar DatePicker Trigger for First Week Monday
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("第一周周一", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text("选任意日期将自动对齐至该周周一", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier.testTag("first_monday_picker_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarToday,
                        contentDescription = "选择日期",
                        tint = primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = semesterConfig.firstMonday,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Total Weeks Stepper
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("总周数", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "−",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = primary,
                        modifier = Modifier
                            .clickable { onUpdateTotalWeeks(-1) }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                    Text(
                        text = "${semesterConfig.totalWeeks} 周",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    Text(
                        text = "＋",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = primary,
                        modifier = Modifier
                            .clickable { onUpdateTotalWeeks(1) }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("课前自动系统通知", fontWeight = FontWeight.Medium, fontSize = 14.sp)
                    Text("提前推送未来课程上课提醒", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = preClassNotifyEnabled,
                    onCheckedChange = onTogglePreClassNotify,
                    colors = SwitchDefaults.colors(checkedTrackColor = ProGreen)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("ICS 导出包含周次横幅", fontWeight = FontWeight.Medium, fontSize = 14.sp)
                Switch(
                    checked = semesterConfig.includeBanner,
                    onCheckedChange = onToggleBanner,
                    colors = SwitchDefaults.colors(checkedTrackColor = primary)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("ICS 导出包含实践课程", fontWeight = FontWeight.Medium, fontSize = 14.sp)
                Switch(
                    checked = semesterConfig.includePrac,
                    onCheckedChange = onTogglePrac,
                    colors = SwitchDefaults.colors(checkedTrackColor = primary)
                )
            }
        }
    }

    if (showDatePicker) {
        val initialUtcMillis = remember(semesterConfig.firstMonday) {
            val parts = semesterConfig.firstMonday.split("-").mapNotNull { it.toIntOrNull() }
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                if (parts.size == 3) {
                    set(parts[0], parts[1] - 1, parts[2], 0, 0, 0)
                }
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { onPickFirstMondayMillis(it) }
                        showDatePicker = false
                    }
                ) {
                    Text("确定", fontWeight = FontWeight.Bold, color = primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("取消")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
