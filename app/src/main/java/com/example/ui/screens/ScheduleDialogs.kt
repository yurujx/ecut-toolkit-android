package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CourseEntity
import com.example.data.local.CourseReminderEntity
import com.example.data.local.PendingScheduleImport
import com.example.ui.theme.ProGreen
import com.example.ui.theme.ProOrange
import com.example.ui.theme.ProRed
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Compact top Reminder Banner shared by Week & Day schedule views.
 * - Checking an item marks it done immediately while holding strikethrough for 0.65s
 *   and fading out over 0.35s (~1s total). Tapping the circle again within 1s undoes completion.
 * - Hidden completely when there are no active or animating-out reminders.
 * - Tapping a reminder row opens the Edit Reminder sheet.
 */
@Composable
fun CompactReminderBanner(
    reminders: List<CourseReminderEntity>,
    onSetReminderDone: (CourseReminderEntity, Boolean) -> Unit,
    onEditReminder: (CourseReminderEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val isDark = isSystemInDarkTheme()
    val fmt = remember { SimpleDateFormat("M/d HH:mm", Locale.CHINA) }

    // Items currently animating completion (id -> snapshot)
    val animatingItems = remember { mutableStateMapOf<Long, CourseReminderEntity>() }
    val fadingOutIds = remember { mutableStateMapOf<Long, Boolean>() }
    val animJobs = remember { mutableMapOf<Long, Job>() }

    DisposableEffect(Unit) {
        onDispose {
            animJobs.values.forEach { it.cancel() }
            animJobs.clear()
        }
    }

    val visibleItems = remember(reminders, animatingItems.keys.toSet()) {
        val byId = LinkedHashMap<Long, CourseReminderEntity>()
        reminders.filter { !it.isDone }.forEach { byId[it.id] = it }
        animatingItems.forEach { (id, snap) ->
            if (!byId.containsKey(id)) byId[id] = snap
        }
        byId.values.sortedBy { it.triggerAtMillis }
    }

    if (visibleItems.isEmpty()) return

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("compact_reminder_banner"),
        shape = RoundedCornerShape(10.dp),
        color = ProOrange.copy(alpha = if (isDark) 0.16f else 0.09f),
        border = BorderStroke(0.75.dp, ProOrange.copy(alpha = 0.36f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            visibleItems.forEach { item ->
                val isAnimatingDone = animatingItems.containsKey(item.id)
                val isFadingOut = fadingOutIds[item.id] == true
                val targetAlpha = if (isFadingOut) 0f else 1f
                val animatedAlpha by animateFloatAsState(
                    targetValue = targetAlpha,
                    animationSpec = tween(durationMillis = 350),
                    label = "reminder_fade_${item.id}"
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(animatedAlpha)
                        .clip(RoundedCornerShape(7.dp))
                        .clickable {
                            if (!isAnimatingDone) onEditReminder(item)
                        }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Check circle (tap again within 1s to undo)
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (isAnimatingDone) ProOrange else Color.Transparent)
                            .border(1.5.dp, ProOrange, CircleShape)
                            .clickable {
                                if (isAnimatingDone) {
                                    // Undo completion within 1s
                                    animJobs.remove(item.id)?.cancel()
                                    animatingItems.remove(item.id)
                                    fadingOutIds.remove(item.id)
                                    onSetReminderDone(item, false)
                                } else {
                                    animatingItems[item.id] = item
                                    fadingOutIds[item.id] = false
                                    onSetReminderDone(item, true)
                                    animJobs[item.id]?.cancel()
                                    animJobs[item.id] = scope.launch {
                                        delay(650L)
                                        fadingOutIds[item.id] = true
                                        delay(360L)
                                        animatingItems.remove(item.id)
                                        fadingOutIds.remove(item.id)
                                        animJobs.remove(item.id)
                                    }
                                }
                            }
                            .testTag("banner_reminder_check_${item.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isAnimatingDone) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "已完成（点击撤销）",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = item.title,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isAnimatingDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                textDecoration = if (isAnimatingDone) TextDecoration.LineThrough else TextDecoration.None,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (item.courseName.isNotBlank()) {
                                Surface(
                                    color = ProOrange.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = item.courseName,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ProOrange,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = fmt.format(Date(item.triggerAtMillis)),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (!isAnimatingDone && item.triggerAtMillis < System.currentTimeMillis()) ProRed else ProOrange
                    )
                }
            }
        }
    }
}

/**
 * BottomSheet for adding or editing a manual course (preserved across re-syncs).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualCourseBottomSheet(
    editingCourse: CourseEntity? = null,
    totalWeeks: Int = 18,
    onSave: (
        existingId: Long,
        name: String,
        teacher: String,
        position: String,
        day: Int,
        startSec: Int,
        endSec: Int,
        startWeek: Int,
        endWeek: Int,
        weekType: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val primary = MaterialTheme.colorScheme.primary

    var name by remember(editingCourse) { mutableStateOf(editingCourse?.cleanName ?: "") }
    var teacher by remember(editingCourse) {
        mutableStateOf(editingCourse?.teacher?.takeIf { it != "未知教师" } ?: "")
    }
    var position by remember(editingCourse) {
        mutableStateOf(editingCourse?.position?.takeIf { it != "未指定地点" } ?: "")
    }
    var day by remember(editingCourse) { mutableIntStateOf(editingCourse?.day ?: 1) }
    var startSec by remember(editingCourse) { mutableIntStateOf(editingCourse?.sections?.firstOrNull() ?: 1) }
    var endSec by remember(editingCourse) { mutableIntStateOf(editingCourse?.sections?.lastOrNull() ?: 2) }
    var startWeek by remember(editingCourse) { mutableIntStateOf(editingCourse?.weeks?.firstOrNull() ?: 1) }
    var endWeek by remember(editingCourse) {
        mutableIntStateOf(editingCourse?.weeks?.lastOrNull() ?: totalWeeks.coerceAtMost(16))
    }
    var weekType by remember(editingCourse) { mutableStateOf(editingCourse?.weekType ?: "all") }

    val dayLabels = listOf("一", "二", "三", "四", "五", "六", "日")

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
            Text(
                text = if (editingCourse == null) "手动添加课程" else "编辑课程",
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("课程名称 (必填)") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("manual_course_name_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = position,
                    onValueChange = { position = it },
                    label = { Text("教室 / 地点") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = teacher,
                    onValueChange = { teacher = it },
                    label = { Text("授课教师") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            // Day Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("上课星期", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    dayLabels.forEachIndexed { idx, label ->
                        val d = idx + 1
                        val selected = day == d
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { day = d },
                            color = if (selected) primary else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "周$label",
                                textAlign = TextAlign.Center,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            // Section Range Steppers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CompactNumberStepper(
                    label = "开始节次",
                    valueText = "第 $startSec 节",
                    onDecrement = {
                        if (startSec > 1) startSec -= 1
                    },
                    onIncrement = {
                        if (startSec < 12) {
                            startSec += 1
                            if (endSec < startSec) endSec = startSec
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                CompactNumberStepper(
                    label = "结束节次",
                    valueText = "第 $endSec 节",
                    onDecrement = {
                        if (endSec > startSec) endSec -= 1
                    },
                    onIncrement = {
                        if (endSec < 12) endSec += 1
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // Week Range Steppers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CompactNumberStepper(
                    label = "起始周",
                    valueText = "第 $startWeek 周",
                    onDecrement = {
                        if (startWeek > 1) startWeek -= 1
                    },
                    onIncrement = {
                        if (startWeek < 30) {
                            startWeek += 1
                            if (endWeek < startWeek) endWeek = startWeek
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                CompactNumberStepper(
                    label = "结束周",
                    valueText = "第 $endWeek 周",
                    onDecrement = {
                        if (endWeek > startWeek) endWeek -= 1
                    },
                    onIncrement = {
                        if (endWeek < 30) endWeek += 1
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // Week Type Selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                listOf("all" to "每周", "odd" to "仅单周", "even" to "仅双周").forEach { (typeKey, label) ->
                    val selected = weekType == typeKey
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) MaterialTheme.colorScheme.surface else Color.Transparent)
                            .clickable { weekType = typeKey }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Button(
                onClick = {
                    onSave(
                        editingCourse?.id ?: 0L,
                        name,
                        teacher,
                        position,
                        day,
                        startSec,
                        endSec,
                        startWeek,
                        endWeek,
                        weekType
                    )
                    if (name.trim().isNotEmpty()) {
                        onDismiss()
                    }
                },
                enabled = name.trim().isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("save_manual_course_btn"),
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.buttonColors(containerColor = primary)
            ) {
                Text(
                    text = if (editingCourse == null) "保存到当前学期课表" else "保存修改",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
private fun CompactNumberStepper(
    label: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "−",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = primary,
                modifier = Modifier
                    .clickable { onDecrement() }
                    .padding(horizontal = 13.dp, vertical = 7.dp)
            )
            Text(
                text = valueText,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "＋",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = primary,
                modifier = Modifier
                    .clickable { onIncrement() }
                    .padding(horizontal = 13.dp, vertical = 7.dp)
            )
        }
    }
}

/**
 * BottomSheet for creating or editing a custom homework submission / teacher task reminder.
 * Defaults to leadMinutes = 0 ("准点") with 7 lead-time chips (0, 5, 10, 15, 30, 60, 120 mins).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddReminderBottomSheet(
    editingReminder: CourseReminderEntity? = null,
    presetCourseName: String = "",
    presetTriggerMillis: Long? = null,
    onSave: (courseName: String, title: String, note: String, triggerAtMillis: Long, leadMinutes: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val primary = MaterialTheme.colorScheme.primary

    var courseName by remember(editingReminder, presetCourseName) {
        mutableStateOf(editingReminder?.courseName ?: presetCourseName)
    }
    var title by remember(editingReminder) { mutableStateOf(editingReminder?.title ?: "") }
    var note by remember(editingReminder) { mutableStateOf(editingReminder?.note ?: "") }

    val initialCal = remember(editingReminder, presetTriggerMillis) {
        Calendar.getInstance().apply {
            val baseMs = editingReminder?.triggerAtMillis ?: presetTriggerMillis
            if (baseMs != null && baseMs > 0L) {
                timeInMillis = baseMs
            } else {
                add(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 20)
                set(Calendar.MINUTE, 0)
            }
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
    var pickedYear by remember(editingReminder, presetTriggerMillis) { mutableIntStateOf(initialCal.get(Calendar.YEAR)) }
    var pickedMonth by remember(editingReminder, presetTriggerMillis) { mutableIntStateOf(initialCal.get(Calendar.MONTH)) }
    var pickedDay by remember(editingReminder, presetTriggerMillis) { mutableIntStateOf(initialCal.get(Calendar.DAY_OF_MONTH)) }
    var pickedHour by remember(editingReminder, presetTriggerMillis) { mutableIntStateOf(initialCal.get(Calendar.HOUR_OF_DAY)) }
    var pickedMinute by remember(editingReminder, presetTriggerMillis) { mutableIntStateOf(initialCal.get(Calendar.MINUTE)) }
    var leadMinutes by remember(editingReminder) { mutableIntStateOf(editingReminder?.leadMinutes ?: 0) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val dateLabel = String.format(Locale.US, "%04d-%02d-%02d", pickedYear, pickedMonth + 1, pickedDay)
    val timeLabel = String.format(Locale.US, "%02d:%02d", pickedHour, pickedMinute)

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
            Text(
                text = if (editingReminder == null) "新建课程作业 / 任务提醒" else "编辑课程作业 / 任务提醒",
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("提醒事项 (如：高数第3章作业提交)") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reminder_title_input")
            )

            OutlinedTextField(
                value = courseName,
                onValueChange = { courseName = it },
                label = { Text("关联课程名称 (选填，关联后课表精准标注提醒)") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("备注说明 (如：学习通提交 / 纸质版交课代表)") },
                maxLines = 2,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Native Date & Time Picker Triggers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reminder_date_picker_btn")
                ) {
                    Icon(Icons.Default.CalendarToday, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(dateLabel, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }

                OutlinedButton(
                    onClick = { showTimePicker = true },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reminder_time_picker_btn")
                ) {
                    Icon(Icons.Default.AccessTime, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(timeLabel, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
            }

            // 7 Lead Time Chips (0, 5, 10, 15, 30, 60, 120 mins) synced with iOS
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("系统推送提前时间", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        0 to "准点",
                        5 to "提前5分",
                        10 to "提前10分",
                        15 to "提前15分",
                        30 to "提前30分",
                        60 to "提前1小时",
                        120 to "提前2小时"
                    ).forEach { (mins, label) ->
                        val active = leadMinutes == mins
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { leadMinutes = mins },
                            color = if (active) primary else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = label,
                                textAlign = TextAlign.Center,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val cal = Calendar.getInstance().apply {
                        set(pickedYear, pickedMonth, pickedDay, pickedHour, pickedMinute, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    onSave(courseName, title, note, cal.timeInMillis, leadMinutes)
                    if (title.trim().isNotEmpty()) {
                        onDismiss()
                    }
                },
                enabled = title.trim().isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("save_reminder_btn"),
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.buttonColors(containerColor = primary)
            ) {
                Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (editingReminder == null) "保存并启用系统通知" else "保存修改",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }

    if (showDatePicker) {
        val initialUtcMillis = remember(pickedYear, pickedMonth, pickedDay) {
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                set(pickedYear, pickedMonth, pickedDay, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
        val dpState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        dpState.selectedDateMillis?.let { utcMs ->
                            val c = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMs }
                            pickedYear = c.get(Calendar.YEAR)
                            pickedMonth = c.get(Calendar.MONTH)
                            pickedDay = c.get(Calendar.DAY_OF_MONTH)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("确定", fontWeight = FontWeight.Bold, color = primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            }
        ) {
            DatePicker(state = dpState)
        }
    }

    if (showTimePicker) {
        val tpState = rememberTimePickerState(
            initialHour = pickedHour,
            initialMinute = pickedMinute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("选择提醒时间", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = { TimePicker(state = tpState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickedHour = tpState.hour
                        pickedMinute = tpState.minute
                        showTimePicker = false
                    }
                ) {
                    Text("确定", fontWeight = FontWeight.Bold, color = primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("取消") }
            }
        )
    }
}

/**
 * Unified Reminders Hub BottomSheet for managing Pre-Class Notifications + Custom Homework/Task Reminders.
 * Tapping any reminder row opens it for editing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersHubBottomSheet(
    reminders: List<CourseReminderEntity>,
    preClassNotifyEnabled: Boolean,
    preClassLeadMinutes: Int,
    onTogglePreClassNotify: (Boolean) -> Unit,
    onSelectPreClassLeadMinutes: (Int) -> Unit,
    onAddNewReminder: () -> Unit,
    onEditReminder: (CourseReminderEntity) -> Unit = {},
    onToggleReminderDone: (CourseReminderEntity) -> Unit,
    onDeleteReminder: (CourseReminderEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val primary = MaterialTheme.colorScheme.primary
    val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "课前提醒与作业任务",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Button(
                    onClick = {
                        onDismiss()
                        onAddNewReminder()
                    },
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = primary),
                    modifier = Modifier.testTag("hub_add_reminder_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("新建提醒", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                }
            }

            // Pre-Class Notification Quick Control
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("课前自动系统通知", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                            Text("按教学楼节次时间自动推送上课提醒", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = preClassNotifyEnabled,
                            onCheckedChange = onTogglePreClassNotify,
                            colors = SwitchDefaults.colors(checkedTrackColor = ProGreen)
                        )
                    }

                    AnimatedVisibility(visible = preClassNotifyEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("提前：", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            listOf(10, 15, 20, 30).forEach { mins ->
                                val active = preClassLeadMinutes == mins
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onSelectPreClassLeadMinutes(mins) },
                                    color = if (active) primary else MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "${mins}分",
                                        textAlign = TextAlign.Center,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)

            Text(
                text = "自定义作业 / 教师任务 (${reminders.count { !it.isDone }} 待办 · 点击可编辑)",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (reminders.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                ) {
                    Text(
                        text = "暂无自定义提醒，点击右上角「新建提醒」或在课表点击任意课程添加作业提交/实验报告提醒。",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            } else {
                reminders.forEach { item ->
                    val isOverdue = !item.isDone && item.triggerAtMillis < System.currentTimeMillis()
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .clickable {
                                onDismiss()
                                onEditReminder(item)
                            },
                        shape = RoundedCornerShape(11.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (item.isDone) 0.3f else 0.6f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = item.isDone,
                                onCheckedChange = { onToggleReminderDone(item) },
                                colors = CheckboxDefaults.colors(checkedColor = ProGreen)
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = item.title,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = if (item.isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                        textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (item.courseName.isNotBlank()) {
                                        Surface(
                                            color = primary.copy(alpha = 0.12f),
                                            shape = RoundedCornerShape(5.dp)
                                        ) {
                                            Text(
                                                text = item.courseName,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = fmt.format(Date(item.triggerAtMillis)) +
                                        (if (item.leadMinutes > 0) " · 提前${item.leadMinutes}分" else " · 准点") +
                                        (if (item.note.isNotBlank()) " · ${item.note}" else ""),
                                    fontSize = 11.5.sp,
                                    color = if (isOverdue) ProRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    onDismiss()
                                    onEditReminder(item)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "编辑提醒",
                                    tint = primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteReminder(item) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "删除提醒",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Preview & Confirm BottomSheet for JSON / ICS schedule imports (from SAF picker or system ACTION_VIEW).
 * Supports selecting the target semester (re-parsing ICS against target firstMonday),
 * choosing Deduplicated Merge vs Replace Target Semester, and previewing parsed courses.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleImportPreviewSheet(
    pending: PendingScheduleImport,
    curAcademicY: Int,
    onChangeTargetSemester: (year: Int, term: Int) -> Unit,
    onToggleReplace: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val primary = MaterialTheme.colorScheme.primary
    var showYearMenu by remember { mutableStateOf(false) }
    val dayNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp)
                .testTag("schedule_import_preview_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.FileOpen, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "课表导入预览",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${pending.sourceName} · ${if (pending.isIcs) "ICS 日历" else "JSON 备份"} · 解析 ${pending.courses.size} 门课",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (pending.detectedYear != null && pending.detectedTerm != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = primary.copy(alpha = 0.09f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "已识别文件原学期：${pending.detectedYear}-${pending.detectedYear + 1} ${if (pending.detectedTerm == 1) "上" else "下"}学期（可下方自由调整目标学期）",
                        fontSize = 11.5.sp,
                        color = primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Target Semester Picker
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("导入到学期", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box {
                        OutlinedButton(
                            onClick = { showYearMenu = true },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("${pending.targetYear}-${pending.targetYear + 1}", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        DropdownMenu(expanded = showYearMenu, onDismissRequest = { showYearMenu = false }) {
                            for (yr in (curAcademicY + 1) downTo (curAcademicY - 3)) {
                                DropdownMenuItem(
                                    text = { Text("$yr-${yr + 1}学年") },
                                    onClick = {
                                        showYearMenu = false
                                        onChangeTargetSemester(yr, pending.targetTerm)
                                    }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(2.dp)
                    ) {
                        listOf(1 to "上", 2 to "下").forEach { (termVal, label) ->
                            val active = pending.targetTerm == termVal
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (active) MaterialTheme.colorScheme.surface else Color.Transparent)
                                    .clickable { onChangeTargetSemester(pending.targetYear, termVal) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Merge vs Replace Mode Selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(false to "追加合并（自动去重）", true to "覆盖清空目标学期").forEach { (replace, label) ->
                    val active = pending.replaceExisting == replace
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) MaterialTheme.colorScheme.surface else Color.Transparent)
                            .clickable { onToggleReplace(replace) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                active && replace -> ProRed
                                active -> primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }

            // Preview Course List
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 80.dp, max = 240.dp),
                shape = RoundedCornerShape(11.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            ) {
                if (pending.courses.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "该目标学期日期范围内暂无匹配课程，请尝试切换上方目标学年/学期。",
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val previewSlice = pending.courses.take(40)
                        previewSlice.forEach { c ->
                            val dLabel = c.day?.let { dayNames.getOrNull(it - 1) } ?: "实践"
                            val sLabel = if (c.sections.isNotEmpty()) {
                                val f = c.sections.first()
                                val l = c.sections.last()
                                if (f == l) "第${f}节" else "第${f}-${l}节"
                            } else "全天"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = c.cleanName,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Surface(
                                            color = (if (c.isManual) primary else ProGreen).copy(alpha = 0.13f),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = if (c.isManual) "手动" else "教务",
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (c.isManual) primary else ProGreen,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "$dLabel $sLabel · ${c.originalWeeks} · ${c.position} · ${c.teacher}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            HorizontalDivider(thickness = 0.4.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        }
                        if (pending.courses.size > previewSlice.size) {
                            Text(
                                text = "…其余 ${pending.courses.size - previewSlice.size} 门课程将一并导入",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("取消", fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onConfirm,
                    enabled = pending.courses.isNotEmpty(),
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("confirm_schedule_import_btn"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (pending.replaceExisting) ProRed else primary)
                ) {
                    Text(
                        text = if (pending.replaceExisting) "覆盖导入 (${pending.courses.size})" else "合并导入 (${pending.courses.size})",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
