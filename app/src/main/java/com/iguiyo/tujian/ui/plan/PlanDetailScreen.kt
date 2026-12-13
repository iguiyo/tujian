package com.iguiyo.tujian.ui.plan

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.data.db.entity.PlanCheckIn
import com.iguiyo.tujian.data.db.entity.PlanGoal
import com.iguiyo.tujian.data.model.AiMode
import com.iguiyo.tujian.data.model.CycleType
import com.iguiyo.tujian.data.model.MessageRole
import com.iguiyo.tujian.data.model.TrackType
import com.iguiyo.tujian.data.repo.PlanStats
import com.iguiyo.tujian.ui.components.ChartPoint
import com.iguiyo.tujian.ui.components.ConfirmDialog
import com.iguiyo.tujian.ui.components.EmptyState
import com.iguiyo.tujian.ui.components.LocalImage
import com.iguiyo.tujian.ui.components.MiniLineChart
import com.iguiyo.tujian.ui.components.SectionCard
import com.iguiyo.tujian.ui.components.VideoAudioHint
import com.iguiyo.tujian.ui.components.bindVideo
import com.iguiyo.tujian.ui.theme.ThemedCard
import com.iguiyo.tujian.ui.theme.styleTokens
import com.iguiyo.tujian.ui.components.toast
import com.iguiyo.tujian.ui.Routes
import com.iguiyo.tujian.util.CsvUtils
import com.iguiyo.tujian.util.DateUtils
import com.iguiyo.tujian.util.FileUtils
import com.iguiyo.tujian.util.ImageUtils
import com.iguiyo.tujian.util.PdfExporter
import com.iguiyo.tujian.util.WordExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun PlanDetailScreen(
    navController: NavHostController,
    planId: Long,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val plan by AppGraph.planRepository.plan(planId).collectAsStateWithLifecycle(initialValue = null)
    val checkIns by AppGraph.planRepository.checkIns(planId).collectAsStateWithLifecycle(emptyList())

    var rangeDays by remember { mutableIntStateOf(30) }
    var stats by remember { mutableStateOf(PlanStats()) }
    var showCheckIn by remember { mutableStateOf(false) }
    var checkInDate by remember { mutableLongStateOf(DateUtils.startOfToday()) }
    var editingCheckIn by remember { mutableStateOf<PlanCheckIn?>(null) }
    var deleteTarget by remember { mutableStateOf<PlanCheckIn?>(null) }
    var monthCursor by remember { mutableLongStateOf(DateUtils.startOfToday()) }
    var menuOpen by remember { mutableStateOf(false) }
    var imagePreview by remember { mutableStateOf<File?>(null) }
    var videoPreview by remember { mutableStateOf<File?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deletePlanTarget by remember { mutableStateOf(false) }
    val syncReminder = rememberPlanReminderSync()

    val currentPlan = plan
    LaunchedEffect(currentPlan, rangeDays, checkIns) {
        if (currentPlan != null) {
            stats = withContext(Dispatchers.IO) {
                AppGraph.planRepository.stats(currentPlan, rangeDays)
            }
        }
    }

    if (currentPlan == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("加载中…") }
        return
    }

    val sumsByDate = remember(checkIns) {
        checkIns.groupBy { DateUtils.startOfDay(it.checkDate) }
            .mapValues { entry -> entry.value.sumOf { it.value } }
    }
    val achievedMap = sumsByDate.mapValues { it.value >= currentPlan.targetValue }
    val todayChecked = checkIns.any {
        DateUtils.startOfDay(it.checkDate) == DateUtils.startOfToday()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(currentPlan.icon + " " + currentPlan.name) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "更多")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("编辑计划") },
                                onClick = {
                                    menuOpen = false
                                    showEditor = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("补录历史日期") },
                                onClick = {
                                    menuOpen = false
                                    checkInDate = DateUtils.startOfToday()
                                    showCheckIn = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("导出 CSV") },
                                onClick = { menuOpen = false; exportCsv(context, currentPlan, checkIns) }
                            )
                            DropdownMenuItem(
                                text = { Text("导出 Word") },
                                onClick = {
                                    menuOpen = false
                                    runCatching {
                                        val file = WordExporter.export(context, currentPlan, checkIns)
                                        WordExporter.share(context, file)
                                    }.onFailure { context.toast("导出 Word 失败：${it.message}") }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("导出 PDF") },
                                onClick = {
                                    menuOpen = false
                                    scope.launch {
                                        runCatching {
                                            val file = withContext(Dispatchers.IO) {
                                                PdfExporter.export(context, currentPlan, checkIns)
                                            }
                                            PdfExporter.share(context, file)
                                        }.onFailure { context.toast("导出 PDF 失败：${it.message}") }
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("归档该计划") },
                                onClick = {
                                    menuOpen = false
                                    scope.launch {
                                        AppGraph.planRepository.setArchived(currentPlan, true)
                                        cancelPlanReminder(currentPlan.id)
                                        context.toast("已归档")
                                        onBack()
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("删除该计划", color = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    menuOpen = false
                                    deletePlanTarget = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("让 AI 分析") },
                                onClick = {
                                    menuOpen = false
                                    scope.launch {
                                        val sessionId = withContext(Dispatchers.IO) {
                                            createAnalysisSession(currentPlan, checkIns)
                                        }
                                        navController.navigate(Routes.aiChat(sessionId))
                                    }
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard(title = "概览") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        StatBlock("连续达标", "${stats.streak} 天")
                        StatBlock("达标率", "${(stats.completionRate * 100).toInt()}%")
                        StatBlock("总数值", formatValue(stats.totalValue) + currentPlan.unit)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        listOf(
                            trackTypeLabel(currentPlan.trackType),
                            cycleLabel(currentPlan),
                            "目标 ${formatValue(currentPlan.targetValue)}${currentPlan.unit}",
                            if (currentPlan.trackType != TrackType.BOOLEAN &&
                                (currentPlan.stepValue > 1.0 || currentPlan.targetValue >= 10.0)
                            ) {
                                "每次 +${formatValue(currentPlan.stepValue)}${currentPlan.unit}"
                            } else ""
                        ).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (currentPlan.note.isNotBlank()) {
                        Text(
                            currentPlan.note,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = {
                        if (currentPlan.trackType == TrackType.BOOLEAN && todayChecked) {
                            context.toast("今日已打卡")
                        } else {
                            checkInDate = DateUtils.startOfToday()
                            showCheckIn = true
                        }
                    }) {
                        Text(
                            if (currentPlan.trackType == TrackType.BOOLEAN && todayChecked) {
                                "✓ 今日已打卡"
                            } else {
                                "＋ 今日打卡 / 补录"
                            }
                        )
                    }
                }
            }

            item {
                SectionCard(title = "日历视图") {
                    MonthCalendar(
                        monthCursor = monthCursor,
                        achievedMap = achievedMap,
                        color = Color(currentPlan.color),
                        onPrevMonth = { monthCursor = DateUtils.addMonths(monthCursor, -1) },
                        onNextMonth = { monthCursor = DateUtils.addMonths(monthCursor, 1) },
                        onDayClick = { date ->
                            checkInDate = date
                            showCheckIn = true
                        }
                    )
                }
            }

            item {
                SectionCard(title = "趋势") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(7, 30, 90).forEach { days ->
                            FilterChip(
                                selected = rangeDays == days,
                                onClick = { rangeDays = days },
                                label = { Text("近 $days 天") }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    val points = stats.days.map { day ->
                        val dayChecks = checkIns.filter { DateUtils.startOfDay(it.checkDate) == day.date }
                        ChartPoint(
                            date = day.date,
                            value = day.sum.toFloat(),
                            title = DateUtils.formatDate(day.date),
                            detail = buildString {
                                append("当日合计：${formatValue(day.sum)}${currentPlan.unit}\n")
                                append("目标：${formatValue(currentPlan.targetValue)}${currentPlan.unit}\n")
                                append("状态：${if (day.achieved) "已达标" else "未达标"}\n")
                                if (dayChecks.isNotEmpty()) {
                                    append("\n打卡明细：\n")
                                    dayChecks.forEachIndexed { index, check ->
                                        append("${index + 1}. ${formatValue(check.value)}${currentPlan.unit}")
                                        if (check.note.isNotBlank()) append("（${check.note}）")
                                        append("\n")
                                    }
                                }
                            }
                        )
                    }
                    MiniLineChart(
                        points = points,
                        height = 200.dp,
                        lineColor = Color(currentPlan.color),
                        exportName = "计划_${currentPlan.name}"
                    )
                }
            }

            item {
                Text("打卡记录", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            if (checkIns.isEmpty()) {
                item { EmptyState("还没有打卡记录") }
            } else {
                items(checkIns, key = { it.id }) { check ->
                    val tokens = styleTokens()
                    ThemedCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { editingCheckIn = check },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        DateUtils.formatDate(check.checkDate),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tokens.title
                                    )
                                    Text(
                                        listOfNotNull(
                                            "${formatValue(check.value)}${currentPlan.unit}",
                                            check.note.takeIf { it.isNotBlank() }
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.body
                                    )
                                }
                                IconButton(onClick = { deleteTarget = check }) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = "删除",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            // 媒体缩略图区（和图鉴一致）
                            val mediaPaths = buildList {
                                check.imagePath?.let { add(it to "image") }
                                check.videoPath?.let { add(it to "video") }
                            }
                            if (mediaPaths.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    mediaPaths.forEach { (path, type) ->
                                        val file = FileUtils.resolve(context, path)
                                        if (file.exists()) {
                                            Box(
                                                modifier = Modifier
                                                    .height(80.dp)
                                                    .aspectRatio(1f)
                                                    .clickable {
                                                        if (type == "image") imagePreview = file
                                                        else videoPreview = file
                                                    }
                                            ) {
                                                LocalImage(
                                                    relativePath = path,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                if (type == "video") {
                                                    Surface(
                                                        color = Color(0x80000000),
                                                        shape = RoundedCornerShape(8.dp),
                                                        modifier = Modifier.align(Alignment.Center)
                                                    ) {
                                                        Text(
                                                            "▶",
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                            color = Color.White
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(60.dp)) }
        }
    }

    if (showCheckIn || editingCheckIn != null) {
        CheckInDialog(
            plan = currentPlan,
            initialDate = checkInDate,
            onDismiss = {
                showCheckIn = false
                editingCheckIn = null
            },
            onChanged = { },
            existingCheckIn = editingCheckIn
        )
    }

    deleteTarget?.let { check ->
        ConfirmDialog(
            title = "删除打卡",
            message = "确定删除 ${DateUtils.formatDate(check.checkDate)} 的这条打卡记录吗？",
            confirmText = "删除",
            onConfirm = {
                scope.launch {
                    withContext(Dispatchers.IO) { AppGraph.planRepository.deleteCheckIn(check) }
                }
            },
            onDismiss = { deleteTarget = null }
        )
    }

    if (showEditor) {
        PlanEditorDialog(
            existing = currentPlan,
            onDismiss = { showEditor = false },
            onSave = { updated ->
                scope.launch {
                    AppGraph.planRepository.updatePlan(updated)
                    syncReminder(updated)
                    showEditor = false
                    context.toast("已保存")
                }
            }
        )
    }

    if (deletePlanTarget) {
        ConfirmDialog(
            title = "删除计划",
            message = "「${currentPlan.name}」的全部打卡记录都会被删除，且无法恢复。",
            confirmText = "删除",
            onConfirm = {
                scope.launch {
                    AppGraph.planRepository.deletePlan(currentPlan)
                    cancelPlanReminder(currentPlan.id)
                    deletePlanTarget = false
                    onBack()
                }
            },
            onDismiss = { deletePlanTarget = false }
        )
    }

    // ===== 全屏图片预览 =====
    imagePreview?.let { imageFile ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { ctx ->
                    android.widget.ImageView(ctx).apply {
                        setImageBitmap(android.graphics.BitmapFactory.decodeFile(imageFile.absolutePath))
                        scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                        // 点图片本身关闭
                        setOnClickListener { imagePreview = null }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            IconButton(
                onClick = { imagePreview = null },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .background(Color(0x80000000), CircleShape)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "关闭", tint = Color.White)
            }
        }
    }

    // ===== 全屏视频播放器 =====
    videoPreview?.let { videoFile ->
        VideoAudioHint(videoFile.absolutePath, videoFile)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { ctx ->
                    android.widget.VideoView(ctx).also { vv ->
                        val controller = android.widget.MediaController(ctx, false)
                        controller.setAnchorView(vv)
                        controller.setMediaPlayer(vv)
                        vv.setMediaController(controller)
                        vv.bindVideo(ctx, videoFile)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            IconButton(
                onClick = { videoPreview = null },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .background(Color(0x80000000), CircleShape)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "关闭", tint = Color.White)
            }
        }
    }
}

@Composable
private fun StatBlock(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MonthCalendar(
    monthCursor: Long,
    achievedMap: Map<Long, Boolean>,
    color: Color,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDayClick: (Long) -> Unit
) {
    val yearMonth = YearMonth.from(DateUtils.toLocalDate(monthCursor))
    val firstDay = DateUtils.fromLocalDate(yearMonth.atDay(1))
    val offset = DateUtils.weekdayIso(firstDay) - 1
    val days = DateUtils.monthDays(yearMonth.year, yearMonth.monthValue)
    val today = DateUtils.startOfToday()

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onPrevMonth) { Text("‹") }
            Text(
                yearMonth.format(DateTimeFormatter.ofPattern("yyyy 年 M 月")),
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                fontWeight = FontWeight.SemiBold
            )
            TextButton(onClick = onNextMonth) { Text("›") }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("一", "二", "三", "四", "五", "六", "日").forEach { label ->
                Text(
                    label,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        val cells = List(offset) { null } + days
        val rows = cells.chunked(7)
        rows.forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { index ->
                    val date = week.getOrNull(index)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(2.dp)
                            .height(38.dp)
                            .then(
                                if (date != null) Modifier.clickable { onDayClick(date) } else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (date != null) {
                            val achieved = achievedMap[date] == true
                            val isToday = date == today
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .background(
                                        if (achieved) color else Color.Transparent,
                                        CircleShape
                                    )
                                    .then(
                                        if (isToday) Modifier.border(1.5.dp, color, CircleShape)
                                        else Modifier
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    DateUtils.toLocalDate(date).dayOfMonth.toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (achieved) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun exportCsv(context: android.content.Context, plan: PlanGoal, checkIns: List<PlanCheckIn>) {
    runCatching {
        val header = listOf("日期", "数值", "单位", "备注", "配图")
        val rows = checkIns.sortedBy { it.checkDate }.map { check ->
            listOf(
                DateUtils.format(check.checkDate),
                formatValue(check.value),
                plan.unit,
                check.note,
                if (check.imagePath != null) "有" else ""
            )
        }
        val csv = CsvUtils.build(header, rows)
        val dir = File(context.getExternalFilesDir("export") ?: context.filesDir, "").apply { mkdirs() }
        val file = File(dir, "plan_${plan.id}_${System.currentTimeMillis()}.csv")
        file.writeText(csv)
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "导出计划记录"))
        }
    }.onFailure { context.toast("导出失败：${it.message}") }
}

/**
 * 创建一个新的 AI 分析会话：把打卡记录拼成 prompt，直接插入为第一条用户消息，
 * ChatScreen 打开后会自动从数据库拉到这条消息并发送。
 */
private suspend fun createAnalysisSession(plan: PlanGoal, checkIns: List<PlanCheckIn>): Long {
    val sorted = checkIns.sortedBy { it.checkDate }
    // 随消息附上最近 3 张打卡配图（视频不送视觉模型）
    val imageDataUrls = sorted.asReversed().asSequence()
        .mapNotNull { it.imagePath?.takeIf { path -> path.isNotBlank() } }
        .distinct()
        .take(3)
        .mapNotNull { path ->
            ImageUtils.fileToDataUrl(FileUtils.resolve(AppGraph.appContext, path))
        }
        .toList()
    val recordsText = if (sorted.isEmpty()) {
        "（暂无打卡记录）"
    } else {
        sorted.joinToString("\n") { check ->
            buildString {
                append(DateUtils.format(check.checkDate))
                append("  ${formatValue(check.value)}${plan.unit}")
                if (check.note.isNotBlank()) append("  备注：${check.note}")
            }
        }
    }
    val completedDays = sorted.map { DateUtils.startOfDay(it.checkDate) }.distinct().size
    val prompt = buildString {
        appendLine("你好，请帮我分析一下我在「${plan.icon} ${plan.name}」这个计划上的打卡情况。")
        appendLine()
        appendLine("📊 基本信息：")
        appendLine("- 计划名称：${plan.name}")
        appendLine("- 追踪类型：${plan.trackType}")
        appendLine("- 目标：${formatValue(plan.targetValue)}${plan.unit}")
        appendLine("- 累计 $completedDays 天有打卡，共 ${sorted.size} 条记录")
        if (plan.note.isNotBlank()) appendLine("- 备注：${plan.note}")
        appendLine()
        appendLine("📝 打卡明细：")
        appendLine(recordsText)
        if (imageDataUrls.isNotEmpty()) {
            appendLine()
            appendLine("另外随消息附上最近 ${imageDataUrls.size} 张打卡配图，请结合图片内容一起分析：")
            imageDataUrls.forEach { appendLine("[IMG:$it]") }
        }
        appendLine()
        appendLine("请给我：")
        appendLine("1. 趋势分析（是否在进步、哪些天表现好/差）")
        appendLine("2. 达成率评估和主要问题")
        appendLine("3. 下一阶段具体、可执行的改进建议")
        appendLine("4. 一段鼓励的话，让我继续坚持 💪")
    }

    val sessionId = AppGraph.aiRepository.createSession(
        title = "分析：${plan.name}",
        mode = AiMode.LOCAL,
        modelName = AppGraph.runtimeModelManager.loadedModel?.displayName ?: "本地模型"
    )
    AppGraph.aiRepository.addMessage(sessionId, MessageRole.USER, prompt)
    return sessionId
}
