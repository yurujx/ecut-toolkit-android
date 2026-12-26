package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.sync.CloudSyncUiState
import com.example.data.sync.SyncCrypto
import com.example.data.sync.SyncPairingUri
import com.example.data.sync.SyncScope
import com.example.ui.theme.ProBlue
import com.example.ui.theme.ProGreen
import com.example.ui.theme.ProOrange
import com.example.ui.theme.ProRed
import com.example.util.QrCodeUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatCloudSyncTime(millis: Long): String {
    if (millis <= 0L) return ""
    return SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date(millis))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudSyncSheet(
    state: CloudSyncUiState,
    initialSecret: String,
    onGenerateSecret: () -> String,
    onSaveAndSync: (endpointUrl: String, secret: String) -> Unit,
    onSyncNow: () -> Unit,
    onPauseSync: () -> Unit,
    onDeleteCloudVault: () -> Unit,
    onShowTip: (type: String, msg: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var endpointInput by remember { mutableStateOf(state.endpointUrl) }
    var secretInput by remember { mutableStateOf(initialSecret) }
    var showSecretPlain by remember { mutableStateOf(initialSecret.isBlank()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var pairingQrUri by remember { mutableStateOf<String?>(null) }

    // Keep fields cleared if remote vault was just deleted and disconnected
    LaunchedEffect(state.hasSecret) {
        if (!state.hasSecret && !state.isEnabled && initialSecret.isNotBlank() && secretInput == initialSecret) {
            secretInput = ""
        }
    }

    val normalizedSecret = remember(secretInput) { SyncCrypto.normalizeSecret(secretInput) }
    val normalizedEndpoint = remember(endpointInput) { endpointInput.trim().trimEnd('/') }
    val liveVaultPreview = remember(normalizedSecret) {
        if (normalizedSecret.length >= 8) SyncCrypto.deriveVaultId(normalizedSecret).take(8) else ""
    }
    val hasConfigChanges = normalizedSecret != SyncCrypto.normalizeSecret(initialSecret) ||
        normalizedEndpoint.ifEmpty { SyncCrypto.DEFAULT_ENDPOINT_URL } != state.endpointUrl
    val isBusy = state.isSyncing || state.isDeletingVault

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
                .testTag("cloud_sync_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background((if (state.isEnabled) ProGreen else ProBlue).copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                state.isSyncing -> Icons.Default.CloudSync
                                state.isEnabled -> Icons.Default.CloudDone
                                else -> Icons.Default.CloudOff
                            },
                            contentDescription = "跨端加密云同步",
                            tint = if (state.isEnabled) ProGreen else ProBlue,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "跨端加密云同步",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = ProGreen,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "iOS / Android · AES-256-GCM 端到端加密",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = when {
                        state.isSyncing -> ProOrange.copy(alpha = 0.15f)
                        state.isEnabled -> ProGreen.copy(alpha = 0.15f)
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Text(
                        text = when {
                            state.isSyncing -> "同步中"
                            state.isEnabled -> "已开启"
                            else -> "未开启"
                        },
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            state.isSyncing -> ProOrange
                            state.isEnabled -> ProGreen
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Status & 4-Scope Revision Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (state.lastSyncMillis > 0L) {
                                "上次同步：${formatCloudSyncTime(state.lastSyncMillis)}"
                            } else {
                                "尚未同步过云端加密库"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (liveVaultPreview.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = primary.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = "库 #${liveVaultPreview}",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    if (state.lastSyncStatusText.isNotBlank()) {
                        Text(
                            text = state.lastSyncStatusText,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // 4-Scope revision chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SyncScope.entries.forEach { scope ->
                            val rev = state.scopeRevs[scope] ?: 0
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 5.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = scope.displayName,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "v$rev",
                                        fontSize = 11.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = if (rev > 0) primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (!state.lastError.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = ProRed.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = state.lastError,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = ProRed,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            // Sync Secret Input
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "同步密钥（跨端唯一凭证）",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedTextField(
                    value = secretInput,
                    onValueChange = { secretInput = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cloud_sync_secret_input"),
                    singleLine = true,
                    enabled = !isBusy,
                    placeholder = {
                        Text(
                            text = "ecut-XXXXXX-XXXXXX-XXXXXX-XXXXXX",
                            fontSize = 12.5.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp
                    ),
                    visualTransformation = if (showSecretPlain) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(
                            onClick = { showSecretPlain = !showSecretPlain },
                            modifier = Modifier.testTag("cloud_sync_toggle_secret_vis")
                        ) {
                            Icon(
                                imageVector = if (showSecretPlain) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showSecretPlain) "隐藏密钥" else "显示密钥"
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            secretInput = onGenerateSecret()
                            showSecretPlain = true
                            onShowTip("ok", "已生成新同步密钥，请妥善保存并在其他设备填入")
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cloud_sync_generate_secret_btn")
                    ) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("生成新密钥", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = {
                            val sec = SyncCrypto.normalizeSecret(secretInput)
                            if (sec.isEmpty()) {
                                onShowTip("warn", "当前没有可复制的密钥")
                            } else {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("ECUT Sync Secret", sec))
                                onShowTip("ok", "已复制同步密钥，可直接粘贴到 iOS / Android 端")
                            }
                        },
                        enabled = !isBusy && normalizedSecret.isNotEmpty(),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cloud_sync_copy_secret_btn")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("复制密钥", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                            if (text.isEmpty()) {
                                onShowTip("warn", "剪贴板为空")
                            } else if (text.lowercase(Locale.ROOT).startsWith("ecutsync://")) {
                                SyncPairingUri.decode(text).onSuccess { payload ->
                                    payload.endpoint?.let { endpointInput = it }
                                    secretInput = payload.secret
                                    onShowTip("ok", "已识别配对链接并填入服务器与密钥")
                                }.onFailure { err ->
                                    onShowTip("err", err.message ?: "配对链接无效")
                                }
                            } else {
                                secretInput = text
                                onShowTip("ok", "已从剪贴板粘贴密钥")
                            }
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cloud_sync_paste_secret_btn")
                    ) {
                        Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("粘贴密钥", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }

                // Cross-Platform QR Pairing Row (iOS <-> Android ecutsync://pair)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            QrCodeUtils.launchQrScanner(
                                context = context,
                                onScanned = { raw ->
                                    SyncPairingUri.decode(raw).onSuccess { payload ->
                                        val targetEndpoint = payload.endpoint
                                            ?: normalizedEndpoint.ifEmpty { SyncCrypto.DEFAULT_ENDPOINT_URL }
                                        endpointInput = targetEndpoint
                                        secretInput = payload.secret
                                        onShowTip("ok", "扫码配对成功，正在加密同步…")
                                        onSaveAndSync(targetEndpoint, payload.secret)
                                    }.onFailure { err ->
                                        onShowTip("err", err.message ?: "无法解析配对二维码")
                                    }
                                },
                                onError = { msg -> onShowTip("warn", msg) }
                            )
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cloud_sync_scan_qr_btn")
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = "扫码配对", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("扫码配对", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }

                    FilledTonalButton(
                        onClick = {
                            val targetEndpoint = normalizedEndpoint.ifEmpty { SyncCrypto.DEFAULT_ENDPOINT_URL }
                            SyncPairingUri.encode(targetEndpoint, secretInput).onSuccess { uri ->
                                pairingQrUri = uri
                            }.onFailure { err ->
                                onShowTip("warn", err.message ?: "请先填写有效密钥与 HTTPS 地址")
                            }
                        },
                        enabled = !isBusy && normalizedSecret.length >= 8,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cloud_sync_show_qr_btn")
                    ) {
                        Icon(Icons.Default.QrCode2, contentDescription = "生成配对二维码", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("生成配对二维码", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }

                Text(
                    text = "密钥通过 Android Keystore 硬件加密仅保存在本机，服务端仅存储 AES-256-GCM 密文与分片版本号，无法读取你的课表、提醒与成绩。",
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Server Endpoint Input
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "同步服务器地址",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (normalizedEndpoint != SyncCrypto.DEFAULT_ENDPOINT_URL) {
                        TextButton(
                            onClick = { endpointInput = SyncCrypto.DEFAULT_ENDPOINT_URL },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            enabled = !isBusy
                        ) {
                            Text("恢复默认", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                OutlinedTextField(
                    value = endpointInput,
                    onValueChange = { endpointInput = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cloud_sync_endpoint_input"),
                    singleLine = true,
                    enabled = !isBusy,
                    placeholder = { Text(SyncCrypto.DEFAULT_ENDPOINT_URL, fontSize = 12.5.sp) },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

            // Primary Action Buttons
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val showSaveAndSync = !state.isEnabled || hasConfigChanges
                Button(
                    onClick = {
                        if (showSaveAndSync) {
                            onSaveAndSync(endpointInput, secretInput)
                        } else {
                            onSyncNow()
                        }
                    },
                    enabled = !isBusy && normalizedSecret.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("cloud_sync_primary_btn")
                ) {
                    if (state.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("正在加密双向同步…", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    } else {
                        Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (showSaveAndSync) "保存配置并立即同步" else "立即双向同步",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }

                if (state.isEnabled) {
                    OutlinedButton(
                        onClick = onPauseSync,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("cloud_sync_pause_btn")
                    ) {
                        Icon(Icons.Default.PauseCircleOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("暂停云同步（保留本地数据）", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                    }
                }

                if (state.hasSecret || state.isEnabled) {
                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ProRed.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ProRed),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("cloud_sync_delete_vault_btn")
                    ) {
                        if (state.isDeletingVault) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = ProRed
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("正在清空云端加密库…", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        } else {
                            Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("清空云端加密库并断开同步", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }

    pairingQrUri?.let { qrUri ->
        val qrBitmap = remember(qrUri) { QrCodeUtils.generateQrBitmap(qrUri, 640) }
        AlertDialog(
            onDismissRequest = { pairingQrUri = null },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCode2,
                        contentDescription = null,
                        tint = primary
                    )
                    Text("跨端配对二维码", fontWeight = FontWeight.ExtraBold)
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Pure white high-contrast container so Dark Mode remains effortlessly scannable
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Box(
                            modifier = Modifier.padding(14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (qrBitmap != null) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "跨端加密云同步配对二维码",
                                    modifier = Modifier
                                        .size(216.dp)
                                        .testTag("cloud_sync_pairing_qr_image")
                                )
                            } else {
                                Text(
                                    text = "二维码生成失败",
                                    color = ProRed,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }

                    Text(
                        text = "在另一台 iOS 或 Android 设备打开「跨端云同步 → 扫码配对」，即可自动填入服务器地址与加密密钥并同步。",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = ProOrange.copy(alpha = 0.12f),
                        border = BorderStroke(0.5.dp, ProOrange.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = "安全提示",
                                tint = ProOrange,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "二维码含端到端加密密钥，切勿公开截图或转发给他人。",
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ProOrange
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { pairingQrUri = null },
                    modifier = Modifier.testTag("cloud_sync_close_qr_btn")
                ) {
                    Text("关闭", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("ECUT Sync Pairing URI", qrUri))
                        onShowTip("ok", "已复制配对链接（注意保密）")
                    },
                    modifier = Modifier.testTag("cloud_sync_copy_qr_uri_btn")
                ) {
                    Text("复制配对链接")
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = {
                Text(
                    text = "清空云端加密库？",
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Text(
                    text = "将永久删除服务器中该密钥对应的所有云端密文分片，并清除本机保存的同步密钥与游标。本机已有课表、提醒与成绩数据不会被删除。",
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        secretInput = ""
                        onDeleteCloudVault()
                    },
                    modifier = Modifier.testTag("cloud_sync_confirm_delete_btn")
                ) {
                    Text("确认清空", color = ProRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("取消")
                }
            }
        )
    }
}
