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
    var historyTitle by remember { mutableStateOf<String?>(null) }
    var addSnapshotTitle by remember { mutableStateOf<String?>(null) }

    val ideas by AppGraph.database.selfDao().mediaIdeas().collectAsStateWithLifecycle(initialValue = emptyList())
    val videos by AppGraph.database.selfDao().mediaVideos().collectAsStateWithLifecycle(initialValue = emptyList())
    val incomes by AppGraph.database.selfDao().mediaIncomes().collectAsStateWithLifecycle(initialValue = emptyList())

    // 同一个视频会有多条「某天的数据」，播放/点赞等取最新一条，不能把历史快照相加
    val latestVideos = videos.groupBy { it.platform to it.title }
        .map { entry -> entry.value.maxByOrNull { it.publishDate } ?: entry.value.first() }
    val totalViews = latestVideos.sumOf { it.views }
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
    // 视频数据按标题合并：每个视频的多次记录形成一条「播放量变化」曲线（缺失日期沿用上一次的值）
    val videoGroups: Map<String, List<MediaVideo>> = platformVideos
        .groupBy { it.title }
        .mapValues { entry -> entry.value.sortedBy { it.publishDate } }
    val videoSeries = videoGroups.entries
        .sortedByDescending { it.value.last().views }
        .take(6)
        .mapIndexed { index, entry ->
            val snapshots = entry.value
            ChartSeries(
                name = entry.key,
                values = trendDates.map { date ->
                    snapshots.lastOrNull { DateUtils.startOfDay(it.publishDate) <= date }
                        ?.views?.toFloat() ?: 0f
                },
                color = ChartColors[index % ChartColors.size],
                details = trendDates.map { date ->
                    snapshots.lastOrNull { DateUtils.startOfDay(it.publishDate) == date }?.let { s ->
                        "播放 ${s.views} · 点赞 ${s.likes} · 收藏 ${s.collects} · 评论 ${s.comments}"
                    } ?: ""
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
                            SectionCard(title = "趋势 · 各视频播放量变化（近 14 天）") {
                                MultiLineChart(
                                    dates = trendDates,
                                    series = videoSeries,
                                    height = 150.dp,
                                    exportName = "自媒体_视频播放"
                                )
                            }
                        }
                        items(videoGroups.entries.toList(), key = { it.key }) { entry ->
                            val snapshots = entry.value
                            val latest = snapshots.last()
                            ThemedCard(contentPadding = PaddingValues(0.dp), onClick = { historyTitle = entry.key }) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(latest.title, fontWeight = FontWeight.Bold)
                                        Row {
                                            Text("▶️ ${latest.views}", Modifier.weight(1f))
                                            Text("👍 ${latest.likes}", Modifier.weight(1f))
                                            Text("⭐ ${latest.collects}", Modifier.weight(1f))
                                            Text("💬 ${latest.comments}", Modifier.weight(1f))
                                        }
                                        Text(
                                            "记录 ${snapshots.size} 次 · 最近 ${DateUtils.formatDate(latest.publishDate)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = styleTokens().body
                                        )
                                        MediaThumbRow(
                                            imagePath = latest.imagePath,
                                            videoPath = latest.videoPath,
                                            modifier = Modifier.padding(top = 6.dp),
                                            size = 56.dp
                                        )
                                    }
                                    Text("›", color = styleTokens().body)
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

    historyTitle?.let { title ->
        val snapshots = videoGroups[title].orEmpty().sortedByDescending { it.publishDate }
        VideoHistoryDialog(
            title = title,
            snapshots = snapshots,
            onAdd = {
                addSnapshotTitle = title
                historyTitle = null
            },
            onEdit = { snapshot ->
                editing = snapshot
                historyTitle = null
            },
            onDelete = { snapshot ->
                if (snapshots.size <= 1) historyTitle = null
                pendingDelete = {
                    scope.launch {
                        deleteAttachments(AppGraph.appContext, snapshot.imagePath, snapshot.videoPath)
                        AppGraph.database.selfDao().deleteMediaVideo(snapshot)
                    }
                }
            },
            onDeleteAll = {
                pendingDelete = {
                    scope.launch {
                        snapshots.forEach {
                            deleteAttachments(AppGraph.appContext, it.imagePath, it.videoPath)
                            AppGraph.database.selfDao().deleteMediaVideo(it)
                        }
                    }
                }
                historyTitle = null
            },
            onDismiss = { historyTitle = null }
        )
    }

    if (showAdd || editing != null || addSnapshotTitle != null) {
        MediaAddDialog(
            tab = tab,
            platform = platform,
            editing = editing,
            presetTitle = addSnapshotTitle,
            preset = addSnapshotTitle?.let { videoGroups[it]?.lastOrNull() },
            onDismiss = { showAdd = false; editing = null; addSnapshotTitle = null }
        ) { item ->
            scope.launch {
                when (item) {
                    is MediaIdea -> AppGraph.database.selfDao().upsertMediaIdea(item)
                    is MediaVideo -> {
                        // 播放/点赞等是累计数据：同一条曲线里后一天不会比前一天小
                        val siblings = videos.filter {
                            it.title == item.title && it.platform == item.platform && it.id != item.id
                        }
                        val prev = siblings.filter { it.publishDate < item.publishDate }
                            .maxByOrNull { it.publishDate }
                        val next = siblings.filter { it.publishDate > item.publishDate }
                            .minByOrNull { it.publishDate }
                        fun clamp(value: Int, before: Int, after: Int?): Int {
                            val lower = maxOf(value, before)
                            return if (after != null) minOf(lower, after) else lower
                        }
                        AppGraph.database.selfDao().upsertMediaVideo(
                            item.copy(
                                views = clamp(item.views, prev?.views ?: 0, next?.views),
                                likes = maxOf(item.likes, prev?.likes ?: 0),
                                collects = maxOf(item.collects, prev?.collects ?: 0),
                                comments = maxOf(item.comments, prev?.comments ?: 0)
                            )
                        )
                    }
                    is MediaIncome -> AppGraph.database.selfDao().upsertMediaIncome(item)
                }
            }
            showAdd = false
            editing = null
            addSnapshotTitle = null
        }
    }

    PendingDeleteDialog(pendingDelete, { pendingDelete = null }, "删除后无法恢复，确定删除这条记录吗？")
}

/** 单个视频的数据历史：按日期列出每次记录，可补录、编辑或删除 */
@Composable
private fun VideoHistoryDialog(
    title: String,
    snapshots: List<MediaVideo>,
    onAdd: () -> Unit,
    onEdit: (MediaVideo) -> Unit,
    onDelete: (MediaVideo) -> Unit,
    onDeleteAll: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("📈 $title") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "同一个视频按日期记录多次数据，折线会显示播放量变化",
                    style = MaterialTheme.typography.labelSmall,
                    color = styleTokens().body
                )
                Spacer(Modifier.padding(2.dp))
                snapshots.forEach { snapshot ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                DateUtils.formatDate(snapshot.publishDate),
                                fontWeight = FontWeight.Medium,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "▶️ ${snapshot.views} · 👍 ${snapshot.likes} · ⭐ ${snapshot.collects} · 💬 ${snapshot.comments}",
                                style = MaterialTheme.typography.labelSmall,
                                color = styleTokens().body
                            )
                        }
                        TextButton(onClick = { onEdit(snapshot) }) { Text("编辑") }
                        IconButton(onClick = { onDelete(snapshot) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "删除该日数据", tint = Color.Red)
                        }
                    }
                }
                Spacer(Modifier.padding(4.dp))
                Row(Modifier.fillMaxWidth()) {
                    TextButton(onClick = onAdd) { Text("＋ 记录某天数据") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDeleteAll) {
                        Text("删除整个视频", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

@Composable private fun MediaAddDialog(
    tab: String,
    platform: String,
    editing: Any?,
    presetTitle: String? = null,
    preset: MediaVideo? = null,
    onDismiss: () -> Unit,
    onSave: (Any) -> Unit
) {
    val isEdit = editing != null
    val label = when (tab) { "idea" -> "选题灵感"; "video" -> "视频数据"; "income" -> "收益记录"; else -> "" }
    val idea = editing as? MediaIdea
    val video = editing as? MediaVideo
    val income = editing as? MediaIncome

    var title by remember { mutableStateOf(idea?.title ?: video?.title ?: presetTitle ?: "") }
    var genre by remember { mutableStateOf(idea?.genre ?: "") }
    var status by remember { mutableStateOf(idea?.status ?: "待用") }
    var note by remember { mutableStateOf(idea?.note ?: "") }
    var views by remember { mutableStateOf(video?.views?.toString() ?: preset?.views?.toString() ?: "") }
    var likes by remember { mutableStateOf(video?.likes?.toString() ?: preset?.likes?.toString() ?: "") }
    var collects by remember { mutableStateOf(video?.collects?.toString() ?: preset?.collects?.toString() ?: "") }
    var comments by remember { mutableStateOf(video?.comments?.toString() ?: preset?.comments?.toString() ?: "") }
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
        title = {
            Text(
                when {
                    tab == "video" && presetTitle != null && !isEdit -> "记录视频数据"
                    tab == "video" && !isEdit -> "添加视频数据"
                    else -> "${if (isEdit) "编辑" else "添加"} $label"
                }
            )
        },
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
                    Text(
                        "同一个视频名会自动合并；播放/点赞等是累计值，后一天不会小于前一天",
                        style = MaterialTheme.typography.labelSmall,
                        color = styleTokens().body
                    )
                    Row {
                        OutlinedTextField(views, { views = it }, label = { Text("播放") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(likes, { likes = it }, label = { Text("点赞") }, modifier = Modifier.weight(1f))
                    }
                    Row {
                        OutlinedTextField(collects, { collects = it }, label = { Text("收藏") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(comments, { comments = it }, label = { Text("评论") }, modifier = Modifier.weight(1f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("数据记录时间：${DateUtils.formatDate(publishDate)}", modifier = Modifier.weight(1f))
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
