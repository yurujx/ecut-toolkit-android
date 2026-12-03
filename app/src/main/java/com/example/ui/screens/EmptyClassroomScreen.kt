package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventSeat
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.EmptyClassroomItem
import com.example.data.local.EmptyRoomMeta
import com.example.data.local.EmptyRoomOption
import com.example.ui.components.EmptySyncStateCard
import com.example.ui.theme.ProGreen
import com.example.ui.theme.ProOrange
import com.example.ui.theme.ProRed
import com.example.viewmodel.EcutViewModel

/**
 * Native Empty Classroom Finder (正方空闲教室查询 N2155):
 * Zero-friction "open and immediately see free classrooms now" with quick time presets,
 * Campus -> Building cascading, clean category chips, and building-grouped seat-sorted list.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmptyClassroomScreen(
    viewModel: EcutViewModel,
    meta: EmptyRoomMeta?,
    buildings: List<EmptyRoomOption>,
    classrooms: List<EmptyClassroomItem>,
    isLoading: Boolean,
    errorMessage: String?,
    campusId: String,
    buildingId: String,
    categoryId: String,
    preset: String,
    week: Int,
    day: Int,
    sections: List<Int>,
    minSeats: Int = 0,
    keyword: String,
    isEmbeddedTab: Boolean = false,
    onBack: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    var showCustomTimePanel by remember { mutableStateOf(false) }
    var showBuildingMenu by remember { mutableStateOf(false) }
    var customWeek by remember(week) { mutableIntStateOf(week) }
    var customDay by remember(day) { mutableIntStateOf(day) }
    var customSections by remember(sections) { mutableStateOf(sections.toSet()) }

    if (!isEmbeddedTab) {
        BackHandler { onBack() }
    }

    LaunchedEffect(Unit) {
        viewModel.initEmptyClassroomFinder()
    }

    val dayLabels = listOf("一", "二", "三", "四", "五", "六", "日")
    val secSummary = if (sections.size >= 2) {
        "第${sections.first()}-${sections.last()}节"
    } else if (sections.size == 1) {
        "第${sections.first()}节"
    } else {
        "未选节次"
    }

    // Simplified room categories (ECUT main teaching rooms are 多媒体教室 = "1")
    val simpleCategories = remember {
        listOf(
            "1" to "多媒体教室",
            "" to "全部类型",
            "2" to "普通教室",
            "9" to "机房",
            "3" to "语音室"
        )
    }

    val quickSectionBlocks = remember {
        listOf(
            listOf(1, 2) to "1-2节",
            listOf(3, 4) to "3-4节",
            listOf(5, 6) to "5-6节",
            listOf(7, 8) to "7-8节",
            listOf(9, 10) to "9-10节",
            listOf(11, 12) to "11-12节"
        )
    }

    val seatFilterOptions = remember {
        listOf(
            0 to "不限座位",
            50 to "≥50座",
            80 to "≥80座",
            120 to "≥120座"
        )
    }

    val filteredAndGrouped = remember(classrooms, keyword, minSeats) {
        val q = keyword.trim().lowercase()
        val list = classrooms.filter { room ->
            val passSeats = minSeats <= 0 || room.seats >= minSeats
            val passKw = q.isEmpty() ||
                room.name.lowercase().contains(q) ||
                room.building.lowercase().contains(q) ||
                room.code.lowercase().contains(q)
            passSeats && passKw
        }
        list.groupBy { it.building }
            .mapValues { (_, rooms) -> rooms.sortedBy { it.name } }
            .entries
            .sortedByDescending { it.value.size }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("empty_classroom_screen"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = if (isEmbeddedTab) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            }
        ) {
            // Top Bar (full bar when standalone; slim summary strip when embedded as bottom tab)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (isEmbeddedTab) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MeetingRoom,
                                    contentDescription = null,
                                    tint = primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "第${week}周 · 周${dayLabels.getOrElse(day - 1) { "一" }} · $secSummary",
                                    fontSize = 13.sp,
                                    color = primary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(
                                    onClick = { viewModel.queryEmptyClassroomsNow() },
                                    modifier = Modifier.size(38.dp).testTag("empty_room_refresh_btn")
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = "刷新查询", tint = primary, modifier = Modifier.size(20.dp))
                                }
                                IconButton(
                                    onClick = { viewModel.openEmptyClassroomWebPage() },
                                    modifier = Modifier.size(38.dp).testTag("empty_room_open_web_btn")
                                ) {
                                    Icon(Icons.Default.OpenInBrowser, contentDescription = "教务原页", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .height(52.dp)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onBack, modifier = Modifier.testTag("empty_room_back_btn")) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "空闲教室查询",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "第${week}周 · 周${dayLabels.getOrElse(day - 1) { "一" }} · $secSummary",
                                    fontSize = 11.5.sp,
                                    color = primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            IconButton(onClick = { viewModel.queryEmptyClassroomsNow() }) {
                                Icon(Icons.Default.Refresh, contentDescription = "刷新查询", tint = primary)
                            }
                            IconButton(onClick = { viewModel.openEmptyClassroomWebPage() }) {
                                Icon(Icons.Default.OpenInBrowser, contentDescription = "教务原页", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                }
            }

            // Filter Controls Container
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Row 1: Quick Time Presets
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "now" to "现在空闲",
                            "morning" to "今天上午",
                            "afternoon" to "今天下午",
                            "evening" to "今天晚上",
                            "tomorrow" to "明天",
                            "custom" to "自定义周/星期"
                        ).forEach { (key, label) ->
                            val active = preset == key || (key == "custom" && showCustomTimePanel)
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable {
                                        if (key == "custom") {
                                            showCustomTimePanel = !showCustomTimePanel
                                        } else {
                                            showCustomTimePanel = false
                                            viewModel.selectEmptyRoomPreset(key)
                                        }
                                    }
                                    .testTag("empty_preset_$key"),
                                shape = RoundedCornerShape(9.dp),
                                color = if (active) primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    // Row 1b: 1-Tap Quick Section Pairs (1-2 / 3-4 / 5-6 / 7-8 / 9-10 / 11-12)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        quickSectionBlocks.forEach { (secPair, secLabel) ->
                            val active = sections == secPair
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        showCustomTimePanel = false
                                        viewModel.selectEmptyRoomQuickSections(secPair)
                                    },
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) ProOrange.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = if (active) BorderStroke(0.8.dp, ProOrange.copy(alpha = 0.6f)) else null
                            ) {
                                Text(
                                    text = secLabel,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) ProOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Expandable Custom Week / Day / Section Picker
                    AnimatedVisibility(visible = showCustomTimePanel) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("周次：第 $customWeek 周", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Surface(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { if (customWeek > 1) customWeek-- },
                                            color = MaterialTheme.colorScheme.surface,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(" - ", fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
                                        }
                                        Surface(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { if (customWeek < 25) customWeek++ },
                                            color = MaterialTheme.colorScheme.surface,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(" + ", fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    dayLabels.forEachIndexed { idx, dLabel ->
                                        val dNum = idx + 1
                                        val active = customDay == dNum
                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(7.dp))
                                                .clickable { customDay = dNum },
                                            color = if (active) primary else MaterialTheme.colorScheme.surface,
                                            shape = RoundedCornerShape(7.dp)
                                        ) {
                                            Text(
                                                text = "周$dLabel",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(vertical = 6.dp),
                                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                            )
                                        }
                                    }
                                }

                                Text("节次（可多选）：", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    for (s in 1..12) {
                                        val active = customSections.contains(s)
                                        Surface(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(7.dp))
                                                .clickable {
                                                    customSections = if (active && customSections.size > 1) {
                                                        customSections - s
                                                    } else {
                                                        customSections + s
                                                    }
                                                },
                                            color = if (active) primary else MaterialTheme.colorScheme.surface,
                                            shape = RoundedCornerShape(7.dp)
                                        ) {
                                            Text(
                                                text = "${s}节",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }

                                Button(
                                    onClick = {
                                        showCustomTimePanel = false
                                        viewModel.updateEmptyRoomCustomTime(customWeek, customDay, customSections.toList())
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(9.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = primary)
                                ) {
                                    Text("应用并查询空闲教室", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        }
                    }

                    // Row 2: Campus Chips + Cascading Building Selector
                    if (meta != null && meta.campuses.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val orderedCampuses = remember(meta.campuses) {
                                meta.campuses.sortedBy { c ->
                                    if (c.value == "04" || c.label.contains("广兰")) 0 else 1
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                orderedCampuses.forEach { c ->
                                    val active = campusId == c.value
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { viewModel.selectEmptyRoomCampus(c.value) },
                                        color = if (active) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        shape = RoundedCornerShape(8.dp),
                                        border = if (active) BorderStroke(0.8.dp, primary.copy(alpha = 0.5f)) else null
                                    ) {
                                        Text(
                                            text = c.label,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                            color = if (active) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            // Building Dropdown
                            Box {
                                val currentBldLabel = buildings.find { it.value == buildingId }?.label ?: "全部教学楼"
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showBuildingMenu = true },
                                    color = if (buildingId.isNotBlank()) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Default.Apartment, contentDescription = null, tint = primary, modifier = Modifier.size(14.dp))
                                        Text(
                                            text = currentBldLabel,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (buildingId.isNotBlank()) primary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                DropdownMenu(expanded = showBuildingMenu, onDismissRequest = { showBuildingMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text("全部教学楼", fontWeight = if (buildingId.isBlank()) FontWeight.Bold else FontWeight.Normal) },
                                        onClick = {
                                            showBuildingMenu = false
                                            viewModel.selectEmptyRoomBuilding("")
                                        }
                                    )
                                    buildings.forEach { b ->
                                        DropdownMenuItem(
                                            text = { Text(b.label, fontWeight = if (buildingId == b.value) FontWeight.Bold else FontWeight.Normal) },
                                            onClick = {
                                                showBuildingMenu = false
                                                viewModel.selectEmptyRoomBuilding(b.value)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Row 3: Room Category Chips + Seat Count Filter Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        simpleCategories.forEach { (catId, label) ->
                            val active = categoryId == catId
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .clickable { viewModel.selectEmptyRoomCategory(catId) },
                                shape = RoundedCornerShape(99.dp),
                                color = if (active) ProGreen.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                border = if (active) BorderStroke(0.8.dp, ProGreen.copy(alpha = 0.55f)) else null
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) ProGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(2.dp))
                        seatFilterOptions.forEach { (seatMin, seatLabel) ->
                            val active = minSeats == seatMin
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .clickable { viewModel.selectEmptyRoomMinSeats(seatMin) },
                                shape = RoundedCornerShape(99.dp),
                                color = if (active) primary.copy(alpha = 0.13f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = if (active) BorderStroke(0.8.dp, primary.copy(alpha = 0.5f)) else null
                            ) {
                                Text(
                                    text = seatLabel,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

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
                            if (keyword.isEmpty()) {
                                Text(
                                    text = "筛选教室号或楼栋（如 广兰 / 4教 / 302）",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = keyword,
                                onValueChange = { viewModel.setEmptyRoomKeyword(it) },
                                singleLine = true,
                                textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp),
                                cursorBrush = SolidColor(primary),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (keyword.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surface)
                                    .clickable { viewModel.setEmptyRoomKeyword("") },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "清除", modifier = Modifier.size(12.dp))
                            }
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)

            // Results Area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when {
                    isLoading -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(color = primary)
                            Text("正在查询教务系统实时空闲教室…", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    !errorMessage.isNullOrBlank() && classrooms.isEmpty() -> {
                        Box(modifier = Modifier.padding(16.dp)) {
                            EmptySyncStateCard(
                                icon = Icons.Default.MeetingRoom,
                                title = "无法获取空闲教室",
                                subtitle = errorMessage,
                                buttonLabel = "登录教务并重试",
                                accentColor = primary,
                                onActionClick = { viewModel.queryEmptyClassroomsNow() },
                                secondaryLabel = "打开教务空教室原页",
                                onSecondaryClick = { viewModel.openEmptyClassroomWebPage() }
                            )
                        }
                    }

                    filteredAndGrouped.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "当前时间与条件下暂无空闲教室，可切换节次或教学楼",
                                fontSize = 13.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item(key = "summary_header") {
                                val totalVisible = filteredAndGrouped.sumOf { it.value.size }
                                Text(
                                    text = "共找到 $totalVisible 间空闲教室 · 按教学楼分组（座位数降序）",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 2.dp)
                                )
                            }

                            items(filteredAndGrouped, key = { it.key }) { (buildingName, rooms) ->
                                BuildingRoomGroupCard(buildingName = buildingName, rooms = rooms)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BuildingRoomGroupCard(
    buildingName: String,
    rooms: List<EmptyClassroomItem>
) {
    val primary = MaterialTheme.colorScheme.primary
    var expanded by remember(buildingName) { mutableStateOf(true) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { expanded = !expanded }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.Apartment, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
                    Text(
                        text = buildingName,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    color = ProGreen.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(99.dp)
                ) {
                    Text(
                        text = "${rooms.size} 间空闲 ${if (expanded) "▾" else "▸"}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = ProGreen,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (expanded) {

            rooms.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { room ->
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = room.name,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.EventSeat,
                                        contentDescription = null,
                                        tint = if (room.seats >= 80) ProOrange else primary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = if (room.seats > 0) "${room.seats}座" else room.category,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (room.category.isNotBlank() && room.seats > 0) {
                                        Text(
                                            text = "· ${room.category}",
                                            fontSize = 10.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
            }
        }
    }
}
