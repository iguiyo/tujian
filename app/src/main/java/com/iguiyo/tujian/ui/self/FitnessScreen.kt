package com.iguiyo.tujian.ui.self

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.iguiyo.tujian.util.DateUtils
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FitnessScreen(navController: NavHostController) {
    val scope = rememberCoroutineScope()
    var selectedDate by remember { mutableStateOf(DateUtils.startOfToday()) }
    var showAdd by remember { mutableStateOf(false) }

    val cal = Calendar.getInstance().apply { timeInMillis = selectedDate }
    val startOfMonth = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); clear(Calendar.MINUTE); clear(Calendar.SECOND); clear(Calendar.MILLISECOND)
    }.timeInMillis
    val endOfMonth = Calendar.getInstance().apply {
        add(Calendar.MONTH, 1); set(Calendar.DAY_OF_MONTH, 0); set(Calendar.HOUR, 23); set(Calendar.MINUTE, 59)
    }.timeInMillis

    val logs by AppGraph.database.selfDao().fitnessBetween(startOfMonth, endOfMonth).collectAsStateWithLifecycle(initialValue = emptyList())
    val dayLogs = logs.filter { it.date == DateUtils.startOfDay(selectedDate) }
    // 本周统计
    val weekStart = Calendar.getInstance().apply { set(Calendar.DAY_OF_WEEK, Calendar.MONDAY); set(Calendar.HOUR,0); clear(Calendar.MINUTE); clear(Calendar.SECOND); clear(Calendar.MILLISECOND) }.timeInMillis
    val weekEnd = weekStart + 7*86400000
    val weekLogs = logs.filter { it.date >= weekStart && it.date < weekEnd }
    val weekDays = weekLogs.map { it.date }.distinct().size

    Scaffold(
        topBar = { TopAppBar(title = { Text("🏃 健身计划") }, navigationIcon = {
            IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
        }, actions = {
            IconButton(onClick = { showAdd = true }) { Icon(Icons.Filled.Add, contentDescription = "添加记录") }
        }) }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // 本周统计
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFE0B2))) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column { Text("本周锻炼 ${weekDays} 天", fontWeight = FontWeight.Bold)
                            Text("共 ${weekLogs.size} 条记录", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        TextButton(onClick = { selectedDate = DateUtils.startOfToday() }) { Text("今天") }
                    }
                }
            }
            // 日历
            item { FitnessCalendar(selectedDate = selectedDate, logs = logs, onSelect = { selectedDate = it }) }
            // 当天记录
            item { Text("${DateUtils.formatDate(selectedDate)} 的锻炼", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            if (dayLogs.isEmpty()) {
                item { Text("还没记录，点右上 + 添加", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(dayLogs) { log ->
                    Card {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("🏋️ ${log.type}", fontWeight = FontWeight.Medium)
                                Spacer(Modifier.size(8.dp))
                                Text(log.part, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                            }
                            if (log.action.isNotBlank()) Text("动作: ${log.action}", style = MaterialTheme.typography.bodyMedium)
                            val parts = mutableListOf<String>()
                            if (log.sets > 0) parts += "${log.sets}组"
                            if (log.reps.isNotBlank()) parts += log.reps
                            if (log.durationMin > 0) parts += "${log.durationMin}分钟"
                            if (log.distanceKm > 0) parts += "${"%.2f".format(log.distanceKm)}km"
                            if (parts.isNotEmpty()) Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                            if (log.note.isNotBlank()) Text(log.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    if (showAdd) FitnessAddDialog(selectedDate, { showAdd = false }) { scope.launch { AppGraph.database.selfDao().upsertFitness(it); showAdd = false } }
}

@Composable
private fun FitnessCalendar(selectedDate: Long, logs: List<FitnessLog>, onSelect: (Long) -> Unit) {
    val sdf = SimpleDateFormat("yyyy年 M月", Locale.CHINA)
    val cal = Calendar.getInstance().apply { timeInMillis = selectedDate }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDay = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); timeInMillis = selectedDate }
    val firstDow = (firstDay.get(Calendar.DAY_OF_WEEK) + 5) % 7  // 周一=0
    val logDates = logs.map { DateUtils.startOfDay(it.date) }.toSet()

    Card {
        Column(Modifier.padding(12.dp)) {
            Text(sdf.format(cal.time), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("一","二","三","四","五","六","日").forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Spacer(Modifier.height(4.dp))
            val cells = (0 until firstDow).map { null } + (1..daysInMonth).toList()
            cells.chunked(7).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (0 until 7).forEach { idx ->
                        val day = row.getOrNull(idx)
                        Box(Modifier.weight(1f).height(40.dp)) {
                            if (day != null) {
                                val dayCal = Calendar.getInstance().apply { timeInMillis = firstDay.timeInMillis; set(Calendar.DAY_OF_MONTH, day) }
                                val dayTs = DateUtils.startOfDay(dayCal.timeInMillis)
                                val isSel = dayTs == DateUtils.startOfDay(selectedDate)
                                val hasLog = logDates.contains(dayTs)
                                Box(Modifier.fillMaxSize().padding(2.dp).clickable { onSelect(dayTs) }.background(
                                    color = if (isSel) MaterialTheme.colorScheme.primary else if (hasLog) Color(0xFFC8E6C9) else Color.Transparent,
                                    shape = RoundedCornerShape(6.dp)
                                ), contentAlignment = Alignment.Center) {
                                    Text("$day", color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FitnessAddDialog(date: Long, onDismiss: () -> Unit, onSave: (FitnessLog) -> Unit) {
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

    AlertDialog(onDismissRequest = onDismiss, title = { Text("添加锻炼") },
        text = { Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                var typeExpanded by remember { mutableStateOf(false) }
                Box(Modifier.weight(1f)) {
                    TextButton(onClick = { typeExpanded = true }) { Text("类型: $type") }
                    DropdownMenu(expanded = typeExpanded, onDismissRequest = { typeExpanded = false }) {
                        types.forEach { DropdownMenuItem(text = { Text(it) }, onClick = { type = it; typeExpanded = false }) }
                    }
                }
                var partExpanded by remember { mutableStateOf(false) }
                Box(Modifier.weight(1f)) {
                    TextButton(onClick = { partExpanded = true }) { Text("部位: $part") }
                    DropdownMenu(expanded = partExpanded, onDismissRequest = { partExpanded = false }) {
                        parts.forEach { DropdownMenuItem(text = { Text(it) }, onClick = { part = it; partExpanded = false }) }
                    }
                }
            }
            OutlinedTextField(action, { action = it }, label = { Text("动作（如：深蹲）") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(sets, { sets = it }, label = { Text("组数") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(reps, { reps = it }, label = { Text("次数/重量") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(duration, { duration = it }, label = { Text("时长（分钟）") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(distance, { distance = it }, label = { Text("距离（km，跑步用）") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(note, { note = it }, label = { Text("备注") }, modifier = Modifier.fillMaxWidth())
        } },
        confirmButton = { TextButton(onClick = {
            onSave(FitnessLog(
                date = DateUtils.startOfDay(date),
                type = type, part = part, action = action,
                sets = sets.toIntOrNull() ?: 0, reps = reps,
                durationMin = duration.toIntOrNull() ?: 0,
                distanceKm = distance.toDoubleOrNull() ?: 0.0,
                note = note
            ))
        }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
