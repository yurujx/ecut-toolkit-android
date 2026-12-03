package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.data.local.TranscriptPdfState
import com.example.ui.theme.ProRed
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Full-screen native PDF previewer for Zhengfang Official Transcript (N558020 A4 / A3),
 * powered by Android's built-in [PdfRenderer], [FileProvider] share/save, and [PrintManager].
 */
@Composable
fun PdfPreviewOverlay(
    state: TranscriptPdfState,
    onRetry: (isA3: Boolean) -> Unit,
    onOpenWebFallback: () -> Unit,
    onDismiss: () -> Unit
) {
    if (state is TranscriptPdfState.Idle) return

    val context = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    var lastRequestedA3 by remember { mutableStateOf(false) }

    LaunchedEffect(state) {
        if (state is TranscriptPdfState.Ready) {
            lastRequestedA3 = state.isA3
        } else if (state is TranscriptPdfState.Loading) {
            lastRequestedA3 = state.formatLabel.contains("A3")
        }
    }

    BackHandler(enabled = true) {
        onDismiss()
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("pdf_preview_overlay"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            // Top Bar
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
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("pdf_preview_close_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (state) {
                                    is TranscriptPdfState.Ready -> state.fileName
                                    is TranscriptPdfState.Loading -> "正在生成 ${state.formatLabel}"
                                    else -> "官方成绩单 PDF"
                                },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "正方教务成绩总表 (N558020)",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (state is TranscriptPdfState.Ready) {
                            IconButton(
                                onClick = { printPdfFile(context, File(state.filePath), state.fileName, state.isA3) },
                                modifier = Modifier.testTag("pdf_print_btn")
                            ) {
                                Icon(Icons.Default.Print, contentDescription = "系统打印", tint = primary)
                            }
                            IconButton(
                                onClick = { sharePdfFile(context, File(state.filePath)) },
                                modifier = Modifier.testTag("pdf_share_btn")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "保存或分享 PDF", tint = primary)
                            }
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                }
            }

            // Body
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                when (state) {
                    is TranscriptPdfState.Loading -> {
                        Column(
                            modifier = Modifier.padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(color = primary)
                            Text(
                                text = "正在从教务报表服务生成 ${state.formatLabel}…",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "使用当前已登录的教务会话拉取 PDF，请稍候",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            OutlinedButton(
                                onClick = onOpenWebFallback,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("改用网页原页查看", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    is TranscriptPdfState.Error -> {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = ProRed,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = "无法直接生成 PDF",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = state.message,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                lineHeight = 19.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = onOpenWebFallback,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("打开网页原页", fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { onRetry(lastRequestedA3) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = primary)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("重试", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    is TranscriptPdfState.Ready -> {
                        NativePdfPageList(
                            filePath = state.filePath,
                            onShare = { sharePdfFile(context, File(state.filePath)) },
                            onPrint = { printPdfFile(context, File(state.filePath), state.fileName, state.isA3) }
                        )
                    }

                    TranscriptPdfState.Idle -> Unit
                }
            }
        }
    }
}

@Composable
private fun NativePdfPageList(
    filePath: String,
    onShare: () -> Unit,
    onPrint: () -> Unit
) {
    var pages by remember(filePath) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var renderError by remember(filePath) { mutableStateOf<String?>(null) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    val primary = MaterialTheme.colorScheme.primary

    LaunchedEffect(filePath) {
        val result = withContext(Dispatchers.IO) {
            try {
                val file = File(filePath)
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val rendered = mutableListOf<Bitmap>()
                pfd.use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        val count = renderer.pageCount.coerceAtMost(20)
                        for (i in 0 until count) {
                            renderer.openPage(i).use { page ->
                                val scale = 2.0f
                                val w = (page.width * scale).toInt().coerceIn(400, 2400)
                                val h = (page.height * scale).toInt().coerceIn(400, 3400)
                                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                Canvas(bmp).drawColor(AndroidColor.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                rendered.add(bmp)
                            }
                        }
                    }
                }
                rendered to null
            } catch (e: Exception) {
                emptyList<Bitmap>() to (e.message ?: "PDF 渲染失败")
            }
        }
        pages = result.first
        renderError = result.second
    }

    DisposableEffect(filePath) {
        onDispose {
            pages.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    if (renderError != null) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("PDF 预览异常：$renderError", color = ProRed, fontSize = 13.5.sp)
            Button(onClick = onShare, shape = RoundedCornerShape(10.dp)) {
                Text("调用外部应用打开 PDF")
            }
        }
    } else if (pages.isEmpty()) {
        CircularProgressIndicator(color = primary)
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, zoom, _ ->
                            zoomScale = (zoomScale * zoom).coerceIn(1f, 2.5f)
                        }
                    },
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(pages) { idx, bmp ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer(
                                scaleX = zoomScale,
                                scaleY = zoomScale
                            ),
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White,
                        shadowElevation = 2.dp
                    ) {
                        Column {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "成绩单第 ${idx + 1} 页",
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f))
                            )
                            Text(
                                text = "第 ${idx + 1} / ${pages.size} 页",
                                fontSize = 11.sp,
                                color = Color.Gray,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFFF6F7F9))
                                    .padding(vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onPrint,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("系统打印", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onShare,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = primary)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("保存 / 分享 PDF", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun sharePdfFile(context: Context, file: File) {
    try {
        if (!file.exists()) {
            Toast.makeText(context, "成绩单文件不存在，请重新生成", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "分享或保存官方成绩单 PDF"))
    } catch (e: Exception) {
        Toast.makeText(context, "分享失败: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

private fun printPdfFile(context: Context, file: File, jobName: String, isA3: Boolean) {
    try {
        if (!file.exists()) {
            Toast.makeText(context, "成绩单文件不存在，请重新生成", Toast.LENGTH_SHORT).show()
            return
        }
        val hostContext: Context = context.findActivity() ?: context
        val printManager = hostContext.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        if (printManager == null) {
            Toast.makeText(context, "当前设备不支持系统打印服务，请改用分享保存", Toast.LENGTH_SHORT).show()
            return
        }
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(jobName)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(file).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        val attrs = PrintAttributes.Builder()
            .setMediaSize(if (isA3) PrintAttributes.MediaSize.ISO_A3 else PrintAttributes.MediaSize.ISO_A4)
            .build()
        printManager.print(jobName, adapter, attrs)
    } catch (e: Exception) {
        Toast.makeText(context, "调用系统打印失败: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

private val ECUT_TRANSCRIPT_FORMATS = listOf(
    "中文成绩单",
    "毕业成绩单（中文）",
    "中文成绩单(归档)",
    "毕业成绩单（中文归档）",
    "英文成绩表(新)",
    "英文成绩表(归档新)",
    "英文成绩单",
    "英文成绩单(归档)"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OfficialTranscriptFormatDialog(
    onDismiss: () -> Unit,
    onConfirm: (isA3: Boolean, formatLabel: String) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    var isA3 by remember { mutableStateOf(false) }
    var selectedFormat by remember { mutableStateOf(ECUT_TRANSCRIPT_FORMATS.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("获取官方成绩单 PDF", fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "自动从正方教务「学生成绩总表打印」选择版式并生成官方 PDF，支持预览、系统打印与分享。",
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("纸张规格", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(false to "A4 标准", true to "A3 宽幅").forEach { (a3Flag, label) ->
                            val active = isA3 == a3Flag
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { isA3 = a3Flag },
                                shape = RoundedCornerShape(9.dp),
                                color = if (active) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = if (active) BorderStroke(1.dp, primary) else null
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("成绩单版式", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ECUT_TRANSCRIPT_FORMATS.forEach { fmt ->
                            val active = selectedFormat == fmt
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { selectedFormat = fmt },
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            ) {
                                Text(
                                    text = fmt,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(isA3, selectedFormat) },
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.testTag("confirm_transcript_pdf_btn")
            ) {
                Text("生成并预览", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
