package com.iguiyo.tujian.ui.self

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.data.db.entity.GameItem
import com.iguiyo.tujian.data.db.entity.GameRecord
import com.iguiyo.tujian.ui.components.ChartPoint
import com.iguiyo.tujian.ui.components.DatePickerDialogCompat
import com.iguiyo.tujian.ui.components.MediaAttachField
import com.iguiyo.tujian.ui.components.MediaThumbRow
import com.iguiyo.tujian.ui.components.MiniLineChart
import com.iguiyo.tujian.ui.components.deleteAttachments
import com.iguiyo.tujian.ui.components.PendingDeleteDialog
import com.iguiyo.tujian.ui.components.SectionCard
import com.iguiyo.tujian.ui.theme.ThemedCard
import com.iguiyo.tujian.ui.theme.styleTokens
import com.iguiyo.tujian.util.DateUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(navController: NavHostController) {
    val scope = rememberCoroutineScope()
    val games by AppGraph.database.selfDao().games().collectAsStateWithLifecycle(initialValue = emptyList())
    var showAddGame by remember { mutableStateOf(false) }
    var editingGame by remember { mutableStateOf<GameItem?>(null) }
    var selectedGame by remember { mutableStateOf<GameItem?>(null) }
    var confirmDelete by remember { mutableStateOf<GameItem?>(null) }

    // 本周汇总
    val weekStart = DateUtils.startOfWeek(DateUtils.startOfToday())
    val weekEnd = weekStart + 7*86400000
    val allRecords by AppGraph.database.selfDao().gameRecordsBetween(weekStart, weekEnd).collectAsStateWithLifecycle(initialValue = emptyList())
    val weekTotalMin = allRecords.sumOf { it.durationMin }
    val weekTotalHr = weekTotalMin / 60.0

    // 每游戏占比
    val gameStats = games.map { g ->
        g to allRecords.filter { it.gameId == g.id }.sumOf { it.durationMin }
    }.sortedByDescending { it.second }

    // 近 7 天每日时长趋势
    val selfDao = remember { AppGraph.database.selfDao() }
    val trendDates = remember { DateUtils.lastDays(DateUtils.startOfToday(), 7) }
    val trendRecords by remember {
        selfDao.gameRecordsBetween(trendDates.first(), DateUtils.addDays(trendDates.last(), 1) - 1)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val gameNames = remember(games) { games.associate { it.id to "${it.emoji} ${it.name}" } }
    val trendPoints = trendDates.map { date ->
        val dateRecords = trendRecords.filter { DateUtils.startOfDay(it.date) == date }
        val minutes = dateRecords.sumOf { it.durationMin }
        ChartPoint(
            date = date,
            value = minutes.toFloat(),
            title = DateUtils.formatDate(date),
            detail = if (dateRecords.isEmpty()) {
                "当日无游戏记录"
            } else {
                buildString {
                    append("合计：$minutes 分钟\n")
                    dateRecords.forEach { record ->
                        append("\n· ${gameNames[record.gameId] ?: "未知游戏"}　${record.durationMin} 分钟")
                        if (record.note.isNotBlank()) append("（${record.note}）")
                    }
                }
            }
        )
    }

    selectedGame?.let { game ->
        GameDetailScreen(game = game, onBack = { selectedGame = null }, onEdit = { editingGame = game; selectedGame = null })
        return
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("🎮 游戏娱乐") }, navigationIcon = {
            IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
        }, actions = {
            IconButton(onClick = { showAddGame = true }) { Icon(Icons.Filled.Add, contentDescription = "添加游戏") }
        }) }
    ) { padding ->
        // 整页一个 LazyColumn：汇总、趋势、列表一起滚动（与「健身打卡」一致）
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ThemedCard(contentPadding = PaddingValues(0.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text("本周游戏时长", style = MaterialTheme.typography.labelMedium, color = styleTokens().body)
                        Text("${"%.1f".format(weekTotalHr)} 小时 ($weekTotalMin 分钟)", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }
            item {
                SectionCard(title = "趋势 · 近 7 天时长（分钟）") {
                    MiniLineChart(
                        points = trendPoints,
                        height = 150.dp,
                        lineColor = Color(0xFF6D4C41)
                    )
                }
            }
            item {
                Text("游戏列表", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(gameStats) { (game, mins) ->
                val pct = if (weekTotalMin > 0) mins * 100.0 / weekTotalMin else 0.0
                ThemedCard(
                    contentPadding = PaddingValues(0.dp),
                    onClick = { selectedGame = game }
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(game.emoji, Modifier.padding(end = 6.dp))
                            Text(game.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text("${mins}分钟 · ${"%.0f".format(pct)}%", style = MaterialTheme.typography.labelSmall, color = styleTokens().body)
                            IconButton(onClick = { editingGame = game }) { Icon(Icons.Filled.Edit, contentDescription = "编辑", Modifier.size(20.dp)) }
                            IconButton(onClick = { confirmDelete = game }) { Icon(Icons.Filled.Delete, contentDescription = "删除", Modifier.size(20.dp), tint = Color.Red) }
                        }
                        Box(Modifier.fillMaxWidth().height(4.dp).background(Color.LightGray, RoundedCornerShape(2.dp))) {
                            Box(
                                Modifier.fillMaxWidth((pct.coerceIn(0.0, 100.0) / 100.0).toFloat()).height(4.dp)
                                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                            )
                        }
                    }
                }
            }
            if (games.isEmpty()) {
                item {
                    Text("还没有游戏，点右上角 + 添加", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    if (showAddGame) GameAddDialog({ showAddGame = false }) { scope.launch { AppGraph.database.selfDao().upsertGame(it); showAddGame = false } }
    editingGame?.let { g ->
        GameEditDialog(g, { editingGame = null }) { scope.launch { AppGraph.database.selfDao().upsertGame(it); editingGame = null } }
    }
    confirmDelete?.let { g ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("删除游戏？") },
            text = { Text("删除后，该游戏的所有游玩记录也会一起删除。确定吗？") },
            confirmButton = { TextButton(onClick = { scope.launch { AppGraph.database.selfDao().deleteGame(g); confirmDelete = null } }) { Text("删除", color = Color.Red) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("取消") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GameDetailScreen(game: GameItem, onBack: () -> Unit, onEdit: () -> Unit) {
    val scope = rememberCoroutineScope()
    val today = DateUtils.startOfToday()
    val weekStart = DateUtils.startOfWeek(today)
    val weekEnd = weekStart + 7*86400000
    val monthStart = today - 30*86400000L
    var showAddRecord by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<GameRecord?>(null) }
    var pendingDelete by remember { mutableStateOf<(() -> Unit)?>(null) }

    val records by AppGraph.database.selfDao().gameRecordsOf(game.id).collectAsStateWithLifecycle(initialValue = emptyList())
    val weekRecords by AppGraph.database.selfDao().gameRecordsBetween(weekStart, weekEnd).collectAsStateWithLifecycle(initialValue = emptyList())
    val weekMin = weekRecords.filter { it.gameId == game.id }.sumOf { it.durationMin }
    val monthMin = records.filter { it.date >= monthStart }.sumOf { it.durationMin }

    Scaffold(
        topBar = { TopAppBar(title = { Text("${game.emoji} ${game.name}") }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
        }, actions = {
            IconButton(onClick = { showAddRecord = true }) { Icon(Icons.Filled.Add, contentDescription = "加记录") }
            IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "编辑游戏") }
        }) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemedCard(Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Text("本周", style = MaterialTheme.typography.labelSmall, color = styleTokens().body)
                            Text("$weekMin 分钟", fontWeight = FontWeight.Bold)
                        }
                    }
                    ThemedCard(Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Text("近30天", style = MaterialTheme.typography.labelSmall, color = styleTokens().body)
                            Text("$monthMin 分钟", fontWeight = FontWeight.Bold)
                        }
                    }
                    ThemedCard(Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Text("总记录", style = MaterialTheme.typography.labelSmall, color = styleTokens().body)
                            Text("${records.size}", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            item {
                Text("游玩记录", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(records) { r ->
                ThemedCard(contentPadding = PaddingValues(0.dp)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(DateUtils.formatDate(r.date), style = MaterialTheme.typography.labelSmall, color = styleTokens().body)
                            Text("${r.durationMin} 分钟", fontWeight = FontWeight.Medium)
                            if (r.note.isNotBlank()) Text(r.note, style = MaterialTheme.typography.bodySmall, color = styleTokens().body)
                            MediaThumbRow(
                                imagePath = r.imagePath,
                                videoPath = r.videoPath,
                                modifier = Modifier.padding(top = 6.dp),
                                size = 56.dp
                            )
                        }
                        IconButton(onClick = { editingRecord = r }) { Icon(Icons.Filled.Edit, contentDescription = "编辑", Modifier.size(20.dp)) }
                        IconButton(onClick = { pendingDelete = { scope.launch { deleteAttachments(AppGraph.appContext, r.imagePath, r.videoPath); AppGraph.database.selfDao().deleteGameRecord(r) } } }) { Icon(Icons.Filled.Delete, contentDescription = "删除", Modifier.size(20.dp), tint = Color.Red) }
                    }
                }
            }
            if (records.isEmpty()) {
                item { Text("还没有记录，点右上角 + 添加", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }

    if (showAddRecord) GameRecordAddDialog(game.id, null, { showAddRecord = false }) { scope.launch { AppGraph.database.selfDao().upsertGameRecord(it); showAddRecord = false } }
    editingRecord?.let { r -> GameRecordAddDialog(game.id, r, { editingRecord = null }) { scope.launch { AppGraph.database.selfDao().upsertGameRecord(it); editingRecord = null } } }

    PendingDeleteDialog(pendingDelete, { pendingDelete = null }, "删除后无法恢复，确定删除这条游戏记录吗？")
}

@Composable private fun GameAddDialog(onDismiss: () -> Unit, onSave: (GameItem) -> Unit) {
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("🎮") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("添加游戏") },
        text = { Column {
            OutlinedTextField(value = emoji, onValueChange = { emoji = it }, label = { Text("Emoji") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("游戏名") }, modifier = Modifier.fillMaxWidth())
        } },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onSave(GameItem(name = name, emoji = emoji)) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable private fun GameEditDialog(game: GameItem, onDismiss: () -> Unit, onSave: (GameItem) -> Unit) {
    var name by remember { mutableStateOf(game.name) }
    var emoji by remember { mutableStateOf(game.emoji) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("编辑游戏") },
        text = { Column {
            OutlinedTextField(value = emoji, onValueChange = { emoji = it }, label = { Text("Emoji") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("游戏名") }, modifier = Modifier.fillMaxWidth())
        } },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onSave(game.copy(name = name, emoji = emoji)) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable private fun GameRecordAddDialog(gameId: Long, initial: GameRecord?, onDismiss: () -> Unit, onSave: (GameRecord) -> Unit) {
    var duration by remember { mutableStateOf(initial?.durationMin?.toString() ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var imagePath by remember { mutableStateOf(initial?.imagePath) }
    var videoPath by remember { mutableStateOf(initial?.videoPath) }
    var date by remember { mutableStateOf(DateUtils.startOfDay(initial?.date ?: DateUtils.startOfToday())) }
    var showDatePicker by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (initial == null) "添加游玩记录" else "编辑游玩记录") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            OutlinedTextField(value = duration, onValueChange = { duration = it }, label = { Text("时长（分钟）") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("备注（段位/结果/感受等）") }, modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 6)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("日期：${DateUtils.formatDate(date)}", modifier = Modifier.weight(1f))
                TextButton(onClick = { showDatePicker = true }) { Text("更改") }
            }
            MediaAttachField(
                imagePath = imagePath,
                videoPath = videoPath,
                onImageChange = { imagePath = it },
                onVideoChange = { videoPath = it }
            )
        } },
        confirmButton = { TextButton(onClick = {
            onSave(GameRecord(id = initial?.id ?: 0, gameId = gameId, date = date, durationMin = duration.toIntOrNull() ?: 0, note = note, imagePath = imagePath, videoPath = videoPath))
        }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
    if (showDatePicker) DatePickerDialogCompat(initialMillis = date, onSelect = { date = DateUtils.startOfDay(it); showDatePicker = false }, onDismiss = { showDatePicker = false })
}
