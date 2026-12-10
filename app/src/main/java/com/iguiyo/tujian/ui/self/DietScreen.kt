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
import com.iguiyo.tujian.data.db.entity.DietFood
import com.iguiyo.tujian.data.db.entity.DietLog
import com.iguiyo.tujian.util.DateUtils
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private data class MealInfo(val key: String, val emoji: String, val label: String, val color: Color)
private val MEALS = listOf(
    MealInfo("breakfast", "🌅", "早餐", Color(0xFFFFF3E0)),
    MealInfo("lunch", "☀️", "午餐", Color(0xFFE8F5E9)),
    MealInfo("dinner", "🌙", "晚餐", Color(0xFFE3F2FD)),
    MealInfo("snack", "🍎", "加餐", Color(0xFFFCE4EC))
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DietScreen(navController: NavHostController) {
    val scope = rememberCoroutineScope()
    var selectedDate by remember { mutableStateOf(DateUtils.startOfToday()) }
    var showAdd by remember { mutableStateOf<MealInfo?>(null) }
    var showFoodMgmt by remember { mutableStateOf(false) }

    val logs by AppGraph.database.selfDao().dietOfDay(DateUtils.startOfDay(selectedDate)).collectAsStateWithLifecycle(initialValue = emptyList())
    val foods by AppGraph.database.selfDao().allDietFoods().collectAsStateWithLifecycle(initialValue = emptyList())

    // 日历
    val cal = Calendar.getInstance().apply { timeInMillis = selectedDate }
    val startOfMonth = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); clear(Calendar.MINUTE); clear(Calendar.SECOND); clear(Calendar.MILLISECOND) }.timeInMillis
    val endOfMonth = Calendar.getInstance().apply { add(Calendar.MONTH, 1); set(Calendar.DAY_OF_MONTH, 0); set(Calendar.HOUR, 23); set(Calendar.MINUTE, 59) }.timeInMillis
    val monthLogs by AppGraph.database.selfDao().dietBetween(startOfMonth, endOfMonth).collectAsStateWithLifecycle(initialValue = emptyList())
    val dayLogCounts = monthLogs.groupBy { DateUtils.startOfDay(it.date) }.mapValues { it.value.size }

    Scaffold(
        topBar = { TopAppBar(title = { Text("🍚 饮食计划") }, navigationIcon = {
            IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
        }, actions = {
            TextButton(onClick = { showFoodMgmt = true }) { Text("常用食物") }
        }) }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // 日历
            item { DietCalendar(selectedDate, dayLogCounts) { selectedDate = it } }
            // 三餐
            item { Text("${DateUtils.formatDate(selectedDate)} · 今日 ${logs.size}/4 餐", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            MEALS.forEach { meal ->
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = meal.color)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(meal.emoji, Modifier.size(24.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(meal.label, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = { showAdd = meal }) { Icon(Icons.Filled.Add, contentDescription = "添加") }
                            }
                            val mealLogs = logs.filter { it.meal == meal.key }
                            if (mealLogs.isEmpty()) {
                                Text("还没记", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                mealLogs.forEach { log ->
                                    Text("• ${log.foodName}${if (log.amount.isNotBlank()) " (${log.amount})" else ""}${if (log.note.isNotBlank()) " — ${log.note}" else ""}", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    showAdd?.let { meal ->
        DietAddDialog(meal, foods, selectedDate,
            onDismiss = { showAdd = null },
            onSave = { scope.launch { AppGraph.database.selfDao().upsertDiet(it); showAdd = null } },
            onAddFood = { scope.launch { AppGraph.database.selfDao().upsertDietFood(it) } }
        )
    }
    if (showFoodMgmt) DietFoodDialog(foods, { showFoodMgmt = false },
        onAdd = { scope.launch { AppGraph.database.selfDao().upsertDietFood(it) } },
        onDelete = { scope.launch { AppGraph.database.selfDao().deleteDietFood(it) } }
    )
}

@Composable
private fun DietCalendar(selectedDate: Long, dayCounts: Map<Long, Int>, onSelect: (Long) -> Unit) {
    val sdf = SimpleDateFormat("yyyy年 M月", Locale.CHINA)
    val cal = Calendar.getInstance().apply { timeInMillis = selectedDate }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDay = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); timeInMillis = selectedDate }
    val firstDow = (firstDay.get(Calendar.DAY_OF_WEEK) + 5) % 7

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
                                val count = dayCounts[dayTs] ?: 0
                                Box(Modifier.fillMaxSize().padding(2.dp).clickable { onSelect(dayTs) }.background(
                                    color = if (isSel) MaterialTheme.colorScheme.primary else if (count > 0) Color(0xFFC8E6C9) else Color.Transparent,
                                    shape = RoundedCornerShape(6.dp)
                                ), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("$day", color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                                        if (count > 0) Text("$count", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = if (isSel) MaterialTheme.colorScheme.onPrimary else Color(0xFF2E7D32))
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

@Composable
private fun DietAddDialog(meal: MealInfo, foods: List<DietFood>, date: Long,
                          onDismiss: () -> Unit,
                          onSave: (DietLog) -> Unit,
                          onAddFood: (DietFood) -> Unit) {
    var foodName by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    AlertDialog(onDismissRequest = onDismiss, title = { Text("添加 ${meal.label}") },
        text = { Column {
            if (foods.isNotEmpty()) {
                Text("常用食物（点击填入）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    foods.forEach { f ->
                        Box(Modifier.padding(4.dp).background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(8.dp)).clickable { foodName = f.name }) {
                            Text("${f.emoji}${f.name}", Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            OutlinedTextField(foodName, { foodName = it }, label = { Text("食物名称") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(amount, { amount = it }, label = { Text("数量（如 1 碗、2 个）") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(note, { note = it }, label = { Text("备注") }, modifier = Modifier.fillMaxWidth())
            Row {
                TextButton(onClick = {
                    if (foodName.isNotBlank()) onAddFood(DietFood(name = foodName, emoji = meal.emoji))
                }) { Text("加到常用食物") }
            }
        } },
        confirmButton = { TextButton(onClick = {
            if (foodName.isNotBlank()) onSave(DietLog(date = DateUtils.startOfDay(date), meal = meal.key, foodName = foodName, amount = amount, note = note))
        }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun DietFoodDialog(foods: List<DietFood>, onDismiss: () -> Unit,
                           onAdd: (DietFood) -> Unit, onDelete: (DietFood) -> Unit) {
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("🍽️") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("常用食物管理") },
        text = { LazyColumn {
            item {
                Row(Modifier.fillMaxWidth()) {
                    OutlinedTextField(emoji, { emoji = it }, label = { Text("Emoji") }, modifier = Modifier.weight(0.3f))
                    Spacer(Modifier.size(6.dp))
                    OutlinedTextField(name, { name = it }, label = { Text("名称") }, modifier = Modifier.weight(0.7f))
                }
                Row {
                    TextButton(onClick = { if (name.isNotBlank()) { onAdd(DietFood(name = name, emoji = emoji)); name = "" } }) { Text("添加") }
                }
            }
            items(foods) { f ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text("${f.emoji} ${f.name}", Modifier.weight(1f))
                    TextButton(onClick = { onDelete(f) }) { Text("删除", color = Color.Red) }
                }
            }
        } },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}
