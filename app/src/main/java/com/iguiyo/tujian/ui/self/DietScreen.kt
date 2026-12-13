package com.iguiyo.tujian.ui.self

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.data.db.entity.DietFood
import com.iguiyo.tujian.data.db.entity.DietLog
import com.iguiyo.tujian.ui.components.isDarkScheme
import com.iguiyo.tujian.ui.components.ChartPoint
import com.iguiyo.tujian.ui.components.MediaAttachField
import com.iguiyo.tujian.ui.components.MediaThumbRow
import com.iguiyo.tujian.ui.components.MiniLineChart
import com.iguiyo.tujian.ui.components.deleteAttachments
import com.iguiyo.tujian.ui.components.SectionCard
import com.iguiyo.tujian.ui.theme.ThemedCard
import com.iguiyo.tujian.util.DateUtils
import kotlinx.coroutines.launch
import java.util.Calendar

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
    val today = Calendar.getInstance()
    var year by remember { mutableStateOf(today.get(Calendar.YEAR)) }
    var month by remember { mutableStateOf(today.get(Calendar.MONTH) + 1) }
    var selectedDay by remember { mutableStateOf(today.get(Calendar.DAY_OF_MONTH)) }
    var showAdd by remember { mutableStateOf<MealInfo?>(null) }
    var showFoodMgmt by remember { mutableStateOf(false) }

    val cal = Calendar.getInstance()
    cal.set(year, month - 1, selectedDay, 0, 0, 0); cal.clear(Calendar.MILLISECOND)
    val dayStart = cal.timeInMillis
    val dayLogs by AppGraph.database.selfDao().dietOfDay(dayStart).collectAsStateWithLifecycle(initialValue = emptyList())
    val foods by AppGraph.database.selfDao().allDietFoods().collectAsStateWithLifecycle(initialValue = emptyList())

    val mStart = Calendar.getInstance().apply { set(year, month - 1, 1, 0, 0, 0); clear(Calendar.MILLISECOND) }.timeInMillis
    val mCal = Calendar.getInstance(); mCal.set(year, month - 1, 1); mCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val mEnd = Calendar.getInstance().apply { set(year, month - 1, mCal.getActualMaximum(Calendar.DAY_OF_MONTH), 23, 59, 59) }.timeInMillis
    val monthLogs by AppGraph.database.selfDao().dietBetween(mStart, mEnd).collectAsStateWithLifecycle(initialValue = emptyList())

    val monthLogList: List<DietLog> = monthLogs
    val dayMealCounts: Map<Int, Int> = monthLogList.groupBy { it.date.getDayOfMonth() }.mapValues { entry -> entry.value.map { log -> log.meal }.distinct().size }
    val dayBadges: Map<Int, String> = dayMealCounts.filter { (_, v) -> v > 0 }.mapValues { (_, v) -> "$v/4" }
    val dark = isDarkScheme()
    // 日历上「已记录」标记色：暗色下改为深绿，避免深色界面里出现刺眼亮块
    val dayBg: Map<Int, Color> = dayMealCounts.filter { (_, v) -> v > 0 }.keys.associateWith {
        if (dark) Color(0xFF3A5A40) else Color(0xFFC8E6C9)
    }

    val mealCount = MEALS.count { meal -> dayLogs.any { it.meal == meal.key } }
    val totalMeals = 4

    // 近 14 天趋势：每日记录条数
    val selfDao = remember { AppGraph.database.selfDao() }
    val trendDates = remember { DateUtils.lastDays(DateUtils.startOfToday(), 14) }
    val trendLogs by remember {
        selfDao.dietBetween(trendDates.first(), DateUtils.addDays(trendDates.last(), 1) - 1)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val trendPoints = trendDates.map { date ->
        val dateLogs = trendLogs.filter { DateUtils.startOfDay(it.date) == date }
        ChartPoint(
            date = date,
            value = dateLogs.size.toFloat(),
            title = DateUtils.formatDate(date),
            detail = if (dateLogs.isEmpty()) {
                "当日无饮食记录"
            } else {
                buildString {
                    append("记录数：${dateLogs.size} 条\n")
                    MEALS.forEach { meal ->
                        val mealLogs = dateLogs.filter { it.meal == meal.key }
                        if (mealLogs.isNotEmpty()) {
                            append("\n${meal.emoji} ${meal.label}：")
                            append(
                                mealLogs.joinToString("、") { log ->
                                    log.foodName + if (log.amount.isNotBlank()) "（${log.amount}）" else ""
                                }
                            )
                        }
                    }
                }
            }
        )
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("🍚 饮食计划") }, navigationIcon = {
            IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
        }, actions = { TextButton(onClick = { showFoodMgmt = true }) { Text("常用食物") } }) }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { val c = Calendar.getInstance(); c.set(year, month - 1, 1); c.add(Calendar.MONTH, -1); year = c.get(Calendar.YEAR); month = c.get(Calendar.MONTH) + 1; selectedDay = 1 }) { Text("←") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { val c = Calendar.getInstance(); c.set(year, month - 1, 1); c.add(Calendar.MONTH, 1); year = c.get(Calendar.YEAR); month = c.get(Calendar.MONTH) + 1; selectedDay = 1 }) { Text("→") }
                }
                StableCalendar(year, month, selectedDay, { selectedDay = it }, dayBadges, dayBg)
            }
            item {
                SectionCard(title = "趋势 · 近 14 天记录数") {
                    MiniLineChart(
                        points = trendPoints,
                        height = 150.dp,
                        lineColor = Color(0xFFFB8C00)
                    )
                }
            }
            item { Text("$month 月 $selectedDay 日 · 今日 $mealCount/$totalMeals 餐", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            MEALS.forEach { meal ->
                item {
                    // 餐次卡片底色：浅色保留奶油色，暗色向 surface 收拢避免亮块刺眼；
                    // 文字色按卡片亮度取反，保证任何主题下都清晰可读
                    val container = if (dark) lerp(meal.color, MaterialTheme.colorScheme.surface, 0.55f) else meal.color
                    val onCard = if (container.luminance() < 0.5f) Color(0xFFF2F2F2) else Color(0xFF1A1A1A)
                    val onCardMuted = onCard.copy(alpha = 0.65f)
                    ThemedCard(tint = container, contentPadding = PaddingValues(0.dp)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(meal.emoji, Modifier.padding(end = 6.dp))
                                Text(meal.label, fontWeight = FontWeight.Bold, color = onCard)
                                Spacer(Modifier.weight(1f))
                                val cnt = dayLogs.filter { it.meal == meal.key }.size
                                Text(if (cnt == 0) "未记录" else "$cnt 条", style = MaterialTheme.typography.labelMedium, color = onCardMuted)
                                IconButton(onClick = { showAdd = meal }) { Icon(Icons.Filled.Add, contentDescription = "添加", tint = onCard) }
                            }
                            val logs = dayLogs.filter { it.meal == meal.key }
                            if (logs.isEmpty()) {
                                Text("还没记", style = MaterialTheme.typography.bodySmall, color = onCardMuted)
                            } else {
                                logs.forEach { log ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("• ${log.foodName}${if (log.amount.isNotBlank()) " (${log.amount})" else ""}${if (log.note.isNotBlank()) " — ${log.note}" else ""}", modifier = Modifier.weight(1f), color = onCard)
                                        IconButton(onClick = { scope.launch { deleteAttachments(AppGraph.appContext, log.imagePath, log.videoPath); AppGraph.database.selfDao().deleteDiet(log) } }) { Icon(Icons.Filled.Delete, contentDescription = null, tint = Color.Red, modifier = Modifier.height(18.dp)) }
                                    }
                                    MediaThumbRow(
                                        imagePath = log.imagePath,
                                        videoPath = log.videoPath,
                                        modifier = Modifier.padding(start = 10.dp, bottom = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    showAdd?.let { meal ->
        DietAddDialog(meal, foods, year, month, selectedDay,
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

private fun getDayStart(y: Int, m: Int, d: Int): Long = Calendar.getInstance().apply { set(y, m - 1, d, 0, 0, 0); clear(Calendar.MILLISECOND) }.timeInMillis
private fun Long.getDayOfMonth(): Int = Calendar.getInstance().apply { timeInMillis = this@getDayOfMonth }.get(Calendar.DAY_OF_MONTH)

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun DietAddDialog(meal: MealInfo, foods: List<DietFood>, y: Int, m: Int, d: Int,
                          onDismiss: () -> Unit,
                          onSave: (DietLog) -> Unit,
                          onAddFood: (DietFood) -> Unit) {
    var foodName by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var imagePath by remember { mutableStateOf<String?>(null) }
    var videoPath by remember { mutableStateOf<String?>(null) }

    AlertDialog(onDismissRequest = onDismiss, title = { Text("添加 ${meal.label}") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            if (foods.isNotEmpty()) {
                Text("常用食物（点击填入）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                // 常用食物用 FlowRow 自动换行，避免第 5 个起被挤出/裁切
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    foods.take(12).forEach { f ->
                        Box(Modifier.background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(8.dp)).clickable { foodName = f.name }) {
                            Text(
                                "${f.emoji}${f.name}",
                                Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
            OutlinedTextField(value = foodName, onValueChange = { foodName = it }, label = { Text("食物名称") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("数量（如 1 碗、2 个）") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("备注") }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 5)
            MediaAttachField(
                imagePath = imagePath,
                videoPath = videoPath,
                onImageChange = { imagePath = it },
                onVideoChange = { videoPath = it }
            )
        } },
        confirmButton = { TextButton(onClick = { if (foodName.isNotBlank()) onSave(DietLog(date = getDayStart(y, m, d), meal = meal.key, foodName = foodName, amount = amount, note = note, imagePath = imagePath, videoPath = videoPath)) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable private fun DietFoodDialog(foods: List<DietFood>, onDismiss: () -> Unit,
                           onAdd: (DietFood) -> Unit, onDelete: (DietFood) -> Unit) {
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("🍽️") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("常用食物管理") },
        text = { LazyColumn {
            item { Row(Modifier.fillMaxWidth()) {
                OutlinedTextField(value = emoji, onValueChange = { emoji = it }, label = { Text("Emoji") }, modifier = Modifier.weight(0.3f))
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, modifier = Modifier.weight(0.7f))
            }
            TextButton(onClick = { if (name.isNotBlank()) { onAdd(DietFood(name = name, emoji = emoji)); name = "" } }) { Text("添加") } }
            items(foods) { f -> Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text("${f.emoji} ${f.name}", Modifier.weight(1f))
                TextButton(onClick = { onDelete(f) }) { Text("删除", color = Color.Red) }
            } }
        } },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } })
}
