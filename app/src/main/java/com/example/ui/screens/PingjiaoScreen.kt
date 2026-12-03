package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.PingjiaoCourseItem
import com.example.ui.components.EmptySyncStateCard
import com.example.ui.theme.ProGreen
import com.example.ui.theme.ProOrange
import com.example.ui.theme.ProPurple
import com.example.viewmodel.EcutViewModel
import com.example.webview.JwglxtWebEngine

@Composable
fun PingjiaoScreen(
    viewModel: EcutViewModel,
    courses: List<PingjiaoCourseItem>,
    currentIndex: Int,
    statusMessage: String,
    onBack: (() -> Unit)? = null
) {
    val primary = MaterialTheme.colorScheme.primary
    val pendingCount = courses.count { it.isPending }
    val doneCount = courses.size - pendingCount
    val progress = if (courses.isNotEmpty()) doneCount.toFloat() / courses.size.toFloat() else 0f
    val currentCourse = courses.getOrNull(currentIndex)

    if (onBack != null) {
        BackHandler { onBack() }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (onBack != null) Modifier.navigationBarsPadding() else Modifier)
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
                            IconButton(onClick = onBack, modifier = Modifier.testTag("pingjiao_back_btn")) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                            }
                            Text(
                                text = "一键教学评价",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { viewModel.fetchPingjiaoListFromJwglxt() }) {
                                Icon(Icons.Default.Refresh, contentDescription = "刷新列表", tint = primary)
                            }
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (courses.isEmpty()) {
                    EmptySyncStateCard(
                        icon = Icons.Default.RateReview,
                        title = "尚未拉取教务评教列表",
                        subtitle = "登录正方教务后点击下方按钮，将自动读取当前学期真实的教学评价课程列表并支持一键填充。",
                        buttonLabel = "拉取教务评教列表",
                        accentColor = primary,
                        onActionClick = { viewModel.fetchPingjiaoListFromJwglxt() }
                    )

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = primary.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = statusMessage,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = primary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            viewModel.openSsoShortcut(
                                JwglxtWebEngine.APP_ID_JWGLXT,
                                "#ecut_target=pingjiao"
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_pj_webview_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("直接打开正方教务评教页", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }
                    return@Column
                }

                // 1. Real Action Console Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (currentCourse != null) {
                                "${currentCourse.courseName} (${currentCourse.teacherName})"
                            } else "教学评价辅助",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (pendingCount > 0) "剩余 $pendingCount 门待评 · 已完成 $doneCount/${courses.size}" else "当前列表已全部评完",
                            fontSize = 12.sp,
                            color = if (pendingCount == 0) ProGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        color = if (pendingCount == 0) ProGreen.copy(alpha = 0.16f) else ProPurple.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(99.dp)
                    ) {
                        Text(
                            text = if (pendingCount == 0) "全部完成" else "${pendingCount}门待评",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (pendingCount == 0) ProGreen else ProPurple,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = if (pendingCount == 0) ProGreen else ProPurple,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                // Row 1: 填充优秀+评语  |  混合评价 (含1良好)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.fillPingjiaoExcellent() },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pj_fill_excellent_btn"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ProPurple)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("全优+评语", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }

                    OutlinedButton(
                        onClick = { viewModel.fillPingjiaoMixed() },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pj_fill_mixed_btn"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ProPurple.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = ProPurple, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("混合(含1良好)", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = ProPurple)
                    }
                }

                // Row 2: 保存当前 | 跳下一门 | 仅填评语
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.saveCurrentPingjiao() },
                        modifier = Modifier.weight(1f).testTag("pj_save_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("保存", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = { viewModel.jumpNextPendingPingjiao() },
                        modifier = Modifier.weight(1f).testTag("pj_next_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("下一门", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = { viewModel.fillPingjiaoTextOnly() },
                        modifier = Modifier.weight(1f).testTag("pj_text_only_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("评语", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = ProPurple.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = statusMessage,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ProPurple,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }
        }

        // 2. Real Course Evaluation List Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "教务评教列表 (点选课程加载问卷)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clickable { viewModel.fetchPingjiaoListFromJwglxt() }
                            .testTag("pj_refresh_list_btn")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新列表", tint = ProPurple, modifier = Modifier.size(14.dp))
                        Text("刷新", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = ProPurple)
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(courses, key = { _, item -> item.id }) { idx, item ->
                        PingjiaoCourseCard(
                            item = item,
                            isSelected = idx == currentIndex,
                            onClick = { viewModel.selectPingjiaoCourse(idx) }
                        )
                    }
                }
            }
        }

            // 3. Open WebView to Confirm & Final Submit
            OutlinedButton(
                onClick = {
                    viewModel.openSsoShortcut(
                        JwglxtWebEngine.APP_ID_JWGLXT,
                        "#ecut_target=pingjiao"
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_pj_webview_btn"),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("打开正方教务评教页确认提交", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            }
        }
    }
    }
}

@Composable
private fun PingjiaoCourseCard(
    item: PingjiaoCourseItem,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val isDone = !item.isPending
    val borderColor = when {
        isSelected -> ProPurple
        isDone -> ProGreen.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outline
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(11.dp),
        color = if (isSelected) ProPurple.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(if (isSelected) 1.4.dp else 0.7.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = item.courseName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (isSelected) {
                        Surface(
                            color = ProPurple,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = "当前",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                            )
                        }
                    }
                }

                Surface(
                    color = if (isDone) ProGreen.copy(alpha = 0.16f) else ProOrange.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(99.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (isDone) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = ProGreen,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        Text(
                            text = item.status,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isDone) ProGreen else ProOrange
                        )
                    }
                }
            }

            Text(
                text = "授课教师: ${item.teacherName}  ·  ${item.courseCategory}",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (item.filledMode != null || item.comment.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (item.filledMode != null) {
                            Text(
                                text = "填充模式：${item.filledMode}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = ProPurple
                            )
                        }
                        if (item.comment.isNotBlank()) {
                            Text(
                                text = "评语：\"${item.comment}\"",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
