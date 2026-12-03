package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.print.PrintAttributes
import android.print.PrintManager
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.local.NetworkRoute
import com.example.data.local.SessionState
import com.example.ui.theme.ProGreen
import com.example.util.SecureCredentialStore
import com.example.viewmodel.EcutViewModel

/**
 * Persistent WebView host with:
 * - Native Android Autofill-compatible Quick-Fill Bar (EditText with AUTOFILL_HINT_USERNAME / PASSWORD)
 *   supporting System Password Managers, Bitwarden/1Password, and IME password autofill.
 * - Hardware-encrypted "Remember Password" via Android Keystore (AES-256-GCM).
 * - Preserves persistent WebView attachment when hidden (View.INVISIBLE) so cookies and background JS keep working.
 */
@Composable
fun AuthWebViewHost(
    visible: Boolean,
    viewModel: EcutViewModel,
    networkRoute: NetworkRoute,
    sessionState: SessionState,
    isOnLoginPage: Boolean,
    savedCredentials: SecureCredentialStore.SavedCredentials,
    autoLoginEnabled: Boolean,
    currentUrl: String,
    currentTitle: String,
    bannerText: String,
    onToggleAutoLogin: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val context = LocalContext.current
    var quickFillExpanded by remember { mutableStateOf(true) }
    var usernameInput by remember { mutableStateOf(savedCredentials.username) }
    var passwordInput by remember { mutableStateOf(savedCredentials.password) }
    var rememberChecked by remember { mutableStateOf(savedCredentials.rememberEnabled) }

    LaunchedEffect(savedCredentials) {
        if (!savedCredentials.rememberEnabled && savedCredentials.username.isEmpty()) {
            usernameInput = ""
            passwordInput = ""
        } else {
            if (usernameInput.isEmpty() && savedCredentials.username.isNotEmpty()) {
                usernameInput = savedCredentials.username
            }
            if (passwordInput.isEmpty() && savedCredentials.password.isNotEmpty()) {
                passwordInput = savedCredentials.password
            }
        }
        rememberChecked = savedCredentials.rememberEnabled
    }

    LaunchedEffect(isOnLoginPage) {
        quickFillExpanded = isOnLoginPage
    }

    BackHandler(enabled = visible) {
        val wv = viewModel.webEngine.getOrCreateWebView()
        if (wv.canGoBack()) {
            wv.goBack()
        } else {
            onDismiss()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (visible) {
                    Modifier
                        .background(MaterialTheme.colorScheme.background)
                        .navigationBarsPadding()
                        .testTag("auth_webview_sheet")
                } else {
                    Modifier
                }
            )
    ) {
        if (visible) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                ) {
                    // 1. Top Navigation Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                val wv = viewModel.webEngine.getOrCreateWebView()
                                if (wv.canGoBack()) wv.goBack() else onDismiss()
                            },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "后退")
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 6.dp)
                        ) {
                            Text(
                                text = currentTitle.ifBlank { "校园统一身份认证" },
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = currentUrl,
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = {
                                val wv = viewModel.webEngine.getOrCreateWebView()
                                val activity = context.findHostActivity()
                                if (activity == null) {
                                    Toast.makeText(context, "无法获取打印服务，请稍后重试", Toast.LENGTH_SHORT).show()
                                } else {
                                    runCatching {
                                        val pm = activity.getSystemService(Context.PRINT_SERVICE) as PrintManager
                                        val jobName = currentTitle.ifBlank { "东华理工教务页面" }
                                        val adapter = wv.createPrintDocumentAdapter(jobName)
                                        pm.print(jobName, adapter, PrintAttributes.Builder().build())
                                    }.onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            "调起打印失败: ${err.message ?: "设备不支持打印服务"}",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("webview_print_btn")
                        ) {
                            Icon(Icons.Default.Print, contentDescription = "打印当前页")
                        }

                        IconButton(
                            onClick = { viewModel.webEngine.getOrCreateWebView().reload() },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "刷新网页")
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("close_auth_sheet_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "关闭")
                        }
                    }

                    // 2. Slim Action Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NetworkRoute.entries.forEach { route ->
                            val active = route == networkRoute
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .clickable {
                                        viewModel.switchNetworkRoute(route)
                                        viewModel.webEngine.loadPortal(route)
                                    },
                                color = if (active) primary else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(7.dp)
                            ) {
                                Text(
                                    text = route.shortLabel,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }

                        // Toggle Quick Password Fill Bar
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .clickable { quickFillExpanded = !quickFillExpanded }
                                .testTag("toggle_quick_fill_btn"),
                            color = if (quickFillExpanded) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(7.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Key,
                                    contentDescription = "密码填充",
                                    tint = if (quickFillExpanded) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "填充",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (quickFillExpanded) primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Icon(
                                    imageVector = if (quickFillExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = if (quickFillExpanded) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .clickable { viewModel.enterJwglxtFromAuthSheet() }
                                .testTag("auth_enter_jw_btn"),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(7.dp)
                        ) {
                            Text(
                                text = "进教务",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }

                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .clickable { viewModel.syncFromJwglxtNow() }
                                .testTag("auth_sync_now_btn"),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudSync,
                                contentDescription = "同步",
                                tint = ProGreen,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp).size(15.dp)
                            )
                        }

                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .clickable { onDismiss() }
                                .testTag("auth_done_btn"),
                            color = if (sessionState == SessionState.LIVE_JWGLXT) ProGreen else primary,
                            shape = RoundedCornerShape(7.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = "返回", tint = Color.White, modifier = Modifier.size(13.dp))
                                Text("返回", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }

                    // 3. Collapsible Native Autofill & Encrypted Remember Password Bar
                    AnimatedVisibility(visible = quickFillExpanded) {
                        NativeAutofillCredentialBar(
                            username = usernameInput,
                            password = passwordInput,
                            rememberChecked = rememberChecked,
                            autoLoginEnabled = autoLoginEnabled,
                            onUsernameChange = { usernameInput = it },
                            onPasswordChange = { passwordInput = it },
                            onRememberChange = { checked ->
                                rememberChecked = checked
                                if (!checked && autoLoginEnabled) {
                                    onToggleAutoLogin(false)
                                }
                            },
                            onAutoLoginToggle = { enabled ->
                                if (enabled && !rememberChecked) {
                                    rememberChecked = true
                                }
                                onToggleAutoLogin(enabled)
                            },
                            onFillWebForm = { autoSubmit ->
                                viewModel.saveAndInjectCredentials(
                                    username = usernameInput,
                                    password = passwordInput,
                                    remember = rememberChecked,
                                    autoSubmit = autoSubmit
                                )
                            }
                        )
                    }

                    // 4. Real-time Status Strip
                    val isLive = sessionState == SessionState.LIVE_JWGLXT
                    val bannerColor = if (isLive) ProGreen else primary
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bannerColor.copy(alpha = 0.09f))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = bannerText,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = bannerColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
        }

        // Persistent Attached WebView Instance
        AndroidView(
            factory = {
                val wv = viewModel.webEngine.getOrCreateWebView()
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.visibility = if (visible) View.VISIBLE else View.INVISIBLE
                wv.isClickable = visible
                wv.isFocusable = visible
                wv.isFocusableInTouchMode = visible
                wv
            },
            update = { wv ->
                wv.visibility = if (visible) View.VISIBLE else View.INVISIBLE
                wv.isClickable = visible
                wv.isFocusable = visible
                wv.isFocusableInTouchMode = visible
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
    }
}

/**
 * Uses genuine Android [EditText] fields with standard Autofill hints (AUTOFILL_HINT_USERNAME / PASSWORD)
 * so Android System Password Managers (Google/OEM/Bitwarden) and IME password autofill trigger 100% reliably.
 */
@Composable
private fun NativeAutofillCredentialBar(
    username: String,
    password: String,
    rememberChecked: Boolean,
    autoLoginEnabled: Boolean,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onRememberChange: (Boolean) -> Unit,
    onAutoLoginToggle: (Boolean) -> Unit,
    onFillWebForm: (autoSubmit: Boolean) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val textColorArgb = MaterialTheme.colorScheme.onSurface.toArgb()
    val hintColorArgb = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f).toArgb()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Native EditText for Username (100% System / IME Autofill compatible)
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp),
                    shape = RoundedCornerShape(9.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    AndroidView(
                        factory = { ctx ->
                            EditText(ctx).apply {
                                hint = "学号 (支持密码本填充)"
                                setText(username)
                                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                                setTextColor(textColorArgb)
                                setHintTextColor(hintColorArgb)
                                background = null
                                gravity = Gravity.CENTER_VERTICAL
                                setPadding(24, 0, 16, 0)
                                isSingleLine = true
                                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_YES
                                    setAutofillHints(View.AUTOFILL_HINT_USERNAME)
                                }
                                addTextChangedListener(object : TextWatcher {
                                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                                    override fun afterTextChanged(s: Editable?) {
                                        val next = s?.toString() ?: ""
                                        if (next != tag) {
                                            tag = next
                                            onUsernameChange(next)
                                        }
                                    }
                                })
                                tag = username
                            }
                        },
                        update = { et ->
                            et.setTextColor(textColorArgb)
                            et.setHintTextColor(hintColorArgb)
                            if (et.text.toString() != username) {
                                et.tag = username
                                et.setText(username)
                                et.setSelection(username.length)
                            }
                        },
                        modifier = Modifier.fillMaxSize().testTag("autofill_username_input")
                    )
                }

                // Native EditText for Password (100% System / IME Autofill compatible)
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp),
                    shape = RoundedCornerShape(9.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    AndroidView(
                        factory = { ctx ->
                            EditText(ctx).apply {
                                hint = "统一认证密码"
                                setText(password)
                                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                                setTextColor(textColorArgb)
                                setHintTextColor(hintColorArgb)
                                background = null
                                gravity = Gravity.CENTER_VERTICAL
                                setPadding(24, 0, 16, 0)
                                isSingleLine = true
                                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_YES
                                    setAutofillHints(View.AUTOFILL_HINT_PASSWORD)
                                }
                                addTextChangedListener(object : TextWatcher {
                                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                                    override fun afterTextChanged(s: Editable?) {
                                        val next = s?.toString() ?: ""
                                        if (next != tag) {
                                            tag = next
                                            onPasswordChange(next)
                                        }
                                    }
                                })
                                tag = password
                            }
                        },
                        update = { et ->
                            et.setTextColor(textColorArgb)
                            et.setHintTextColor(hintColorArgb)
                            if (et.text.toString() != password) {
                                et.tag = password
                                et.setText(password)
                                et.setSelection(password.length)
                            }
                        },
                        modifier = Modifier.fillMaxSize().testTag("autofill_password_input")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onRememberChange(!rememberChecked) }
                            .padding(end = 2.dp)
                            .testTag("remember_pwd_checkbox")
                    ) {
                        Checkbox(
                            checked = rememberChecked,
                            onCheckedChange = null,
                            colors = CheckboxDefaults.colors(checkedColor = primary),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.Default.Lock, contentDescription = null, tint = ProGreen, modifier = Modifier.size(12.dp))
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "记住密码",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .clickable { onAutoLoginToggle(!autoLoginEnabled) }
                            .testTag("webview_auto_login_chip"),
                        color = if (autoLoginEnabled) ProGreen.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(7.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = null,
                                tint = if (autoLoginEnabled) ProGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = if (autoLoginEnabled) "启动自登:开" else "启动自登",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (autoLoginEnabled) ProGreen else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onFillWebForm(false) }
                            .testTag("fill_web_only_btn"),
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "仅填入",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = primary,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                        )
                    }

                    Button(
                        onClick = { onFillWebForm(true) },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = primary),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 11.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp).testTag("fill_and_login_btn")
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("填入并登录", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
