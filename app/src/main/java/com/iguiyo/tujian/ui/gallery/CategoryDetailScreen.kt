package com.iguiyo.tujian.ui.gallery

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.iguiyo.tujian.ui.components.ChartPoint
import com.iguiyo.tujian.ui.components.ColorTag
import com.iguiyo.tujian.ui.components.ConfirmDialog
import com.iguiyo.tujian.ui.components.EmptyState
import com.iguiyo.tujian.ui.components.LocalImage
import com.iguiyo.tujian.ui.components.MiniLineChart
import com.iguiyo.tujian.ui.components.SectionCard
import com.iguiyo.tujian.util.DateUtils
import com.iguiyo.tujian.util.FileUtils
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
    var stats by remember { mutableStateOf<List<DailyStat>>(emptyList()) }
    var refreshKey by remember { mutableIntStateOf(0) }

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
                        Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { navController.navigate(Routes.galleryFields(categoryId)) }) {
                        Icon(Icons.Filled.Settings, contentDescription = "字段配置")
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
                    onDelete = { deleteTarget = it }
                )
            } else {
                StatPanel(
                    records = records,
                    fields = fields,
                    stats = stats,
                    rangeDays = rangeDays,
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
}

@Composable
private fun RecordList(
    records: List<CategoryRecord>,
    fields: List<TemplateField>,
    onEdit: (CategoryRecord) -> Unit,
    onDelete: (CategoryRecord) -> Unit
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
                RecordCard(record, fields, onEdit, onDelete)
            }
        }
    }
}

@Composable
private fun RecordCard(
    record: CategoryRecord,
    fields: List<TemplateField>,
    onEdit: (CategoryRecord) -> Unit,
    onDelete: (CategoryRecord) -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().clickable { onEdit(record) }
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    DateUtils.format(record.recordDate, "MM-dd"),
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    DateUtils.formatTime(record.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                Text("该栏目还没有配置字段", color = MaterialTheme.colorScheme.onSurfaceVariant)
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

                // 图片：3列网格
                if (images.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    MediaThumbnailGrid(
                        paths = images,
                        context = context,
                        onClickFile = { f -> openMedia(context, f, "image/*") }
                    )
                }

                // 视频：3列网格 + 播放图标
                if (videos.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    MediaThumbnailGrid(
                        paths = videos,
                        context = context,
                        isVideo = true,
                        onClickFile = { f -> openMedia(context, f, "video/*") }
                    )
                }

                // 音频：列表行
                if (audios.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    audios.forEach { path ->
                        val file = FileUtils.resolve(context, path)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openMedia(context, file, "audio/*") }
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    onRangeChange: (Int) -> Unit
) {
    val statMap = stats.associateBy { it.date }
    val to = DateUtils.startOfToday()
    val points = (rangeDays - 1 downTo 0).map { offset ->
        val date = DateUtils.addDays(to, -offset.toLong())
        val stat = statMap[date]
        val dayRecords = records.filter { DateUtils.startOfDay(it.recordDate) == date }
        val details = if (dayRecords.isEmpty()) {
            "当日无记录"
        } else {
            buildString {
                append("汇总：${formatNumber(stat?.total ?: 0.0)}\n")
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
            value = (stat?.total ?: 0.0).toFloat(),
            title = DateUtils.formatDate(date),
            detail = details
        )
    }

    val total = stats.sumOf { it.total }
    val dayCount = if (rangeDays == 0) 1 else rangeDays

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(7, 30, 90).forEach { days ->
                    FilterChip(
                        selected = rangeDays == days,
                        onClick = { onRangeChange(days) },
                        label = { Text("近 $days 天") }
                    )
                }
            }
        }
        item {
            SectionCard(title = "趋势") {
                MiniLineChart(points = points, height = 210.dp)
            }
        }
        item {
            SectionCard(title = "汇总") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatItem("总计", formatNumber(total))
                    StatItem("日均", formatNumber(total / dayCount))
                    StatItem("记录数", records.size.toString())
                }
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
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onClickFile(file) }
                    ) {
                        LocalImage(
                            relativePath = path,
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
