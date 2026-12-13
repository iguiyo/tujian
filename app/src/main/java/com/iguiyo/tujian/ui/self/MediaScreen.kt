package com.iguiyo.tujian.ui.self

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Alignment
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import com.iguiyo.tujian.ui.components.MultiLineChart
import com.iguiyo.tujian.ui.components.MediaAttachField
import com.iguiyo.tujian.ui.components.MediaThumbRow
import com.iguiyo.tujian.ui.components.ChartColors
import com.iguiyo.tujian.ui.components.ChartSeries
import com.iguiyo.tujian.ui.components.SeriesRow
import com.iguiyo.tujian.ui.components.aggregateSeries
import com.iguiyo.tujian.ui.components.deleteAttachments
import com.iguiyo.tujian.ui.components.PendingDeleteDialog
import com.iguiyo.tujian.ui.components.DatePickerDialogCompat
import com.iguiyo.tujian.ui.components.SectionCard
import com.iguiyo.tujian.ui.components.themedAccent
import com.iguiyo.tujian.ui.theme.ThemedCard
import com.iguiyo.tujian.ui.theme.styleTokens
import com.iguiyo.tujian.util.DateUtils
import kotlinx.coroutines.launch

private data class MediaTab(val key: String, val label: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaScreen(navController: NavHostController) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("idea") }
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Any?>(null) }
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
    // 视频数据：每条折线是一个视频，只在「发布时间点」显示该视频当时的播放量（不是累计曲线）
    val videoSeries = platformVideos
        .filter { DateUtils.startOfDay(it.publishDate) >= trendDates.first() }
        .sortedByDescending { it.views }
        .take(6)
        .mapIndexed { index, video ->
            val publishDay = DateUtils.startOfDay(video.publishDate)
            ChartSeries(
                name = video.title,
                values = trendDates.map { date -> if (date == publishDay) video.views.toFloat() else 0f },
                color = ChartColors[index % ChartColors.size],
                details = trendDates.map { date ->
                    if (date == publishDay) {
                        "播放 ${video.views} · 点赞 ${video.likes} · 收藏 ${video.collects} · 评论 ${video.comments}"
                    } else {
                        ""
                    }
                }
            )
        }
    // 收益记录：每条折线是一个收益条目（视频/项目）
    val incomeSeries = aggregateSeries(
        dates = trendDates,
        rows = platformIncomes.map { income ->
            SeriesRow(
                date = DateUtils.startOfDay(income.date),
                group = income.item.ifBlank { "未标注" },
                value = income.amount.toFloat()
            )
        }
    )

    var pendingDelete by remember { mutableStateOf<(() -> Unit)?>(null) }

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
            // 页签固定在顶部，其余内容（统计卡 + 列表 + 趋势）统一放进一个 LazyColumn 里整体滚动
            TabRow(selectedTabIndex = tabs.indexOfFirst { it.key == tab }) {
                tabs.forEach { t -> Tab(selected = tab == t.key, onClick = { tab = t.key }, text = { Text(t.label) }) }
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemedCard(Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Column(Modifier.padding(12.dp)) { Text("总播放", style = MaterialTheme.typography.labelSmall, color = styleTokens().body); Text("$totalViews", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall) } }
                        ThemedCard(Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Column(Modifier.padding(12.dp)) { Text("已收收益", style = MaterialTheme.typography.labelSmall, color = styleTokens().body); Text("¥$totalIncome", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall) } }
                        ThemedCard(Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Column(Modifier.padding(12.dp)) { Text("本月", style = MaterialTheme.typography.labelSmall, color = styleTokens().body); Text("¥$monthIncome", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall, color = themedAccent(Color(0xFF2E7D32))) } }
                    }
                }
                when (tab) {
                    "idea" -> items(ideas.filter { it.platform == platform }) { i ->
                        ThemedCard(contentPadding = PaddingValues(0.dp), onClick = { editing = i }) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Row {
                                        Text(i.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                        Text(i.status, color = when(i.status){"已用"->themedAccent(Color(0xFF2E7D32));"放弃"->styleTokens().body;else->Color.Unspecified})
                                    }
                                    Text("${i.platform} · ${i.genre}", style = MaterialTheme.typography.labelSmall, color = styleTokens().body)
                                    if (i.note.isNotBlank()) Text(i.note, style = MaterialTheme.typography.bodySmall)
                                    MediaThumbRow(
                                        imagePath = i.imagePath,
                                        videoPath = i.videoPath,
                                        modifier = Modifier.padding(top = 6.dp),
                                        size = 56.dp
                                    )
                                }
                                IconButton(onClick = { pendingDelete = { scope.launch { deleteAttachments(AppGraph.appContext, i.imagePath, i.videoPath); AppGraph.database.selfDao().deleteMediaIdea(i) } } }) { Icon(Icons.Filled.Delete, contentDescription = null, tint = Color.Red) }
                            }
                        }
                    }
                    "video" -> {
                        item {
                            SectionCard(title = "趋势 · 各视频发布当日播放量（近 14 天）") {
                                MultiLineChart(
                                    dates = trendDates,
                                    series = videoSeries,
                                    height = 150.dp,
                                    exportName = "自媒体_视频播放"
                                )
                            }
                        }
                        items(videos.filter { it.platform == platform }) { v ->
                            ThemedCard(contentPadding = PaddingValues(0.dp), onClick = { editing = v }) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(v.title, fontWeight = FontWeight.Bold)
                                        Row {
                                            Text("▶️ ${v.views}", Modifier.weight(1f))
                                            Text("👍 ${v.likes}", Modifier.weight(1f))
                                            Text("⭐ ${v.collects}", Modifier.weight(1f))
                                            Text("💬 ${v.comments}", Modifier.weight(1f))
                                        }
                                        Text(DateUtils.formatDate(v.publishDate), style = MaterialTheme.typography.labelSmall, color = styleTokens().body)
                                        MediaThumbRow(
                                            imagePath = v.imagePath,
                                            videoPath = v.videoPath,
                                            modifier = Modifier.padding(top = 6.dp),
                                            size = 56.dp
                                        )
                                    }
                                    IconButton(onClick = { pendingDelete = { scope.launch { deleteAttachments(AppGraph.appContext, v.imagePath, v.videoPath); AppGraph.database.selfDao().deleteMediaVideo(v) } } }) { Icon(Icons.Filled.Delete, contentDescription = null, tint = Color.Red) }
                                }
                            }
                        }
                    }
                    "income" -> {
                        item {
                            SectionCard(title = "趋势 · 各视频/项目收益（近 14 天）") {
                                MultiLineChart(
                                    dates = trendDates,
                                    series = incomeSeries,
                                    height = 150.dp,
                                    unit = " 元",
                                    exportName = "自媒体_收益"
                                )
                            }
                        }
                        items(incomes.filter { it.platform == platform }) { i ->
                            ThemedCard(contentPadding = PaddingValues(0.dp), onClick = { editing = i }) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(i.item.ifBlank { "收益" }, fontWeight = FontWeight.Bold)
                                        Text(DateUtils.formatDate(i.date), style = MaterialTheme.typography.labelSmall, color = styleTokens().body)
                                    }
                                    Text("¥${"%.2f".format(i.amount)}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    TextButton(onClick = { scope.launch { AppGraph.database.selfDao().upsertMediaIncome(i.copy(received = !i.received)) } }) {
                                        Text(if (i.received) "已收" else "未收", color = if (i.received) themedAccent(Color(0xFF2E7D32)) else styleTokens().body)
                                    }
                                    IconButton(onClick = { scope.launch { AppGraph.database.selfDao().deleteMediaIncome(i) } }) { Icon(Icons.Filled.Delete, contentDescription = null, tint = Color.Red) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd || editing != null) MediaAddDialog(tab, platform, editing, { showAdd = false; editing = null }) { item ->
        scope.launch {
            when (item) {
                is MediaIdea -> AppGraph.database.selfDao().upsertMediaIdea(item)
                is MediaVideo -> AppGraph.database.selfDao().upsertMediaVideo(item)
                is MediaIncome -> AppGraph.database.selfDao().upsertMediaIncome(item)
            }
        }; showAdd = false; editing = null
    }

    PendingDeleteDialog(pendingDelete, { pendingDelete = null }, "删除后无法恢复，确定删除这条记录吗？")
}

@Composable private fun MediaAddDialog(
    tab: String,
    platform: String,
    editing: Any?,
    onDismiss: () -> Unit,
    onSave: (Any) -> Unit
) {
    val isEdit = editing != null
    val label = when (tab) { "idea" -> "选题灵感"; "video" -> "视频数据"; "income" -> "收益记录"; else -> "" }
    val idea = editing as? MediaIdea
    val video = editing as? MediaVideo
    val income = editing as? MediaIncome

    var title by remember { mutableStateOf(idea?.title ?: video?.title ?: "") }
    var genre by remember { mutableStateOf(idea?.genre ?: "") }
    var status by remember { mutableStateOf(idea?.status ?: "待用") }
    var note by remember { mutableStateOf(idea?.note ?: "") }
    var views by remember { mutableStateOf(video?.views?.toString() ?: "") }
    var likes by remember { mutableStateOf(video?.likes?.toString() ?: "") }
    var collects by remember { mutableStateOf(video?.collects?.toString() ?: "") }
    var comments by remember { mutableStateOf(video?.comments?.toString() ?: "") }
    var amount by remember {
        mutableStateOf(if (income != null && income.amount != 0.0) income.amount.toString() else "")
    }
    var itemName by remember { mutableStateOf(income?.item ?: "") }
    var received by remember { mutableStateOf(income?.received ?: false) }
    var imagePath by remember { mutableStateOf(idea?.imagePath ?: video?.imagePath) }
    var videoPath by remember { mutableStateOf(idea?.videoPath ?: video?.videoPath) }
    var publishDate by remember { mutableStateOf(DateUtils.startOfDay(video?.publishDate ?: DateUtils.startOfToday())) }
    var incomeDate by remember { mutableStateOf(DateUtils.startOfDay(income?.date ?: DateUtils.startOfToday())) }
    var showVideoDatePicker by remember { mutableStateOf(false) }
    var showIncomeDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${if (isEdit) "编辑" else "添加"} $label") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (tab == "idea") {
                    OutlinedTextField(title, { title = it }, label = { Text("标题") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(genre, { genre = it }, label = { Text("类型（生活/知识/游戏）") }, modifier = Modifier.fillMaxWidth())
                    Text("状态", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("待用", "已用", "放弃").forEach { s ->
                            FilterChip(selected = status == s, onClick = { status = s }, label = { Text(s) })
                        }
                    }
                    OutlinedTextField(note, { note = it }, label = { Text("备注") }, modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 6)
                } else if (tab == "video") {
                    OutlinedTextField(title, { title = it }, label = { Text("视频标题") }, modifier = Modifier.fillMaxWidth())
                    Row {
                        OutlinedTextField(views, { views = it }, label = { Text("播放") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(likes, { likes = it }, label = { Text("点赞") }, modifier = Modifier.weight(1f))
                    }
                    Row {
                        OutlinedTextField(collects, { collects = it }, label = { Text("收藏") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(comments, { comments = it }, label = { Text("评论") }, modifier = Modifier.weight(1f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("发布日期：${DateUtils.formatDate(publishDate)}", modifier = Modifier.weight(1f))
                        TextButton(onClick = { showVideoDatePicker = true }) { Text("更改") }
                    }
                } else {
                    OutlinedTextField(itemName, { itemName = it }, label = { Text("项目名称") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        amount, { amount = it },
                        label = { Text("金额") },
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("日期：${DateUtils.formatDate(incomeDate)}", modifier = Modifier.weight(1f))
                        TextButton(onClick = { showIncomeDatePicker = true }) { Text("更改") }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("已收到款", modifier = Modifier.weight(1f))
                        Switch(checked = received, onCheckedChange = { received = it })
                    }
                }
                if (tab != "income") {
                    MediaAttachField(
                        imagePath = imagePath,
                        videoPath = videoPath,
                        onImageChange = { imagePath = it },
                        onVideoChange = { videoPath = it }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when (tab) {
                    "idea" -> {
                        val base = idea ?: MediaIdea(title = title.ifBlank { "未命名" }, platform = platform)
                        onSave(base.copy(title = title.ifBlank { "未命名" }, platform = base.platform, genre = genre, status = status, note = note, imagePath = imagePath, videoPath = videoPath))
                    }
                    "video" -> {
                        val base = video ?: MediaVideo(title = title.ifBlank { "未命名" }, platform = platform)
                        onSave(
                            base.copy(
                                title = title.ifBlank { "未命名" }, platform = base.platform,
                                publishDate = publishDate,
                                views = views.toIntOrNull() ?: 0, likes = likes.toIntOrNull() ?: 0,
                                collects = collects.toIntOrNull() ?: 0, comments = comments.toIntOrNull() ?: 0,
                                imagePath = imagePath, videoPath = videoPath
                            )
                        )
                    }
                    "income" -> {
                        val base = income ?: MediaIncome(date = DateUtils.startOfToday(), platform = platform)
                        onSave(base.copy(item = itemName, amount = amount.toDoubleOrNull() ?: 0.0, platform = base.platform, date = incomeDate, received = received))
                    }
                }
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
    if (showVideoDatePicker) DatePickerDialogCompat(initialMillis = publishDate, onSelect = { publishDate = DateUtils.startOfDay(it); showVideoDatePicker = false }, onDismiss = { showVideoDatePicker = false })
    if (showIncomeDatePicker) DatePickerDialogCompat(initialMillis = incomeDate, onSelect = { incomeDate = DateUtils.startOfDay(it); showIncomeDatePicker = false }, onDismiss = { showIncomeDatePicker = false })
}
