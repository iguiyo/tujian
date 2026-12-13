package com.iguiyo.tujian.ui.profile

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.iguiyo.tujian.ui.components.AppCard
import com.iguiyo.tujian.ui.components.ConfirmDialog
import com.iguiyo.tujian.ui.components.EmptyState
import com.iguiyo.tujian.ui.components.toast
import com.iguiyo.tujian.util.DateUtils
import com.iguiyo.tujian.util.ExportDirProvider
import com.iguiyo.tujian.util.FileUtils
import com.iguiyo.tujian.util.WordExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportFilesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var files by remember { mutableStateOf<List<File>>(emptyList()) }
    var refresh by remember { mutableIntStateOf(0) }
    var deleteTarget by remember { mutableStateOf<File?>(null) }
    var previewTarget by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(refresh) {
        files = withContext(Dispatchers.IO) {
            ExportDirProvider.get(context).listFiles()
                ?.filter { it.isFile }
                ?.sortedByDescending { it.lastModified() }
                ?: emptyList()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("导出文件") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { padding ->
        if (files.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyState("还没有导出文件\n导出 Word / PDF 或图表图片后会出现在这里")
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column {
                    Text(
                        "共 ${files.size} 个文件 · ${FileUtils.formatSize(files.sumOf { it.length() })}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Text(
                        "点击卡片可直接预览 Word / PDF / 图表图片",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
            items(files, key = { it.absolutePath }) { file ->
                ExportFileCard(
                    file = file,
                    onPreview = { previewTarget = file },
                    onDelete = { deleteTarget = file }
                )
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    previewTarget?.let { file ->
        ExportPreviewDialog(
            file = file,
            onOpenExternal = { openExportFile(context, file) },
            onClose = { previewTarget = null }
        )
    }

    deleteTarget?.let { file ->
        ConfirmDialog(
            title = "删除导出文件",
            message = "确定删除「${file.name}」吗？",
            confirmText = "删除",
            onConfirm = {
                scope.launch {
                    withContext(Dispatchers.IO) { runCatching { file.delete() } }
                    refresh++
                    context.toast("已删除")
                }
            },
            onDismiss = { deleteTarget = null }
        )
    }
}

@Composable
private fun ExportFileCard(file: File, onPreview: () -> Unit, onDelete: () -> Unit) {
    val ext = file.extension.lowercase()
    AppCard(onClick = onPreview, contentPadding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                when (ext) {
                    "pdf" -> "📕"
                    "png", "jpg", "jpeg", "webp" -> "🖼️"
                    "docx", "doc" -> "📄"
                    else -> "📎"
                },
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.size(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    file.name,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    FileUtils.formatSize(file.length()) + " · " +
                            DateUtils.formatDateTime(file.lastModified()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "删除",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

/** 全屏预览：图片直接铺满，PDF 用系统 PdfRenderer 渲染，Word 抽取正文纯文本 */
@Composable
private fun ExportPreviewDialog(file: File, onOpenExternal: () -> Unit, onClose: () -> Unit) {
    val ext = file.extension.lowercase()
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        file.name,
                        modifier = Modifier.weight(1f),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    TextButton(onClick = onOpenExternal) { Text("外部打开") }
                    TextButton(onClick = onClose) { Text("关闭") }
                }
                when (ext) {
                    "png", "jpg", "jpeg", "webp" -> ImagePreview(file)
                    "pdf" -> PdfPreview(file)
                    "docx", "doc" -> DocxPreview(file)
                    else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "该格式暂不支持预览\n可点右上角「外部打开」",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImagePreview(file: File) {
    var bitmap by remember(file) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(file) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 2000 || bounds.outHeight / sample > 2000) {
                    sample *= 2
                }
                BitmapFactory.decodeFile(
                    file.absolutePath,
                    BitmapFactory.Options().apply { inSampleSize = sample }
                )
            }.getOrNull()
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        val bmp = bitmap
        if (bmp == null) {
            Text("正在加载…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Image(bmp.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun PdfPreview(file: File) {
    var pageIndex by remember(file) { mutableIntStateOf(0) }
    var pageCount by remember(file) { mutableIntStateOf(0) }
    var bitmap by remember(file) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(file, pageIndex) {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val count = renderer.pageCount
                        val index = pageIndex.coerceIn(0, count - 1)
                        val page = renderer.openPage(index)
                        val bmp = Bitmap.createBitmap(
                            page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888
                        )
                        bmp.eraseColor(android.graphics.Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        page.close()
                        count to bmp
                    }
                }
            }.getOrNull()
        }
        if (result != null) {
            pageCount = result.first
            bitmap = result.second
        }
    }

    Column(Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            val bmp = bitmap
            if (bmp == null) {
                Text("正在渲染…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Image(bmp.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxWidth())
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(enabled = pageIndex > 0, onClick = { pageIndex-- }) { Text("上一页") }
            Text(
                "${pageIndex + 1} / ${pageCount.coerceAtLeast(1)}",
                style = MaterialTheme.typography.labelMedium
            )
            TextButton(
                enabled = pageCount > 0 && pageIndex < pageCount - 1,
                onClick = { pageIndex++ }
            ) { Text("下一页") }
        }
    }
}

@Composable
private fun DocxPreview(file: File) {
    var text by remember(file) { mutableStateOf("正在解析…") }
    LaunchedEffect(file) {
        text = withContext(Dispatchers.IO) { WordExporter.extractText(file) }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

private fun openExportFile(context: Context, file: File) {
    val mime = when (file.extension.lowercase()) {
        "pdf" -> "application/pdf"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "html", "htm" -> "text/html"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "doc" -> "application/msword"
        else -> "*/*"
    }
    val authority = "${context.packageName}.fileprovider"
    try {
        // 文件可能落在公共 Documents（不在 FileProvider 映射里），失败时复制到缓存再打开
        val uri = runCatching { FileProvider.getUriForFile(context, authority, file) }
            .getOrElse {
                val copy = File(context.cacheDir, file.name)
                file.copyTo(copy, overwrite = true)
                FileProvider.getUriForFile(context, authority, copy)
            }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            // 部分接收方只认 ClipData 里的 URI 授权
            clipData = android.content.ClipData.newRawUri(file.name, uri)
        }
        context.startActivity(intent)
    } catch (e: android.content.ActivityNotFoundException) {
        context.toast("没有找到能打开该文件的应用")
    } catch (e: Exception) {
        context.toast("无法打开：${e.message ?: "未知错误"}")
    }
}
