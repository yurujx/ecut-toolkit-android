package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.local.PingjiaoCourseItem
import com.example.data.local.PingjiaoFillPreset
import com.example.data.local.PingjiaoFilter
import com.example.data.local.PingjiaoFormDetail
import com.example.data.local.PingjiaoProtocolParser
import com.example.data.local.PingjiaoQuestion
import com.example.data.local.PingjiaoStats
import com.example.data.local.SessionState
import com.example.ui.components.EmptySyncStateCard
import com.example.ui.theme.ProBlue
import com.example.ui.theme.ProGreen
import com.example.ui.theme.ProOrange
import com.example.ui.theme.ProPurple
import com.example.viewmodel.EcutViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PingjiaoScreen(
    viewModel: EcutViewModel,
    sessionState: SessionState,
    courses: List<PingjiaoCourseItem>,
    stats: PingjiaoStats,
    currentIndex: Int,
    activeForm: PingjiaoFormDetail?,
    isLoadingList: Boolean,
    isLoadingForm: Boolean,
    isSubmitting: Boolean,
    statusMessage: String,
    onBack: () -> Unit = {}
) {
    // Auto-fetch evaluation list when entering while connected to Zhengfang
    LaunchedEffect(sessionState) {
        if (sessionState == SessionState.LIVE_JWGLXT && courses.isEmpty() && !isLoadingList) {
            viewModel.fetchPingjiaoListFromJwglxt()
        }
    }

    if (activeForm != null) {
        PingjiaoDetailView(
            form = activeForm,
            isLoading = isLoadingForm,
            isSubmitting = isSubmitting,
            statusMessage = statusMessage,
            onBackToList = { viewModel.closePingjiaoDetail() },
            onSelectOption = { qIdx, oIdx -> viewModel.selectPingjiaoOption(qIdx, oIdx) },
            onCommentChange = { viewModel.updatePingjiaoComment(it) },
            onApplyPreset = { viewModel.fillActivePingjiaoForm(it) },
            onSaveDraft = { viewModel.saveActivePingjiaoForm() },
            onSubmitAndNext = { viewModel.submitActivePingjiaoFormAndNext() },
            onOpenWebFallback = { viewModel.openPingjiaoInWebView() }
        )
    } else {
        PingjiaoListView(
            courses = courses,
            stats = stats,
            isLoading = isLoadingList,
            statusMessage = statusMessage,
            onBack = onBack,
            onRefresh = { viewModel.fetchPingjiaoListFromJwglxt() },
            onOpenCourseDetail = { index -> viewModel.openPingjiaoDetail(index) },
            onStartFirstPending = {
                val firstPending = courses.indexOfFirst { it.isPending }
                if (firstPending >= 0) viewModel.openPingjiaoDetail(firstPending)
            },
            onOpenWebFallback = { viewModel.openPingjiaoInWebView() }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PingjiaoListView(
    courses: List<PingjiaoCourseItem>,
    stats: PingjiaoStats,
    isLoading: Boolean,
    statusMessage: String,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenCourseDetail: (Int) -> Unit,
    onStartFirstPending: () -> Unit,
    onOpenWebFallback: () -> Unit
) {
    BackHandler { onBack() }
    val primary = MaterialTheme.colorScheme.primary
    var selectedFilter by remember { mutableStateOf(PingjiaoFilter.PENDING) }

    val filteredEntries = remember(courses, selectedFilter) {
        courses.mapIndexed { idx, item -> idx to item }.filter { (_, item) ->
            when (selectedFilter) {
                PingjiaoFilter.PENDING -> item.isPending
                PingjiaoFilter.SUBMITTED -> item.isSubmitted
                PingjiaoFilter.ALL -> true
            }
        }
    }
    val pendingCount = remember(courses) { courses.count { it.isPending } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Header Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("pingjiao_back_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "教学评价",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "正方 N401605 原生问卷 · 逐门快捷评教",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onOpenWebFallback,
                    modifier = Modifier.testTag("pingjiao_open_web_btn")
                ) {
                    Icon(
                        Icons.Default.OpenInBrowser,
                        contentDescription = "打开原网页",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !isLoading,
                    modifier = Modifier.testTag("fetch_pingjiao_list_btn")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新评教列表", tint = primary)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Stats & Status Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PingjiaoStatBadge("待评", stats.unrated + stats.saved, ProOrange, Modifier.weight(1f))
                        PingjiaoStatBadge("已保存", stats.saved, ProBlue, Modifier.weight(1f))
                        PingjiaoStatBadge("已提交", stats.submitted, ProGreen, Modifier.weight(1f))
                    }
                    Text(
                        text = statusMessage,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (pendingCount > 0) {
                        Button(
                            onClick = onStartFirstPending,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .testTag("pingjiao_start_batch_btn")
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "开始逐门快捷评教（剩余 $pendingCount 门）",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (courses.isNotEmpty()) {
                // Native Material 3 Filter Segmented Control: 待评 / 已提交 / 全部
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pingjiao_filter_segmented")
                ) {
                    PingjiaoFilter.entries.forEachIndexed { idx, filter ->
                        val count = when (filter) {
                            PingjiaoFilter.PENDING -> courses.count { it.isPending }
                            PingjiaoFilter.SUBMITTED -> courses.count { it.isSubmitted }
                            PingjiaoFilter.ALL -> courses.size
                        }
                        SegmentedButton(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            shape = SegmentedButtonDefaults.itemShape(idx, PingjiaoFilter.entries.size),
                            icon = {},
                            modifier = Modifier.testTag("pingjiao_filter_${filter.name.lowercase()}")
                        ) {
                            Text(
                                text = "${filter.label} ($count)",
                                fontSize = 12.sp,
                                fontWeight = if (selectedFilter == filter) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (isLoading && courses.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "正在拉取正方教学评价列表…",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (courses.isEmpty()) {
                EmptySyncStateCard(
                    icon = Icons.Default.RateReview,
                    title = "暂无待评教课程",
                    subtitle = "登录正方教务后点击刷新即可通过原生接口拉取本学期学生评价列表，支持防同分自动微调、预估分计算及一键提交并跳转下一门。",
                    buttonLabel = "拉取正方评教列表",
                    accentColor = ProPurple,
                    onActionClick = onRefresh
                )
            } else if (filteredEntries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (selectedFilter == PingjiaoFilter.PENDING) "所有课程均已提交评价" else "当前筛选下暂无课程",
                        fontSize = 13.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    itemsIndexed(filteredEntries, key = { _, pair -> pair.second.id }) { _, (origIdx, item) ->
                        PingjiaoCourseRowCard(
                            item = item,
                            onClick = { onOpenCourseDetail(origIdx) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PingjiaoDetailView(
    form: PingjiaoFormDetail,
    isLoading: Boolean,
    isSubmitting: Boolean,
    statusMessage: String,
    onBackToList: () -> Unit,
    onSelectOption: (questionIdx: Int, optionIdx: Int) -> Unit,
    onCommentChange: (String) -> Unit,
    onApplyPreset: (PingjiaoFillPreset) -> Unit,
    onSaveDraft: () -> Unit,
    onSubmitAndNext: () -> Unit,
    onOpenWebFallback: () -> Unit
) {
    BackHandler { onBackToList() }
    val primary = MaterialTheme.colorScheme.primary
    var showSubmitConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Level-2 Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBackToList,
                    modifier = Modifier.testTag("pingjiao_detail_back_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回列表")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = form.courseName,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "授课教师：${form.teacherName}${if (form.isSubmitted) " · 已提交" else ""}",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = primary.copy(alpha = 0.14f),
                    modifier = Modifier.padding(end = 6.dp)
                ) {
                    Text(
                        text = "预估 ${PingjiaoProtocolParser.formatEstimatedScore(form.estimatedScore)} 分",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                IconButton(
                    onClick = onOpenWebFallback,
                    modifier = Modifier.testTag("pingjiao_detail_web_btn")
                ) {
                    Icon(
                        Icons.Default.OpenInBrowser,
                        contentDescription = "在原网页查看",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = "正在加载正方评价问卷…",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (form.warningMessage.isNotBlank()) {
                    item(key = "warning") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = ProOrange.copy(alpha = 0.12f),
                            border = BorderStroke(0.5.dp, ProOrange.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = form.warningMessage,
                                fontSize = 12.sp,
                                color = ProOrange,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                if (!form.isSubmitted && form.questions.isNotEmpty()) {
                    item(key = "quick_presets") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { onApplyPreset(PingjiaoFillPreset.ANTI_SAME_SCORE) },
                                enabled = !isSubmitting,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("pj_preset_anti_same_btn")
                            ) {
                                Text("防同分优选", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { onApplyPreset(PingjiaoFillPreset.ALL_EXCELLENT) },
                                enabled = !isSubmitting,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("pj_preset_all_excellent_btn")
                            ) {
                                Text("全优 100分", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { onApplyPreset(PingjiaoFillPreset.TEXT_ONLY) },
                                enabled = !isSubmitting,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("pj_preset_text_btn")
                            ) {
                                Icon(Icons.Default.Shuffle, contentDescription = "换评语", modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("换评语", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                itemsIndexed(form.questions, key = { idx, q -> "${q.radioName}_$idx" }) { idx, q ->
                    PingjiaoQuestionCard(
                        question = q,
                        readOnly = form.isSubmitted || isSubmitting,
                        onSelectOption = { optIdx -> onSelectOption(idx, optIdx) }
                    )
                }

                item(key = "comment_box") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "课程总评语",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            OutlinedTextField(
                                value = form.comment,
                                onValueChange = onCommentChange,
                                enabled = !form.isSubmitted && !isSubmitting,
                                placeholder = { Text("输入教学反馈评语，或点击「填充」自动生成…", fontSize = 12.5.sp) },
                                minLines = 2,
                                maxLines = 4,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pj_comment_input")
                            )
                        }
                    }
                }

                if (statusMessage.isNotBlank()) {
                    item(key = "detail_status") {
                        Text(
                            text = statusMessage,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }

            // Fixed Bottom Action Bar: 填充 / 保存 / 提交并下一门
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (form.isSubmitted) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = ProGreen.copy(alpha = 0.14f)
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ProGreen, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("该教师已完成正式提交", color = ProGreen, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onApplyPreset(PingjiaoFillPreset.ANTI_SAME_SCORE) },
                            enabled = !isSubmitting && form.questions.isNotEmpty(),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("pj_bottom_fill_btn")
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("填充", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }

                        FilledTonalButton(
                            onClick = onSaveDraft,
                            enabled = !isSubmitting && form.allQuestionsAnswered,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("pj_bottom_save_btn")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("保存", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = { showSubmitConfirm = true },
                            enabled = !isSubmitting && form.allQuestionsAnswered,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = primary),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pj_bottom_submit_next_btn")
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("提交中…", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("提交并下一门", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSubmitConfirm) {
        AlertDialog(
            onDismissRequest = { showSubmitConfirm = false },
            title = { Text("确认正式提交评教？", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    text = "将为【${form.courseName} · ${form.teacherName}】提交教学评价（预估 ${PingjiaoProtocolParser.formatEstimatedScore(form.estimatedScore)} 分），正式提交后不可再修改。完成后自动进入下一门待评课程。",
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSubmitConfirm = false
                        onSubmitAndNext()
                    },
                    modifier = Modifier.testTag("pj_confirm_submit_btn")
                ) {
                    Text("确认提交", fontWeight = FontWeight.Bold, color = primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSubmitConfirm = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun PingjiaoStatBadge(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.1f)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PingjiaoCourseRowCard(
    item: PingjiaoCourseItem,
    onClick: () -> Unit
) {
    val statusColor = when {
        item.isSubmitted -> ProGreen
        item.isSaved -> ProBlue
        else -> ProOrange
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .clickable(onClick = onClick)
            .testTag("pj_course_${item.id}"),
        shape = RoundedCornerShape(13.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = item.courseName,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.teacherName}  ·  ${item.courseCategory}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = statusColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = item.status,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "进入评价",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PingjiaoQuestionCard(
    question: PingjiaoQuestion,
    readOnly: Boolean,
    onSelectOption: (Int) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = "${question.index + 1}. ${question.title}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (question.weight > 0.0) {
                    val pct = if (question.weight <= 1.0) "${(question.weight * 100).toInt()}%" else "${question.weight}"
                    Text(
                        text = "权重 $pct",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                question.options.forEachIndexed { optIdx, opt ->
                    val selected = question.selectedOptionIndex == optIdx
                    FilterChip(
                        selected = selected,
                        onClick = { if (!readOnly) onSelectOption(optIdx) },
                        enabled = !readOnly,
                        label = {
                            Text(
                                text = opt.label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }
            }
        }
    }
}
