package com.iguiyo.tujian.ui.self

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.data.db.entity.GameItem
import com.iguiyo.tujian.data.db.entity.GameRecord
import com.iguiyo.tujian.util.DateUtils
import kotlinx.coroutines.launch

private val PRESET_GAMES = listOf(
    "三角洲行动" to "🎯",
    "永劫无间" to "⚔️",
    "王者荣耀" to "👑",
    "第五人格" to "🎭",
    "燕云十六声" to "🏯"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(navController: NavHostController) {
    val scope = rememberCoroutineScope()
    val games by AppGraph.database.selfDao().games().collectAsStateWithLifecycle(initialValue = emptyList())
    var showAddGame by remember { mutableStateOf(false) }
    var showAddRecord by remember { mutableStateOf<Long?>(null) }
    var seeded by remember { mutableStateOf(false) }

    // ★ 预置游戏初始化（仅在确认 DB 没数据时执行一次）
    // 用 seeded state 防止 LaunchedEffect Unit 每次 recomposition 都触发
    LaunchedEffect(games, seeded) {
        if (!seeded) {
            // 真正检查 DB 是否有预置名（防止 initialValue emptyList 导致误判）
            val existingNames = games.map { it.name }.toSet()
            val needInsert = PRESET_GAMES.filter { it.first !in existingNames }
            if (needInsert.isNotEmpty()) {
                needInsert.forEach { (name, emoji) ->
                    AppGraph.database.selfDao().upsertGame(GameItem(name = name, emoji = emoji))
                }
            }
            seeded = true
        }
    }

    // 本周时长
    val weekStart = DateUtils.startOfWeek(DateUtils.startOfToday())
    val weekEnd = weekStart + 7*86400000
    val records by AppGraph.database.selfDao().gameRecordsBetween(weekStart, weekEnd).collectAsStateWithLifecycle(initialValue = emptyList())
    val weekTotalMin = records.sumOf { it.durationMin }
    val weekTotalHr = weekTotalMin / 60.0

    // 每游戏时长占比
    val gameStats = games.map { g ->
        val mins = records.filter { it.gameId == g.id }.sumOf { it.durationMin }
        g to mins
    }.sortedByDescending { it.second }

    Scaffold(
        topBar = { TopAppBar(title = { Text("🎮 游戏娱乐") }, navigationIcon = {
            IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
        }, actions = {
            IconButton(onClick = { showAddGame = true }) { Icon(Icons.Filled.Add, contentDescription = "添加游戏") }
        }) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            // 本周汇总
            Card {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("本周游戏时长", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${"%.1f".format(weekTotalHr)} 小时 ($weekTotalMin 分钟)", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("游戏列表", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(gameStats) { (game, mins) ->
                    val pct = if (weekTotalMin > 0) mins * 100.0 / weekTotalMin else 0.0
                    Card {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(game.emoji, Modifier.padding(end = 6.dp))
                                Text(game.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Text("${mins}分钟 · ${"%.0f".format(pct)}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                IconButton(onClick = { showAddRecord = game.id }) { Icon(Icons.Filled.Add, contentDescription = "加记录") }
                                IconButton(onClick = { scope.launch { AppGraph.database.selfDao().deleteGame(game) } }) { Icon(Icons.Filled.Delete, contentDescription = null) }
                            }
                            // 简单条形
                            androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(4.dp).background(androidx.compose.ui.graphics.Color.LightGray, androidx.compose.foundation.shape.RoundedCornerShape(2.dp))) {
                                androidx.compose.foundation.layout.Box(
                                    Modifier.fillMaxWidth((pct.coerceIn(0.0, 100.0) / 100.0).toFloat()).height(4.dp)
                                        .background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.RoundedCornerShape(2.dp))
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddGame) GameAddDialog({ showAddGame = false }) { scope.launch { AppGraph.database.selfDao().upsertGame(it); showAddGame = false } }
    showAddRecord?.let { gid ->
        GameRecordAddDialog(gid, { showAddRecord = null }) { scope.launch { AppGraph.database.selfDao().upsertGameRecord(it); showAddRecord = null } }
    }
}

@Composable private fun GameAddDialog(onDismiss: () -> Unit, onSave: (GameItem) -> Unit) {
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("🎮") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("添加游戏") },
        text = { Column {
            OutlinedTextField(emoji, { emoji = it }, label = { Text("Emoji") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(name, { name = it }, label = { Text("游戏名") }, modifier = Modifier.fillMaxWidth())
        } },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onSave(GameItem(name = name, emoji = emoji)) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable private fun GameRecordAddDialog(gameId: Long, onDismiss: () -> Unit, onSave: (GameRecord) -> Unit) {
    var duration by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("添加游玩记录") },
        text = { Column {
            OutlinedTextField(duration, { duration = it }, label = { Text("时长（分钟）") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(note, { note = it }, label = { Text("备注（段位/结果等）") }, modifier = Modifier.fillMaxWidth())
        } },
        confirmButton = { TextButton(onClick = {
            onSave(GameRecord(gameId = gameId, date = DateUtils.startOfToday(), durationMin = duration.toIntOrNull() ?: 0, note = note))
        }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}
