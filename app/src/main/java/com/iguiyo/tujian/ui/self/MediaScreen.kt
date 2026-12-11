package com.iguiyo.tujian.ui.self

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Alignment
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.data.db.entity.MediaIdea
import com.iguiyo.tujian.data.db.entity.MediaIncome
import com.iguiyo.tujian.data.db.entity.MediaVideo
import com.iguiyo.tujian.ui.components.ChartPoint
import com.iguiyo.tujian.ui.components.MiniLineChart
import com.iguiyo.tujian.ui.components.SectionCard
import com.iguiyo.tujian.util.DateUtils
import kotlinx.coroutines.launch

private data class MediaTab(val key: String, val label: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaScreen(navController: NavHostController) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("idea") }
    var showAdd by remember { mutableStateOf(false) }
    var platform by remember { mutableStateOf("b站") }

    val ideas by AppGraph.database.selfDao().mediaIdeas().collectAsStateWithLifecycle(initialValue = emptyList())
    val videos by AppGraph.database.selfDao().mediaVideos().collectAsStateWithLifecycle(initialValue = emptyList())
    val incomes by AppGraph.database.selfDao().mediaIncomes().collectAsStateWithLifecycle(initialValue = emptyList())

    val totalViews = videos.sumOf { it.views }
    val totalIncome = incomes.filter { it.received }.sumOf { it.amount }
    val monthStart = DateUtils.startOfMonth(DateUtils.startOfToday())
    val monthIncome = incomes.filter { it.date >= monthStart && it.received }.sumOf { it.amount }

    val tabs = listOf(
        MediaTab("idea", "选题灵感"),
        MediaTab("video", "视频数据"),
        MediaTab("income", "收益记录")
    )

    // 近 14 天趋势（跟随当前平台筛选）
    val trendDates = remember { DateUtils.lastDays(DateUtils.startOfToday(), 14) }
    val platformVideos = videos.filter { it.platform == platform }
    val platformIncomes = incomes.filter { it.platform == platform }
    val videoPoints = trendDates.map { date ->
        val dayVideos = platformVideos.filter { DateUtils.startOfDay(it.publishDate) == date }
        ChartPoint(
            date = date,
            value = dayVideos.size.toFloat(),
            title = DateUtils.formatDate(date),
            detail = if (dayVideos.isEmpty()) {
                "当日未发布视频"
            } else {
                buildString {
                    append("发布：${dayVideos.size} 条\n")
                    dayVideos.forEach { video ->
                        append("\n· ${video.title}\n　播放 ${video.views} · 点赞 ${video.likes} · 收藏 ${video.collects} · 评论 ${video.comments}")
                    }
                }
            }
        )
    }
    val incomePoints = trendDates.map { date ->
        val dayIncomes = platformIncomes.filter { DateUtils.startOfDay(it.date) == date }
        val amount = dayIncomes.sumOf { it.amount }
        ChartPoint(
            date = date,
            value = amount.toFloat(),
            title = DateUtils.formatDate(date),
            detail = if (dayIncomes.isEmpty()) {
                "当日无收益记录"
            } else {
                buildString {
                    append("合计：¥${"%.2f".format(amount)}\n")
                    dayIncomes.forEach { income ->
                        append("\n· ${income.item.ifBlank { "收益" }}　¥${"%.2f".format(income.amount)}")
                        append(if (income.received) "（已收）" else "（未收）")
                    }
                }
            }
        )
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("🎬 自媒体") }, navigationIcon = {
            IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
        }, actions = {
            Row {
                listOf("b站","抖音").forEach { p ->
                    FilterChip(selected = platform == p, onClick = { platform = p }, label = { Text(p) }, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
            IconButton(onClick = { showAdd = true }) { Icon(Icons.Filled.Add, contentDescription = "添加") }
        }) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                Card(Modifier.weight(1f)) { Column(Modifier.padding(12.dp)) { Text("总播放", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text("$totalViews", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall) } }
                Spacer(Modifier.padding(4.dp))
                Card(Modifier.weight(1f)) { Column(Modifier.padding(12.dp)) { Text("已收收益", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text("¥$totalIncome", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall) } }
                Spacer(Modifier.padding(4.dp))
                Card(Modifier.weight(1f)) { Column(Modifier.padding(12.dp)) { Text("本月", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text("¥$monthIncome", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall, color = Color(0xFF2E7D32)) } }
            }
            TabRow(selectedTabIndex = tabs.indexOfFirst { it.key == tab }) {
                tabs.forEach { t -> Tab(selected = tab == t.key, onClick = { tab = t.key }, text = { Text(t.label) }) }
            }
            when (tab) {
                "idea" -> LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ideas.filter { it.platform == platform }) { i ->
                        Card {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Row {
                                        Text(i.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                        Text(i.status, color = when(i.status){"已用"->Color(0xFF2E7D32);"放弃"->Color.Gray;else->Color.Unspecified}.let { Color(it.value.toInt()) })
                                    }
                                    Text("${i.platform} · ${i.genre}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (i.note.isNotBlank()) Text(i.note, style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = { scope.launch { AppGraph.database.selfDao().deleteMediaIdea(i) } }) { Icon(Icons.Filled.Delete, contentDescription = null, tint = Color.Red) }
                            }
                        }
                    }
                }
                "video" -> LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        SectionCard(title = "趋势 · 近 14 天发布数") {
                            MiniLineChart(
                                points = videoPoints,
                                height = 150.dp,
                                lineColor = Color(0xFF8E24AA)
                            )
                        }
                    }
                    items(videos.filter { it.platform == platform }) { v ->
                        Card {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(v.title, fontWeight = FontWeight.Bold)
                                    Row {
                                        Text("▶️ ${v.views}", Modifier.weight(1f))
                                        Text("👍 ${v.likes}", Modifier.weight(1f))
                                        Text("⭐ ${v.collects}", Modifier.weight(1f))
                                        Text("💬 ${v.comments}", Modifier.weight(1f))
                                    }
                                    Text(DateUtils.formatDate(v.publishDate), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { scope.launch { AppGraph.database.selfDao().deleteMediaVideo(v) } }) { Icon(Icons.Filled.Delete, contentDescription = null, tint = Color.Red) }
                            }
                        }
                    }
                }
                "income" -> LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        SectionCard(title = "趋势 · 近 14 天收益（元）") {
                            MiniLineChart(
                                points = incomePoints,
                                height = 150.dp,
                                lineColor = Color(0xFF2E7D32)
                            )
                        }
                    }
                    items(incomes.filter { it.platform == platform }) { i ->
                        Card {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(i.item.ifBlank { "收益" }, fontWeight = FontWeight.Bold)
                                    Text(DateUtils.formatDate(i.date), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("¥${"%.2f".format(i.amount)}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                TextButton(onClick = { scope.launch { AppGraph.database.selfDao().upsertMediaIncome(i.copy(received = !i.received)) } }) {
                                    Text(if (i.received) "已收" else "未收", color = if (i.received) Color(0xFF2E7D32) else Color.Gray)
                                }
                                IconButton(onClick = { scope.launch { AppGraph.database.selfDao().deleteMediaIncome(i) } }) { Icon(Icons.Filled.Delete, contentDescription = null, tint = Color.Red) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) MediaAddDialog(tab, platform, { showAdd = false }) { item ->
        scope.launch {
            when (item) {
                is MediaIdea -> AppGraph.database.selfDao().upsertMediaIdea(item)
                is MediaVideo -> AppGraph.database.selfDao().upsertMediaVideo(item)
                is MediaIncome -> AppGraph.database.selfDao().upsertMediaIncome(item)
            }
        }; showAdd = false
    }
}

@Composable private fun MediaAddDialog(tab: String, platform: String, onDismiss: () -> Unit, onSave: (Any) -> Unit) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("待用") }
    var note by remember { mutableStateOf("") }
    var views by remember { mutableStateOf("") }
    var likes by remember { mutableStateOf("") }
    var collects by remember { mutableStateOf("") }
    var comments by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var itemName by remember { mutableStateOf("") }

    AlertDialog(onDismissRequest = onDismiss, title = { Text(when(tab){"idea"->"选题灵感";"video"->"视频数据";"income"->"收益记录";else->"添加"}) },
        text = { Column {
            if (tab == "idea") {
                OutlinedTextField(title, { title = it }, label = { Text("标题") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(genre, { genre = it }, label = { Text("类型（生活/知识/游戏）") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(note, { note = it }, label = { Text("备注") }, modifier = Modifier.fillMaxWidth())
            } else if (tab == "video") {
                OutlinedTextField(title, { title = it }, label = { Text("视频标题") }, modifier = Modifier.fillMaxWidth())
                Row { OutlinedTextField(views, { views = it }, label = { Text("播放") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(likes, { likes = it }, label = { Text("点赞") }, modifier = Modifier.weight(1f)) }
                Row { OutlinedTextField(collects, { collects = it }, label = { Text("收藏") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(comments, { comments = it }, label = { Text("评论") }, modifier = Modifier.weight(1f)) }
            } else {
                OutlinedTextField(itemName, { itemName = it }, label = { Text("项目名称") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(amount, { amount = it }, label = { Text("金额") }, modifier = Modifier.fillMaxWidth())
            }
        } },
        confirmButton = { TextButton(onClick = {
            when (tab) {
                "idea" -> onSave(MediaIdea(title = title.ifBlank { "未命名" }, platform = platform, genre = genre, status = status, note = note))
                "video" -> onSave(MediaVideo(title = title.ifBlank { "未命名" }, platform = platform,
                    views = views.toIntOrNull() ?: 0, likes = likes.toIntOrNull() ?: 0,
                    collects = collects.toIntOrNull() ?: 0, comments = comments.toIntOrNull() ?: 0))
                "income" -> onSave(MediaIncome(date = DateUtils.startOfToday(), platform = platform,
                    item = itemName, amount = amount.toDoubleOrNull() ?: 0.0))
            }
        }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}
