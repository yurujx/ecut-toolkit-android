package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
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
import com.example.ui.theme.ProBlue
import com.example.ui.theme.ProCyan
import com.example.ui.theme.ProGreen
import com.example.ui.theme.ProOrange
import com.example.ui.theme.ProPurple
import com.example.ui.theme.ProRed
import com.example.util.SecureCredentialStore
import com.example.webview.JwglxtWebEngine
import kotlin.random.Random

/**
 * Slim, modern, uncluttered Top Bar:
 * Left: Module Title + single unified connection pill (tap to open Account & Network Hub).
 * Right: Sync action + Control Center icon (no giant red Login block or 3-dot clutter).
 */
@Composable
fun TopSessionAndNetworkBar(
    moduleTitle: String,
    networkDetectMode: NetworkDetectMode,
    networkRoute: NetworkRoute,
    isProbingNetwork: Boolean,
    isAutoLoggingIn: Boolean = false,
    sessionState: SessionState,
    onOpenAccountHub: () -> Unit,
    onSyncNow: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val statusColor = when {
        isAutoLoggingIn -> primary
        sessionState == SessionState.LIVE_JWGLXT -> ProGreen
        sessionState == SessionState.PORTAL_LOGGED_IN -> primary
        sessionState == SessionState.SYNCING -> ProOrange
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val routePrefix = when {
        isProbingNetwork -> "探测中"
        networkDetectMode == NetworkDetectMode.AUTO -> "自动·${networkRoute.shortLabel}"
        else -> networkRoute.shortLabel
    }

    val statusText = if (isAutoLoggingIn) "自动登录中…" else sessionState.shortLabel

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(54.dp)
                    .padding(start = 16.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = moduleTitle,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )

                Spacer(modifier = Modifier.width(10.dp))

                // Unified Connection & Route Status Pill
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .clickable { onOpenAccountHub() }
                        .testTag("network_route_switcher"),
                    color = statusColor.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(99.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (isProbingNetwork || isAutoLoggingIn || sessionState == SessionState.SYNCING) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(10.dp),
                                strokeWidth = 1.6.dp,
                                color = statusColor
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                        }
                        Text(
                            text = "$routePrefix · $statusText",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onSyncNow,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("sync_jwglxt_btn")
                    ) {
                        if (sessionState == SessionState.SYNCING) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = primary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.CloudSync,
                                contentDescription = "同步教务数据",
                                tint = primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenAccountHub,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("open_account_hub_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AccountCircle,
                            contentDescription = "账号、网络与教务中心",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
        }
    }
}

/**
 * Unified Account, 172 Network Auto-Detection, Pre-Class Notification & Portal Shortcuts BottomSheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountHubBottomSheet(
    networkDetectMode: NetworkDetectMode,
    networkRoute: NetworkRoute,
    networkProbeDetail: String,
    isProbingNetwork: Boolean,
    sessionState: SessionState,
    savedCredentials: SecureCredentialStore.SavedCredentials,
    autoLoginEnabled: Boolean,
    isAutoLoggingIn: Boolean,
    preClassNotifyEnabled: Boolean,
    preClassLeadMinutes: Int,
    onSelectDetectMode: (NetworkDetectMode) -> Unit,
    onReprobeNow: () -> Unit,
    onOpenAuthSheet: (String?) -> Unit,
    onToggleAutoLogin: (Boolean) -> Unit,
    onTriggerAutoLoginNow: () -> Unit,
    onLogout: (clearSavedCreds: Boolean) -> Unit,
    onClearSavedCredentials: () -> Unit,
    onTogglePreClassNotify: (Boolean) -> Unit,
    onSelectLeadMinutes: (Int) -> Unit,
    onOpenSsoApp: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val primary = MaterialTheme.colorScheme.primary
    var showLogoutDialog by remember { mutableStateOf(false) }
    val hasSavedCreds = savedCredentials.rememberEnabled && savedCredentials.username.isNotBlank() && savedCredentials.password.isNotBlank()
    val statusColor = when {
        isAutoLoggingIn -> primary
        sessionState == SessionState.LIVE_JWGLXT -> ProGreen
        sessionState == SessionState.PORTAL_LOGGED_IN -> primary
        sessionState == SessionState.SYNCING -> ProOrange
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Account & Login Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "东华理工教务会话",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isAutoLoggingIn) "正在自动选网并静默登录…" else sessionState.label,
                                fontSize = 12.sp,
                                color = statusColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Button(
                            onClick = {
                                onDismiss()
                                onOpenAuthSheet(null)
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = primary),
                            modifier = Modifier.testTag("open_auth_sheet_btn")
                        ) {
                            Icon(Icons.Default.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (sessionState == SessionState.LIVE_JWGLXT) "打开教务" else "统一认证登录",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            )
                        }
                    }

                    // Quick Action Row: One-Tap Auto Login (when logged out + creds saved) OR Manual Logout (when logged in)
                    if (sessionState != SessionState.NOT_LOGGED_IN || isAutoLoggingIn) {
                        OutlinedButton(
                            onClick = { showLogoutDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ProRed.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ProRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("hub_logout_btn")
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
                            onClick = {
                                onDismiss()
                                onTriggerAutoLoginNow()
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, primary.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("hub_one_tap_auto_login_btn")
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

                    // Optional Startup Full Auto-Login Switch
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
                                text = if (hasSavedCreds) "自动识别校内/VPN 并静默登录，遇验证码自动弹出" else "开启后需在登录页勾选「加密记住密码」生效",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 15.sp
                            )
                        }
                        Switch(
                            checked = autoLoginEnabled,
                            onCheckedChange = onToggleAutoLogin,
                            colors = SwitchDefaults.colors(checkedTrackColor = ProGreen),
                            modifier = Modifier.testTag("hub_auto_login_switch")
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
                                    text = "已加密记住学号：${savedCredentials.username}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "清除",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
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

            // 2. 172 Intranet Auto-Detection & Route Switch
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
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
                            Icon(Icons.Default.Radar, contentDescription = null, tint = primary, modifier = Modifier.size(17.dp))
                            Text("网络通道 (172 内网自动探针)", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onReprobeNow() }
                                .testTag("reprobe_network_btn"),
                            color = primary.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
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
                            .background(MaterialTheme.colorScheme.surface)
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
                                    .padding(vertical = 7.dp)
                                    .testTag("net_mode_${mode.name.lowercase()}"),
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

            // 3. Pre-Class System Notification Controls
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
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
                                Text("自动为未来 7 天课程排程系统推送", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Switch(
                            checked = preClassNotifyEnabled,
                            onCheckedChange = onTogglePreClassNotify,
                            colors = SwitchDefaults.colors(checkedTrackColor = ProGreen),
                            modifier = Modifier.testTag("pre_class_notify_switch")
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
                                    color = if (active) primary else MaterialTheme.colorScheme.surface,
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

            // 4. Quick Official Portal Shortcuts (2-column grid)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "教务网页直达",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onDismiss()
                                        action()
                                    },
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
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

    if (showLogoutDialog) {
        LogoutConfirmDialog(
            hasSavedCredentials = hasSavedCreds,
            onDismiss = { showLogoutDialog = false },
            onConfirm = { clearCreds ->
                showLogoutDialog = false
                onDismiss()
                onLogout(clearCreds)
            }
        )
    }
}

@Composable
fun LogoutConfirmDialog(
    hasSavedCredentials: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (clearSavedCreds: Boolean) -> Unit
) {
    var clearCreds by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "退出教务登录",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "将清除当前统一认证与正方教务的网页登录状态（已缓存到本地的课表和成绩仍会保留）。",
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (hasSavedCredentials) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { clearCreds = !clearCreds }
                            .padding(vertical = 4.dp)
                    ) {
                        Checkbox(
                            checked = clearCreds,
                            onCheckedChange = null,
                            colors = CheckboxDefaults.colors(checkedColor = ProRed),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "同时清除本地加密记住的密码并关闭自动登录",
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(clearCreds) },
                colors = ButtonDefaults.buttonColors(containerColor = ProRed),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("confirm_logout_btn")
            ) {
                Text("确认退出", fontWeight = FontWeight.Bold, color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

/**
 * Floating transient toast pill that auto-dismisses and never causes layout shift.
 */
@Composable
fun FloatingToastPill(
    toast: Pair<String, String>?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = toast != null,
        enter = fadeIn(tween(200)) + slideInVertically(tween(220)) { it / 2 },
        exit = fadeOut(tween(220)) + slideOutVertically(tween(220)) { it / 2 },
        modifier = modifier
    ) {
        if (toast != null) {
            val (type, msg) = toast
            val (bg, icon) = when (type) {
                "ok" -> Color(0xFF1A2621) to Icons.Default.CheckCircle
                "warn" -> Color(0xFF2B2317) to Icons.Default.Info
                else -> Color(0xFF2E1A1A) to Icons.Default.ErrorOutline
            }
            val tint = when (type) {
                "ok" -> ProGreen
                "warn" -> ProOrange
                else -> ProRed
            }
            Surface(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .clickable { onDismiss() },
                shape = RoundedCornerShape(99.dp),
                color = bg.copy(alpha = 0.95f),
                shadowElevation = 6.dp,
                border = BorderStroke(0.6.dp, tint.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = msg,
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun EmptySyncStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    buttonLabel: String,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    onActionClick: () -> Unit,
    secondaryLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onActionClick,
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                modifier = Modifier.testTag("empty_state_primary_btn")
            ) {
                Icon(Icons.Default.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = buttonLabel, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            }
            if (secondaryLabel != null && onSecondaryClick != null) {
                Text(
                    text = secondaryLabel,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSecondaryClick() }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

private data class ConfettiPiece(
    val xFraction: Float,
    val speed: Float,
    val color: Color,
    val sizeDp: Float,
    val isCircle: Boolean,
    val startDelay: Float
)

@Composable
fun ConfettiOverlay(visible: Boolean) {
    if (!visible) return

    val colors = remember { listOf(ProBlue, ProGreen, ProRed, ProOrange, ProPurple, ProCyan) }
    val pieces = remember {
        List(60) { i ->
            ConfettiPiece(
                xFraction = Random.nextFloat(),
                speed = 0.6f + Random.nextFloat() * 0.7f,
                color = colors[i % colors.size],
                sizeDp = 7f + Random.nextFloat() * 5f,
                isCircle = Random.nextBoolean(),
                startDelay = Random.nextFloat() * 0.25f
            )
        }
    }

    val transition = rememberInfiniteTransition(label = "confetti")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "confetti_fall"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        pieces.forEach { p ->
            val adj = ((progress - p.startDelay).coerceAtLeast(0f) * p.speed).coerceAtMost(1.1f)
            if (adj > 0f && adj <= 1.05f) {
                val x = p.xFraction * size.width
                val y = adj * size.height
                val px = p.sizeDp.dp.toPx()
                if (p.isCircle) {
                    drawCircle(
                        color = p.color,
                        radius = px / 2f,
                        center = Offset(x, y)
                    )
                } else {
                    rotate(degrees = adj * 540f, pivot = Offset(x, y)) {
                        drawRect(
                            color = p.color,
                            topLeft = Offset(x - px / 2f, y - px / 2f),
                            size = Size(px, px * 0.7f)
                        )
                    }
                }
            }
        }
    }
}
