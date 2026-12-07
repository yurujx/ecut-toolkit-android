package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.NetworkDetectMode
import com.example.data.local.NetworkRoute
import com.example.data.local.SessionState
import com.example.data.sync.CloudSyncUiState
import com.example.ui.components.LogoutConfirmDialog
import com.example.ui.theme.ProBlue
import com.example.ui.theme.ProGreen
import com.example.ui.theme.ProOrange
import com.example.ui.theme.ProPurple
import com.example.ui.theme.ProRed
import com.example.util.SecureCredentialStore
import com.example.webview.JwglxtWebEngine

/**
 * 4th Bottom Tab ("更多"):
 * - Account & 172 Auto-Network Hub Card
 * - 2x2 Academic Toolbox (空闲教室 / 一键评教 / 官方成绩单 PDF / 学业进度)
 * - Pre-class Notification & Reminder Settings
 * - Direct Official Portal Shortcuts
 */
@Composable
fun MoreScreen(
    studentName: String,
    networkDetectMode: NetworkDetectMode,
    networkRoute: NetworkRoute,
    networkProbeDetail: String,
    isProbingNetwork: Boolean,
    sessionState: SessionState,
    savedCredentials: SecureCredentialStore.SavedCredentials,
    autoLoginEnabled: Boolean,
    isAutoLoggingIn: Boolean,
    isGrabberRunning: Boolean,
    pendingPingjiaoCount: Int,
    preClassNotifyEnabled: Boolean,
    preClassLeadMinutes: Int,
    cloudSyncState: CloudSyncUiState,
    onOpenCloudSync: () -> Unit,
    onQuickCloudSync: () -> Unit,
    onSelectDetectMode: (NetworkDetectMode) -> Unit,
    onReprobeNow: () -> Unit,
    onOpenAuthSheet: (String?) -> Unit,
    onToggleAutoLogin: (Boolean) -> Unit,
    onTriggerAutoLoginNow: () -> Unit,
    onLogout: (clearSavedCreds: Boolean) -> Unit,
    onClearSavedCredentials: () -> Unit,
    onTogglePreClassNotify: (Boolean) -> Unit,
    onSelectLeadMinutes: (Int) -> Unit,
    onOpenGrabber: () -> Unit,
    onOpenPingjiao: () -> Unit,
    onRequestTranscriptPdf: (isA3: Boolean, formatLabel: String) -> Unit,
    onOpenAcademicProgress: () -> Unit,
    onOpenSsoApp: (String, String) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    var showPdfFormatDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    val hasSavedCreds = savedCredentials.rememberEnabled && savedCredentials.username.isNotBlank() && savedCredentials.password.isNotBlank()

    val statusColor = when {
        isAutoLoggingIn -> primary
        sessionState == SessionState.LIVE_JWGLXT -> ProGreen
        sessionState == SessionState.PORTAL_LOGGED_IN -> primary
        sessionState == SessionState.SYNCING -> ProOrange
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("more_screen"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Account & Session Card
        item(key = "more_account") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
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
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = if (studentName.isNotBlank()) studentName else "东华理工教务账号",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (isAutoLoggingIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(10.dp),
                                        strokeWidth = 1.6.dp,
                                        color = primary
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(statusColor)
                                    )
                                }
                                Text(
                                    text = if (isAutoLoggingIn) "正在自动选网并登录…" else "${sessionState.label} · ${networkRoute.shortLabel}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = statusColor
                                )
                            }
                        }

                        Button(
                            onClick = { onOpenAuthSheet(null) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = primary),
                            modifier = Modifier.testTag("more_login_btn")
                        ) {
                            Icon(Icons.Default.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (sessionState == SessionState.LIVE_JWGLXT) "教务主页" else "登录教务",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            )
                        }
                    }

                    // One-Tap Auto Login (when logged out + creds saved) OR Manual Logout (when logged in)
                    if (sessionState != SessionState.NOT_LOGGED_IN || isAutoLoggingIn) {
                        OutlinedButton(
                            onClick = { showLogoutDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ProRed.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ProRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("more_logout_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isAutoLoggingIn) "停止并退出登录" else "退出当前教务登录",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            )
                        }
                    } else if (hasSavedCreds) {
                        OutlinedButton(
                            onClick = onTriggerAutoLoginNow,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, primary.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("more_one_tap_auto_login_btn")
                        ) {
                            Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "一键自动选网并静默登录",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            )
                        }
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)

                    // Optional Startup Auto Network + Auto Login Switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "启动软件自动选网登录",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (hasSavedCreds) "自动探测 172 内网/VPN 并静默登录，遇验证码自动弹出" else "开启后需在登录页勾选「加密记住密码」生效",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 15.sp
                            )
                        }
                        Switch(
                            checked = autoLoginEnabled,
                            onCheckedChange = onToggleAutoLogin,
                            colors = SwitchDefaults.colors(checkedTrackColor = ProGreen),
                            modifier = Modifier.testTag("more_auto_login_switch")
                        )
                    }

                    if (savedCredentials.rememberEnabled && savedCredentials.username.isNotBlank()) {
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null, tint = ProGreen, modifier = Modifier.size(15.dp))
                                Text(
                                    text = "已硬件加密保存学号：${savedCredentials.username}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "清除",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = ProRed,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onClearSavedCredentials() }
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }

        // 1.5 Cross-Platform E2EE Cloud Sync Entry Card
        item(key = "more_cloud_sync") {
            val syncAccent = when {
                cloudSyncState.isSyncing -> ProOrange
                cloudSyncState.isEnabled -> ProGreen
                else -> ProBlue
            }
            val badgeLabel = when {
                cloudSyncState.isSyncing -> "同步中"
                cloudSyncState.isEnabled -> "已开启"
                else -> "未开启"
            }
            val subtitleText = when {
                cloudSyncState.isSyncing -> "正在双向加密同步云端数据…"
                !cloudSyncState.lastError.isNullOrBlank() -> cloudSyncState.lastError
                cloudSyncState.lastSyncMillis > 0L -> "上次同步：${formatCloudSyncTime(cloudSyncState.lastSyncMillis)}"
                else -> "iOS / Android 端到端加密互通"
            }
            val subtitleColor = if (!cloudSyncState.lastError.isNullOrBlank() && !cloudSyncState.isSyncing) {
                ProRed
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onOpenCloudSync() }
                    .testTag("more_cloud_sync_card"),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(syncAccent.copy(alpha = 0.13f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (cloudSyncState.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = syncAccent
                            )
                        } else {
                            Icon(
                                imageVector = when {
                                    cloudSyncState.isEnabled -> Icons.Default.CloudDone
                                    else -> Icons.Default.CloudSync
                                },
                                contentDescription = "跨端加密云同步",
                                tint = syncAccent,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "跨端加密云同步",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (cloudSyncState.isEnabled || cloudSyncState.isSyncing) {
                                    syncAccent.copy(alpha = 0.14f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                }
                            ) {
                                Text(
                                    text = badgeLabel,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (cloudSyncState.isEnabled || cloudSyncState.isSyncing) {
                                        syncAccent
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = subtitleText,
                            fontSize = 11.5.sp,
                            color = subtitleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (cloudSyncState.isEnabled && !cloudSyncState.isSyncing) {
                        IconButton(
                            onClick = onQuickCloudSync,
                            modifier = Modifier.testTag("more_cloud_sync_quick_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = "立即双向同步",
                                tint = primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "打开云同步设置",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // 2. 2x2 Academic Toolbox Grid
        item(key = "more_toolbox") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "教务工具箱",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ToolGridCard(
                        icon = Icons.Default.Explore,
                        title = "自主选课",
                        subtitle = "查课余量 · 捡漏监控",
                        tint = ProBlue,
                        badgeText = if (isGrabberRunning) "监控" else null,
                        onClick = onOpenGrabber,
                        modifier = Modifier.weight(1f).testTag("tool_course_grabber")
                    )
                    ToolGridCard(
                        icon = Icons.Default.RateReview,
                        title = "一键评教",
                        subtitle = "自动填充 · 极速保底",
                        tint = ProPurple,
                        badgeText = if (pendingPingjiaoCount > 0) "$pendingPingjiaoCount" else null,
                        onClick = onOpenPingjiao,
                        modifier = Modifier.weight(1f).testTag("tool_pingjiao")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ToolGridCard(
                        icon = Icons.Default.PictureAsPdf,
                        title = "官方成绩单",
                        subtitle = "A4 / A3 PDF 直出打印",
                        tint = ProRed,
                        badgeText = null,
                        onClick = { showPdfFormatDialog = true },
                        modifier = Modifier.weight(1f).testTag("tool_transcript_pdf")
                    )
                    ToolGridCard(
                        icon = Icons.Default.School,
                        title = "学业进度",
                        subtitle = "培养方案 · 毕业学分审计",
                        tint = ProGreen,
                        badgeText = null,
                        onClick = onOpenAcademicProgress,
                        modifier = Modifier.weight(1f).testTag("tool_academic_progress")
                    )
                }
            }
        }

        // 3. 172 Intranet Auto-Detection Card
        item(key = "more_network") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Radar, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
                            Text("校内 / 校外网络通道", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onReprobeNow() }
                                .testTag("more_reprobe_btn"),
                            color = primary.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (isProbingNetwork) {
                                    CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.6.dp, color = primary)
                                } else {
                                    Icon(Icons.Default.Refresh, contentDescription = "重新探测", tint = primary, modifier = Modifier.size(13.dp))
                                }
                                Text("重新探测", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = primary)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        NetworkDetectMode.entries.forEach { mode ->
                            val selected = mode == networkDetectMode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) primary else Color.Transparent)
                                    .clickable { onSelectDetectMode(mode) }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.shortLabel,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Text(
                        text = networkProbeDetail,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        // 4. Pre-Class Notification Settings Card
        item(key = "more_notify") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = ProOrange, modifier = Modifier.size(18.dp))
                            Column {
                                Text("课前系统通知提醒", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text("未来 7 天课程滚动排程推送，重启自动恢复", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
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
                                        .clickable { onSelectLeadMinutes(mins) },
                                    color = if (active) primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "${mins}分钟",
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
        }

        // 5. Direct Web Shortcuts
        item(key = "more_shortcuts") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "教务网页直达",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                val shortcuts = listOf(
                    "正方教务首页" to { onOpenSsoApp(JwglxtWebEngine.APP_ID_JWGLXT, "") },
                    "网上办事大厅" to { onOpenAuthSheet("${networkRoute.ehallOrigin}/new/index.html") },
                    "学生课表原页" to { onOpenSsoApp(JwglxtWebEngine.APP_ID_SCHEDULE, "") },
                    "学生成绩原页" to { onOpenSsoApp(JwglxtWebEngine.APP_ID_GRADES, "") },
                    "自主选课原页" to { onOpenSsoApp(JwglxtWebEngine.APP_ID_GRABBER, "") },
                    "学生评教原页" to { onOpenSsoApp(JwglxtWebEngine.APP_ID_JWGLXT, "#ecut_target=pingjiao") }
                )
                shortcuts.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { (label, action) ->
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(11.dp))
                                    .clickable { action() },
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(11.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.OpenInBrowser,
                                        contentDescription = null,
                                        tint = primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = label,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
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

    if (showLogoutDialog) {
        LogoutConfirmDialog(
            hasSavedCredentials = hasSavedCreds,
            onDismiss = { showLogoutDialog = false },
            onConfirm = { clearCreds ->
                showLogoutDialog = false
                onLogout(clearCreds)
            }
        )
    }
}

@Composable
private fun ToolGridCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    badgeText: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(tint.copy(alpha = 0.13f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = tint,
                        modifier = Modifier.size(21.dp)
                    )
                }
                if (badgeText != null) {
                    Badge(containerColor = ProRed) {
                        Text(badgeText, color = Color.White, fontSize = 10.sp)
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
