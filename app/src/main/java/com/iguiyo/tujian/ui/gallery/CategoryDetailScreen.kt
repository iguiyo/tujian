package com.iguiyo.tujian.ui.gallery

import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.data.db.entity.CategoryRecord
import com.iguiyo.tujian.data.db.entity.TemplateField
import com.iguiyo.tujian.data.model.FieldType
import com.iguiyo.tujian.data.repo.DailyStat
import com.iguiyo.tujian.ui.Routes
import com.iguiyo.tujian.ui.navigateToTab
import com.iguiyo.tujian.ui.components.ChartPoint
import com.iguiyo.tujian.ui.components.ColorTag
import com.iguiyo.tujian.ui.components.ConfirmDialog
import com.iguiyo.tujian.ui.components.EmptyState
import com.iguiyo.tujian.ui.components.LocalImage
import com.iguiyo.tujian.ui.components.MiniLineChart
import com.iguiyo.tujian.ui.components.AppCard
import com.iguiyo.tujian.ui.components.AppStatRow
import com.iguiyo.tujian.ui.components.PillChip
import com.iguiyo.tujian.ui.components.SectionCard
import com.iguiyo.tujian.ui.components.VideoAudioHint
import com.iguiyo.tujian.ui.components.bindVideo
import com.iguiyo.tujian.ui.theme.ThemedCard
import com.iguiyo.tujian.ui.theme.styleTokens
import com.iguiyo.tujian.ui.components.toast
import com.iguiyo.tujian.util.DateUtils
import com.iguiyo.tujian.util.FileUtils
import com.iguiyo.tujian.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryDetailScreen(
    navController: NavHostController,
    categoryId: Long,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val category by AppGraph.galleryRepository.category(categoryId)
        .collectAsStateWithLifecycle(initialValue = null)
    val fields by AppGraph.galleryRepository.fields(categoryId)
        .collectAsStateWithLifecycle(emptyList())
    val records by AppGraph.galleryRepository.records(categoryId)
        .collectAsStateWithLifecycle(emptyList())

    var tab by remember { mutableIntStateOf(0) }
    var deleteTarget by remember { mutableStateOf<CategoryRecord?>(null) }
    var rangeDays by remember { mutableIntStateOf(30) }
    var menuOpen by remember { mutableStateOf(false) }
    var stats by remember { mutableStateOf<List<DailyStat>>(emptyList()) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var videoPreview by remember { mutableStateOf<java.io.File?>(null) }
    var audioPreview by remember { mutableStateOf<java.io.File?>(null) }
    var imagePreview by remember { mutableStateOf<java.io.File?>(null) }

    LaunchedEffect(categoryId, rangeDays, refreshKey, records.size) {
        val to = DateUtils.startOfToday()
        val from = DateUtils.addDays(to, -(rangeDays - 1).toLong())
        stats = withContext(Dispatchers.IO) {
            AppGraph.galleryRepository.dailyStats(categoryId, from, to)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(category?.name ?: "栏目") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { navController.navigateToTab(Routes.SELF) }) {
                        Icon(Icons.Filled.Person, contentDescription = "在 self 查看收集统计")
                    }
                    IconButton(onClick = { navController.navigate(Routes.galleryFields(categoryId)) }) {
                        Icon(Icons.Filled.Settings, contentDescription = "字段配置")
                    }
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "更多")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("让 AI 分析") },
                            onClick = {
                                menuOpen = false
                                scope.launch {
                                    val sid = withContext(Dispatchers.IO) {
                                        createGalleryAnalysisSession(category?.name ?: "该栏目", fields, records)
                                    }
                                    navController.navigate(Routes.aiChat(sid))
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("导出 Word") },
                            onClick = {
                                menuOpen = false
                                runCatching {
                                    val f = com.iguiyo.tujian.util.WordExporter.exportGallery(
                                        context, category?.name ?: "图鉴", fields, records
                                    )
                                    val sizeKB = (f.length() / 1024).coerceAtLeast(1)
                                    context.toast("✅ Word 已导出\n📁 ${f.absolutePath}\n📦 ${sizeKB} KB")
                                }.onFailure { context.toast("导出失败：${it.message}") }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("导出 PDF") },
                            onClick = {
                                menuOpen = false
                                runCatching {
                                    val f = com.iguiyo.tujian.util.PdfExporter.exportGallery(
                                        context, category?.name ?: "图鉴", fields, records
                                    )
                                    val sizeKB = (f.length() / 1024).coerceAtLeast(1)
                                    context.toast("✅ PDF 已导出\n📁 ${f.absolutePath}\n📦 ${sizeKB} KB")
                                }.onFailure { context.toast("导出失败：${it.message}") }
                            }
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { navController.navigate(Routes.recordEdit(categoryId, 0)) },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("记一笔") }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("记录") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("统计") })
            }
            if (tab == 0) {
                RecordList(
                    records = records,
                    fields = fields,
                    onEdit = { navController.navigate(Routes.recordEdit(categoryId, it.id)) },
                    onDelete = { deleteTarget = it },
                    onVideoClick = { videoPreview = it },
                    onAudioClick = { audioPreview = it },
                    onImageClick = { imagePreview = it }
                )
            } else {
                StatPanel(
                    records = records,
                    fields = fields,
                    stats = stats,
                    rangeDays = rangeDays,
                    chartName = category?.name ?: "图鉴",
                    onRangeChange = { rangeDays = it; refreshKey++ }
                )
            }
        }
    }

    deleteTarget?.let { record ->
        ConfirmDialog(
            title = "删除记录",
            message = "确定删除 ${DateUtils.formatDate(record.recordDate)} 的这条记录吗？相关媒体文件会一并删除。",
            confirmText = "删除",
            onConfirm = {
                scope.launch {
                    AppGraph.galleryRepository.deleteRecord(record)
                    refreshKey++
                }
            },
            onDismiss = { deleteTarget = null }
        )
    }

    // ===== 全屏图片预览 =====
    imagePreview?.let { imageFile ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent()
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    android.widget.ImageView(ctx).apply {
                        scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                        runCatching { setImageURI(Uri.fromFile(imageFile)) }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            // 关闭按钮
            IconButton(
                onClick = { imagePreview = null },
                modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "关闭", tint = Color.White)
            }
        }
    }

    // ===== 全屏视频播放器 =====
    videoPreview?.let { videoFile ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent()
                    }
                }
        ) {
            VideoPlayerFullscreen(
                videoFile = videoFile,
                context = context,
                onClose = { videoPreview = null }
            )
            IconButton(
                onClick = { videoPreview = null },
                modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "关闭", tint = Color.White)
            }
        }
    }

    // 内嵌音频播放器
    audioPreview?.let { audioFile ->
        AlertDialog(
            onDismissRequest = { audioPreview = null },
            title = { Text(audioFile.name) },
            text = {
                AudioPlayerDialogBody(
                    audioFile = audioFile,
                    context = context
                )
            },
            confirmButton = { TextButton(onClick = { audioPreview = null }) { Text("关闭") } }
        )
    }
}

@Composable
private fun RecordList(
    records: List<CategoryRecord>,
    fields: List<TemplateField>,
    onEdit: (CategoryRecord) -> Unit,
    onDelete: (CategoryRecord) -> Unit,
    onVideoClick: (java.io.File) -> Unit = {},
    onAudioClick: (java.io.File) -> Unit = {},
    onImageClick: (java.io.File) -> Unit = {}
) {
    if (records.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState("还没有记录\n点击右下角「记一笔」开始")
        }
        return
    }
    val grouped = records.groupBy { DateUtils.startOfDay(it.recordDate) }
        .toSortedMap(compareByDescending { it })

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        grouped.forEach { (date, dayRecords) ->
            item(key = "header_$date") {
                Text(
                    DateUtils.formatDate(date) + " · " + DateUtils.weekdayName(date),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                )
            }
            items(dayRecords, key = { it.id }) { record ->
                RecordCard(record, fields, onEdit, onDelete, onVideoClick, onAudioClick, onImageClick)
            }
        }
    }
}

@Composable
private fun RecordCard(
    record: CategoryRecord,
    fields: List<TemplateField>,
    onEdit: (CategoryRecord) -> Unit,
    onDelete: (CategoryRecord) -> Unit,
    onVideoClick: (java.io.File) -> Unit = {},
    onAudioClick: (java.io.File) -> Unit = {},
    onImageClick: (java.io.File) -> Unit = {}
) {
    val tokens = styleTokens()
    ThemedCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = { onEdit(record) },
        contentPadding = PaddingValues(0.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    DateUtils.format(record.recordDate, "MM-dd"),
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.title
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    DateUtils.formatTime(record.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.body
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { onDelete(record) }) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "删除",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
            val context = androidx.compose.ui.platform.LocalContext.current
            if (fields.isEmpty()) {
                Text("该栏目还没有配置字段", color = tokens.body)
            } else {
                // 先聚合所有媒体
                val images = mutableListOf<String>()
                val videos = mutableListOf<String>()
                val audios = mutableListOf<String>()

                fields.forEach { field ->
                    val value = record.values.of(field.id) ?: return@forEach
                    when (field.fieldType) {
                        FieldType.IMAGE -> images.addAll(value.mediaPaths)
                        FieldType.VIDEO -> videos.addAll(value.mediaPaths)
                        FieldType.AUDIO -> audios.addAll(value.mediaPaths)
                        FieldType.QUALITY -> {
                            if (value.qualityLabel != null) {
                                ColorTag(
                                    text = value.qualityLabel,
                                    color = value.qualityColor ?: 0xFF2F5D50
                                )
                                Spacer(Modifier.height(4.dp))
                            }
                        }
                        else -> {
                            val line = fieldSummary(field, value)
                            if (line != null) {
                                Text(
                                    "${field.name}：$line",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(vertical = 1.dp)
                                )
                            }
                        }
                    }
                }

                // 图片：全屏预览
                if (images.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    MediaThumbnailGrid(
                        paths = images,
                        context = context,
                        onClickFile = { f -> onImageClick(f) }
                    )
                }

                // 视频：内嵌播放器 Dialog
                if (videos.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    MediaThumbnailGrid(
                        paths = videos,
                        context = context,
                        isVideo = true,
                        onClickFile = { f -> onVideoClick(f) }
                    )
                }

                // 音频：内嵌播放器
                if (audios.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    audios.forEach { path ->
                        val file = FileUtils.resolve(context, path)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAudioClick(file) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = "播放",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(
                                file.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            if (record.note.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    record.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.body,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun fieldSummary(field: TemplateField, value: com.iguiyo.tujian.data.model.FieldValue): String? {
    return when (field.fieldType) {
        FieldType.TEXT -> value.text?.takeIf { it.isNotBlank() }
        FieldType.NUMBER -> {
            val n = value.number ?: return null
            val text = if (n == n.toLong().toDouble()) n.toLong().toString()
            else String.format(Locale.getDefault(), "%.2f", n)
            "$text ${field.unit ?: ""}".trim()
        }
        FieldType.IMAGE -> if (value.mediaPaths.isNotEmpty()) "${value.mediaPaths.size} 张图片" else null
        FieldType.AUDIO -> if (value.mediaPaths.isNotEmpty()) "${value.mediaPaths.size} 段音频" else null
        FieldType.VIDEO -> if (value.mediaPaths.isNotEmpty()) "${value.mediaPaths.size} 段视频" else null
        FieldType.QUALITY -> value.qualityLabel
    }
}

@Composable
private fun StatPanel(
    records: List<CategoryRecord>,
    fields: List<TemplateField>,
    stats: List<DailyStat>,
    rangeDays: Int,
    chartName: String,
    onRangeChange: (Int) -> Unit
) {
    val statMap = stats.associateBy { it.date }
    val to = DateUtils.startOfToday()
    // 折线反映「记录频次」：每天记了几条。数值汇总只放在浮层里，不再参与折线
    val hasNumeric = fields.any { it.fieldType == FieldType.NUMBER }
    val points = (rangeDays - 1 downTo 0).map { offset ->
        val date = DateUtils.addDays(to, -offset.toLong())
        val stat = statMap[date]
        val dayRecords = records.filter { DateUtils.startOfDay(it.recordDate) == date }
        val details = if (dayRecords.isEmpty()) {
            "当日无记录"
        } else {
            buildString {
                if (hasNumeric) append("汇总：${formatNumber(stat?.total ?: 0.0)}\n")
                append("记录：${dayRecords.size} 条\n")
                dayRecords.forEachIndexed { index, record ->
                    append("\n${index + 1}. ")
                    val parts = fields.mapNotNull { field ->
                        record.values.of(field.id)?.let { fieldSummary(field, it) }
                    }
                    append(parts.joinToString("｜").ifBlank { "无内容" })
                    if (record.note.isNotBlank()) append("（${record.note}）")
                }
            }
        }
        ChartPoint(
            date = date,
            value = dayRecords.size.toFloat(),
            title = DateUtils.formatDate(date),
            detail = details
        )
    }

    val total = stats.sumOf { it.total }
    val dayCount = if (rangeDays == 0) 1 else rangeDays
    val from = DateUtils.addDays(to, -(rangeDays - 1).toLong())
    val rangeRecordCount = records.count { DateUtils.startOfDay(it.recordDate) >= from }
    val totalText = if (hasNumeric) formatNumber(total) else rangeRecordCount.toString()
    val dailyText = if (hasNumeric) formatNumber(total / dayCount) else formatNumber(rangeRecordCount.toDouble() / dayCount)

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(7, 30, 90).forEach { days ->
                    PillChip(
                        text = "近 $days 天",
                        selected = rangeDays == days,
                        onClick = { onRangeChange(days) }
                    )
                }
            }
        }
        item {
            SectionCard(title = "趋势 · 每日记录数") {
                MiniLineChart(
                    points = points,
                    height = 210.dp,
                    exportName = "图鉴_${chartName}_近${rangeDays}天"
                )
            }
        }
        item {
            AppCard {
                Text("汇总", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                AppStatRow(
                    listOf(
                        "总计" to totalText,
                        "日均" to dailyText,
                        "记录数" to records.size.toString()
                    )
                )
            }
        }
        item { Spacer(Modifier.height(60.dp)) }
    }
}

@Composable
private fun StatItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun formatNumber(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString()
    else String.format(Locale.getDefault(), "%.1f", value)

/** 3 列媒体缩略图（纯 Column+Row，避免 Lazy 嵌套） */
@Composable
private fun MediaThumbnailGrid(
    paths: List<String>,
    context: android.content.Context,
    isVideo: Boolean = false,
    onClickFile: (File) -> Unit = {}
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        paths.chunked(3).forEach { rowPaths ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                rowPaths.forEach { path ->
                    val file = FileUtils.resolve(context, path)
                    // 视频：用封面图路径（同目录 xxx.jpg）给 LocalImage
                    val displayPath = remember(path) {
                        if (!isVideo) path else {
                            val thumbRel = path.substringBeforeLast('.') + ".jpg"
                            val thumbFile = FileUtils.resolve(context, thumbRel)
                            if (thumbFile.exists()) thumbRel else path // 兜底传原 video path
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onClickFile(file) }
                    ) {
                        LocalImage(
                            relativePath = displayPath,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (isVideo) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color(0x80000000)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
                // 如果这行不足 3 个，加占位 Box 填充 weight 避免变形
                repeat(3 - rowPaths.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** 用系统默认应用打开媒体文件（图片/视频/音频） */
private fun openMedia(context: android.content.Context, file: File, mimeType: String) {
    if (!file.exists()) return
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

/**
 * 创建图鉴 AI 分析会话：把栏目记录整理成结构化、通用模型可识别的纯文本 prompt。
 *
 * 之前的格式是 `日期 · 文本 · 品质 · N 个文件` 一行：字段名、字段值和附件文件名都被
 * 丢弃，很多模型读不出有效信息（例如只剩「2026-12-10 · 1 个文件」）。这里改为每条记录
 * 一个带标签的文本块，逐字段列出，保证任意文本模型都能理解。
 */
private suspend fun createGalleryAnalysisSession(
    categoryName: String,
    fields: List<TemplateField>,
    records: List<CategoryRecord>
): Long {
    val fieldNameById = fields.associate { it.id to it.name }
    val fieldById = fields.associateBy { it.id }
    val sorted = records.sortedBy { it.recordDate }

    // 随消息附上最近 3 张图片，视觉模型可直接看图；视频无法送进视觉模型，只在文本里列文件名
    val imageDataUrls = sorted.asReversed().asSequence()
        .flatMap { rec ->
            rec.values.list
                .filter { fieldById[it.fieldId]?.fieldType == FieldType.IMAGE }
                .flatMap { it.mediaPaths }
        }
        .distinct()
        .take(3)
        .mapNotNull { path ->
            ImageUtils.fileToDataUrl(FileUtils.resolve(AppGraph.appContext, path))
        }
        .toList()
    val recordsText = if (sorted.isEmpty()) {
        "（暂无记录）"
    } else {
        sorted.mapIndexed { idx, rec ->
            buildString {
                appendLine("【记录 ${idx + 1}】")
                appendLine("日期：${DateUtils.format(rec.recordDate)}")
                val values = rec.values.list
                if (values.isEmpty()) {
                    appendLine("内容：（无字段内容）")
                } else {
                    values.forEach { v ->
                        val name = fieldNameById[v.fieldId] ?: "字段"
                        v.text?.takeIf { it.isNotBlank() }?.let { appendLine("$name：$it") }
                        v.number?.let { n ->
                            val field = fields.firstOrNull { it.id == v.fieldId }
                            val unit = field?.unit?.takeIf { it.isNotBlank() }?.let { " $it" } ?: ""
                            appendLine("$name：$n$unit")
                        }
                        v.qualityLabel?.takeIf { it.isNotBlank() }?.let { appendLine("$name：$it") }
                        if (v.mediaPaths.isNotEmpty()) {
                            val names = v.mediaPaths.joinToString("、") { File(it).name }
                            appendLine("附件（${v.mediaPaths.size} 个）：$names")
                        }
                    }
                }
                if (rec.note.isNotBlank()) appendLine("备注：${rec.note}")
            }.trimEnd()
        }.joinToString("\n\n")
    }
    val prompt = buildString {
        appendLine("你好，请帮我分析一下我在「$categoryName」图鉴栏目里的记录。")
        if (imageDataUrls.isEmpty()) {
            appendLine("共 ${sorted.size} 条记录，已整理为结构化文本如下（附件仅列出文件名，无法直接查看图片内容，请基于文字与日期分析）：")
        } else {
            appendLine("共 ${sorted.size} 条记录，已整理为结构化文本如下，并随消息附上 ${imageDataUrls.size} 张图片，请结合图片内容一起分析：")
        }
        appendLine("")
        appendLine(recordsText)
        if (imageDataUrls.isNotEmpty()) {
            appendLine("")
            appendLine("图片附件（按记录时间倒序，最多 3 张）：")
            imageDataUrls.forEach { appendLine("[IMG:$it]") }
        }
        appendLine("")
        appendLine("请从以下几个角度帮我分析：")
        appendLine("1. 整体趋势和分布（密集/稀疏/周期性）")
        appendLine("2. 内容特点和有趣发现")
        appendLine("3. 品质标签（如果有）的分布情况")
        appendLine("4. 最后给我一些鼓励或建议")
    }
    val repo = AppGraph.aiRepository
    val sid = repo.createSession(
        title = "${categoryName} · AI 分析",
        mode = com.iguiyo.tujian.data.model.AiMode.LOCAL,
        modelName = AppGraph.runtimeModelManager.loadedModel?.displayName ?: "本地模型"
    )
    repo.addMessage(sid, com.iguiyo.tujian.data.model.MessageRole.USER, prompt)
    return sid
}

/** 全屏视频播放器（VideoView + MediaController，时间轴可拖拽 seekbar） */
@Composable
private fun VideoPlayerFullscreen(
    videoFile: java.io.File,
    context: android.content.Context,
    onClose: () -> Unit
) {
    VideoAudioHint(videoFile.absolutePath, videoFile)
    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).also { vv ->
                    val controller = MediaController(ctx, false)
                    controller.setAnchorView(vv)
                    controller.setMediaPlayer(vv)
                    vv.setMediaController(controller)
                    vv.bindVideo(ctx, videoFile, autoStart = false) {
                        val lp = vv.layoutParams
                        lp.width = android.view.ViewGroup.LayoutParams.MATCH_PARENT
                        lp.height = android.view.ViewGroup.LayoutParams.MATCH_PARENT
                        vv.layoutParams = lp
                        controller.setAnchorView(vv)
                        vv.start()
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

/** Dialog 里的内嵌音频播放器（MediaPlayer + 播放/暂停 + 进度） */
@Composable
private fun AudioPlayerDialogBody(
    audioFile: java.io.File,
    context: android.content.Context
) {
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var duration by remember { mutableIntStateOf(0) }
    var position by remember { mutableIntStateOf(0) }

    // 初始化
    LaunchedEffect(audioFile) {
        val mp = MediaPlayer()
        runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                audioFile
            )
            mp.setDataSource(context, uri)
            mp.setOnPreparedListener {
                duration = it.duration
                it.start()
                isPlaying = true
            }
            mp.setOnCompletionListener {
                isPlaying = false
                it.seekTo(0)
            }
            mp.prepareAsync()
            mediaPlayer = mp
        }.onFailure { e ->
            // 兜底：直接用文件绝对路径
            runCatching {
                val mp2 = MediaPlayer()
                mp2.setDataSource(audioFile.absolutePath)
                mp2.setOnPreparedListener {
                    duration = it.duration
                    it.start()
                    isPlaying = true
                }
                mp2.setOnCompletionListener {
                    isPlaying = false
                    it.seekTo(0)
                }
                mp2.prepareAsync()
                mediaPlayer = mp2
            }
        }
    }

    // 定时器更新进度
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            mediaPlayer?.let { position = it.currentPosition }
            kotlinx.coroutines.delay(200)
        }
    }

    // 释放
    DisposableEffect(audioFile) {
        onDispose {
            runCatching { mediaPlayer?.stop() }
            runCatching { mediaPlayer?.release() }
            mediaPlayer = null
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 音频图标
        Text(
            "🎵",
            style = MaterialTheme.typography.displayMedium
        )
        Spacer(Modifier.height(4.dp))
        Text(
            audioFile.name,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp),
            maxLines = 2
        )
        Spacer(Modifier.height(12.dp))
        // 进度条
        androidx.compose.material3.Slider(
            value = if (duration > 0) position.toFloat() / duration else 0f,
            onValueChange = { frac ->
                mediaPlayer?.seekTo((frac * duration).toInt())
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            enabled = duration > 0
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(msToSec(position), style = MaterialTheme.typography.labelSmall)
            Text(msToSec(duration), style = MaterialTheme.typography.labelSmall)
        }
        Spacer(Modifier.height(8.dp))
        // 播放/暂停按钮（用文字避免图标依赖问题）
        androidx.compose.material3.Button(
            onClick = {
                mediaPlayer?.let {
                    if (isPlaying) {
                        it.pause()
                        isPlaying = false
                    } else {
                        if (it.currentPosition >= it.duration) it.seekTo(0)
                        it.start()
                        isPlaying = true
                    }
                }
            },
            modifier = Modifier.height(56.dp)
        ) {
            Text(
                if (isPlaying) "⏸ 暂停" else "▶ 播放",
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

private fun msToSec(ms: Int): String {
    val s = ms / 1000
    val m = s / 60
    val sec = s % 60
    return "%d:%02d".format(m, sec)
}
