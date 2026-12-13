package com.iguiyo.tujian.ui.self

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.data.db.entity.FitnessLog
import com.iguiyo.tujian.ui.components.ChartPoint
import com.iguiyo.tujian.ui.components.MediaAttachField
import com.iguiyo.tujian.ui.components.MediaThumbRow
import com.iguiyo.tujian.ui.components.MiniLineChart
import com.iguiyo.tujian.ui.components.deleteAttachments
import com.iguiyo.tujian.ui.components.SectionCard
import com.iguiyo.tujian.ui.components.themedTint
import com.iguiyo.tujian.ui.theme.ThemedCard
import com.iguiyo.tujian.ui.theme.styleTokens
import com.iguiyo.tujian.util.DateUtils
import kotlinx.coroutines.launch
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FitnessScreen(navController: NavHostController) {
    val scope = rememberCoroutineScope()
    val cal = Calendar.getInstance()
    var year by remember { mutableStateOf(cal.get(Calendar.YEAR)) }
    var month by remember { mutableStateOf(cal.get(Calendar.MONTH) + 1) }
    var selectedDay by remember { mutableStateOf(cal.get(Calendar.DAY_OF_MONTH)) }
    var showAdd by remember { mutableStateOf(false) }

    val startOfMonth = Calendar.getInstance().apply {
        set(year, month - 1, 1, 0, 0, 0); clear(Calendar.MILLISECOND)
    }.timeInMillis
    val endOfMonth = Calendar.getInstance().apply {
        set(year, month - 1, getActualMaximum(Calendar.DAY_OF_MONTH), 23, 59, 59)
    }.timeInMillis
    val logs by AppGraph.database.selfDao().fitnessBetween(startOfMonth, endOfMonth).collectAsStateWithLifecycle(initialValue = emptyList())

    // 本月每天有无记录
    val dayBg = logs.groupBy { getDay(it.date) }.mapValues { Color(0xFFC8E6C9) }
    val selDate = Calendar.getInstance().apply { set(year, month - 1, selectedDay, 0, 0, 0); clear(Calendar.MILLISECOND) }.timeInMillis
    val dayLogs = logs.filter { it.date == selDate }

    // 本周统计
    val weekStart = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_WEEK, Calendar.MONDAY); set(Calendar.HOUR, 0); clear(Calendar.MINUTE); clear(Calendar.SECOND); clear(Calendar.MILLISECOND)
    }.timeInMillis
    val weekEnd = weekStart + 7 * 86400000
    val weekLogs = logs.filter { it.date in weekStart until weekEnd }
    val weekDays = weekLogs.map { getDay(it.date) }.distinct().size

    // 近 14 天趋势：默认画锻炼时长，若从未填过时长则退回记录条数
    val selfDao = remember { AppGraph.database.selfDao() }
    val trendDates = remember { DateUtils.lastDays(DateUtils.startOfToday(), 14) }
    val trendLogs by remember {
        selfDao.fitnessBetween(trendDates.first(), DateUtils.addDays(trendDates.last(), 1) - 1)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val useDuration = trendLogs.any { it.durationMin > 0 }
    val trendPoints = trendDates.map { date ->
        val dayTrendLogs = trendLogs.filter { DateUtils.startOfDay(it.date) == date }
        val minutes = dayTrendLogs.sumOf { it.durationMin }
        ChartPoint(
            date = date,
            value = (if (useDuration) minutes else dayTrendLogs.size).toFloat(),
            title = DateUtils.formatDate(date),
            detail = if (dayTrendLogs.isEmpty()) {
                "当日无锻炼记录"
            } else {
                buildString {
                    append(if (useDuration) "合计时长：$minutes 分钟\n" else "记录数：${dayTrendLogs.size} 条\n")
                    dayTrendLogs.forEachIndexed { index, log ->
                        append("\n${index + 1}. ${log.type} · ${log.part}")
                        if (log.action.isNotBlank()) append(" · ${log.action}")
                        val parts = mutableListOf<String>()
                        if (log.sets > 0) parts += "${log.sets}组"
                        if (log.reps.isNotBlank()) parts += log.reps
                        if (log.durationMin > 0) parts += "${log.durationMin}分钟"
                        if (log.distanceKm > 0) parts += "${"%.2f".format(log.distanceKm)}km"
                        if (parts.isNotEmpty()) append("\n　　${parts.joinToString(" · ")}")
                    }
                }
            }
        )
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("🏃 健身计划") }, navigationIcon = {
            IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
        }, actions = {
            IconButton(onClick = { showAdd = true }) { Icon(Icons.Filled.Add, contentDescription = "添加") }
        }) }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                ThemedCard(tint = themedTint(Color(0xFFFFE0B2)), contentPadding = PaddingValues(0.dp)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column { Text("本周锻炼 $weekDays 天", fontWeight = FontWeight.Bold)
                            Text("共 ${weekLogs.size} 条记录", style = MaterialTheme.typography.labelMedium, color = styleTokens().body) }
                        TextButton(onClick = {
                            val c = Calendar.getInstance(); year = c.get(Calendar.YEAR); month = c.get(Calendar.MONTH) + 1; selectedDay = c.get(Calendar.DAY_OF_MONTH)
                        }) { Text("今天") }
                    }
                }
            }
            item {
                SectionCard(title = if (useDuration) "趋势 · 近 14 天时长（分钟）" else "趋势 · 近 14 天次数") {
                    MiniLineChart(
                        points = trendPoints,
                        height = 150.dp,
                        lineColor = Color(0xFFE53935)
                    )
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        val c = Calendar.getInstance(); c.set(year, month - 1, 1); c.add(Calendar.MONTH, -1)
                        year = c.get(Calendar.YEAR); month = c.get(Calendar.MONTH) + 1; selectedDay = 1
                    }) { Text("←") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {
                        val c = Calendar.getInstance(); c.set(year, month - 1, 1); c.add(Calendar.MONTH, 1)
                        year = c.get(Calendar.YEAR); month = c.get(Calendar.MONTH) + 1; selectedDay = 1
                    }) { Text("→") }
                }
                StableCalendar(year, month, selectedDay, { selectedDay = it }, dayBackgrounds = dayBg)
            }
            item { Text("$month 月 $selectedDay 日 的锻炼", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            if (dayLogs.isEmpty()) item { Text("还没记录，点右上 + 添加", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(dayLogs) { log ->
                ThemedCard(contentPadding = PaddingValues(0.dp)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("🏋️ ${log.type}", fontWeight = FontWeight.Medium)
                                Spacer(Modifier.size(8.dp))
                                Text(log.part, color = styleTokens().body, style = MaterialTheme.typography.labelMedium)
                            }
                            if (log.action.isNotBlank()) Text("动作: ${log.action}", style = MaterialTheme.typography.bodyMedium)
                            val parts = mutableListOf<String>()
                            if (log.sets > 0) parts += "${log.sets}组"
                            if (log.reps.isNotBlank()) parts += log.reps
                            if (log.durationMin > 0) parts += "${log.durationMin}分钟"
                            if (log.distanceKm > 0) parts += "${"%.2f".format(log.distanceKm)}km"
                            if (parts.isNotEmpty()) Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                            if (log.note.isNotBlank()) Text(log.note, style = MaterialTheme.typography.bodySmall, color = styleTokens().body)
                            MediaThumbRow(
                                imagePath = log.imagePath,
                                videoPath = log.videoPath,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        IconButton(onClick = { scope.launch { deleteAttachments(AppGraph.appContext, log.imagePath, log.videoPath); AppGraph.database.selfDao().deleteFitness(log) } }) {
                            Icon(Icons.Filled.Delete, contentDescription = "删除", tint = Color.Red)
                        }
                    }
                }
            }
        }
    }
    if (showAdd) FitnessAddDialog(year, month, selectedDay, { showAdd = false }) { scope.launch { AppGraph.database.selfDao().upsertFitness(it); showAdd = false } }
}

private fun getDay(millis: Long): Int = Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.DAY_OF_MONTH)
private fun getStartOfDay(year: Int, month: Int, day: Int): Long = Calendar.getInstance().apply { set(year, month - 1, day, 0, 0, 0); clear(Calendar.MILLISECOND) }.timeInMillis

@Composable
private fun FitnessAddDialog(year: Int, month: Int, day: Int, onDismiss: () -> Unit, onSave: (FitnessLog) -> Unit) {
    val types = listOf("有氧跑步", "力量训练", "高强度间歇", "拉伸放松", "其他")
    val parts = listOf("胸", "背", "腿", "肩", "手臂", "核心", "全身", "其他")
    var type by remember { mutableStateOf("有氧跑步") }
    var part by remember { mutableStateOf("全身") }
    var action by remember { mutableStateOf("") }
    var sets by remember { mutableStateOf("") }
    var reps by remember { mutableStateOf("") }
    var duration by remember { mutableStateOf("") }
    var distance by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var imagePath by remember { mutableStateOf<String?>(null) }
    var videoPath by remember { mutableStateOf<String?>(null) }

    AlertDialog(onDismissRequest = onDismiss, title = { Text("添加锻炼") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                var tExp by remember { mutableStateOf(false) }
                Box(Modifier.weight(1f)) {
                    TextButton(onClick = { tExp = true }) { Text("类型: $type") }
                    DropdownMenu(expanded = tExp, onDismissRequest = { tExp = false }) {
                        types.forEach { DropdownMenuItem(text = { Text(it) }, onClick = { type = it; tExp = false }) }
                    }
                }
                var pExp by remember { mutableStateOf(false) }
                Box(Modifier.weight(1f)) {
                    TextButton(onClick = { pExp = true }) { Text("部位: $part") }
                    DropdownMenu(expanded = pExp, onDismissRequest = { pExp = false }) {
                        parts.forEach { DropdownMenuItem(text = { Text(it) }, onClick = { part = it; pExp = false }) }
                    }
                }
            }
            OutlinedTextField(value = action, onValueChange = { action = it }, label = { Text("动作（如：深蹲）") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = sets, onValueChange = { sets = it }, label = { Text("组数") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = reps, onValueChange = { reps = it }, label = { Text("次数/重量") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = duration, onValueChange = { duration = it }, label = { Text("时长（分钟）") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = distance, onValueChange = { distance = it }, label = { Text("距离（km）") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("备注") }, modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 6)
            MediaAttachField(
                imagePath = imagePath,
                videoPath = videoPath,
                onImageChange = { imagePath = it },
                onVideoChange = { videoPath = it }
            )
        } },
        confirmButton = { TextButton(onClick = {
            onSave(FitnessLog(
                date = getStartOfDay(year, month, day),
                type = type, part = part, action = action,
                sets = sets.toIntOrNull() ?: 0, reps = reps,
                durationMin = duration.toIntOrNull() ?: 0,
                distanceKm = distance.toDoubleOrNull() ?: 0.0,
                note = note,
                imagePath = imagePath,
                videoPath = videoPath
            ))
        }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
