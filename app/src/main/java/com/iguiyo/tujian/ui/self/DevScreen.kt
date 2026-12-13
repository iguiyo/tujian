package com.iguiyo.tujian.ui.self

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import com.iguiyo.tujian.data.db.entity.DevProgress
import com.iguiyo.tujian.data.db.entity.DevProject
import com.iguiyo.tujian.data.db.entity.DevTask
import com.iguiyo.tujian.ui.components.MultiLineChart
import com.iguiyo.tujian.ui.components.DatePickerDialogCompat
import com.iguiyo.tujian.ui.components.MediaAttachField
import com.iguiyo.tujian.ui.components.MediaThumbRow
import com.iguiyo.tujian.ui.components.ChartColors
import com.iguiyo.tujian.ui.components.ChartSeries
import com.iguiyo.tujian.ui.components.deleteAttachments
import com.iguiyo.tujian.ui.components.PendingDeleteDialog
import com.iguiyo.tujian.ui.components.SectionCard
import com.iguiyo.tujian.ui.theme.ThemedCard
import com.iguiyo.tujian.ui.theme.styleTokens
import com.iguiyo.tujian.util.DateUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevScreen(navController: NavHostController) {
    val scope = rememberCoroutineScope()
    val projects by AppGraph.database.selfDao().devProjects().collectAsStateWithLifecycle(initialValue = emptyList())
    var filter by remember { mutableStateOf("全部") }
    var showAddProject by remember { mutableStateOf(false) }
    var selectedProject by remember { mutableStateOf<DevProject?>(null) }
    var pendingDelete by remember { mutableStateOf<(() -> Unit)?>(null) }

    // 近 14 天趋势：每个项目一条折线；点数据点能看到当天进展备注与任务清单
    val selfDao = remember { AppGraph.database.selfDao() }
    val trendDates = remember { DateUtils.lastDays(DateUtils.startOfToday(), 14) }
    val allProgress by remember { selfDao.devProgressAll() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val allTasks by remember { selfDao.devTasksAll() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val trendSeries = remember(trendDates, allProgress, allTasks, projects) {
        val progressByProject = allProgress.groupBy { it.projectId }
        projects.filter { progressByProject[it.id]?.isNotEmpty() == true }
            .sortedByDescending { progressByProject[it.id]?.size ?: 0 }
            .take(6)
            .mapIndexed { index, project ->
                val byDate = progressByProject[project.id].orEmpty()
                    .groupBy { DateUtils.startOfDay(it.date) }
                val tasks = allTasks.filter { it.projectId == project.id }
                ChartSeries(
                    name = project.name,
                    values = trendDates.map { byDate[it]?.size?.toFloat() ?: 0f },
                    color = ChartColors[index % ChartColors.size],
                    details = trendDates.map { date ->
                        val items = byDate[date].orEmpty()
                        if (items.isEmpty()) {
                            ""
                        } else {
                            buildString {
                                items.forEach { append("进展：${it.content}\n") }
                                append("任务：待办 ${tasks.count { task -> !task.done }} · 已完成 ${tasks.count { task -> task.done }}")
                                tasks.filter { !it.done }.take(3).forEach { append("\n　- ${it.content}") }
                            }
                        }
                    }
                )
            }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("💻 开发工作") }, navigationIcon = {
            IconButton(onClick = { if (selectedProject != null) selectedProject = null else navController.popBackStack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
        }, actions = {
            IconButton(onClick = { showAddProject = true }) { Icon(Icons.Filled.Add, contentDescription = "添加项目") }
        }) }
    ) { padding ->
        val sel = selectedProject
        if (sel != null) {
            DevProjectDetail(sel, onBack = { selectedProject = null }, scaffoldPadding = padding)
        } else {
            // 整页一个 LazyColumn：趋势、筛选、项目列表一起滚动
            val filtered = projects.filter { filter == "全部" || it.status == filter }
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    SectionCard(title = "趋势 · 近 14 天各项目进展（点数据点看任务）") {
                        MultiLineChart(
                            dates = trendDates,
                            series = trendSeries,
                            height = 140.dp,
                            unit = " 条",
                            exportName = "开发_项目进展"
                        )
                    }
                }
                item {
                    // 状态筛选
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("全部", "进行中", "暂停", "已完成").forEach { s ->
                            FilterChip(selected = filter == s, onClick = { filter = s }, label = { Text(s) })
                        }
                    }
                }
                if (filtered.isEmpty()) {
                    item {
                        Column(
                            Modifier.fillMaxWidth().padding(top = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("📦", fontSize = MaterialTheme.typography.headlineMedium.fontSize)
                            Text("暂无项目", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                            Text("点右上 + 添加第一个项目", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    items(filtered) { p ->
                        ThemedCard(contentPadding = PaddingValues(0.dp), onClick = { selectedProject = p }) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(p.name, fontWeight = FontWeight.Bold)
                                    if (p.desc.isNotBlank()) Text(p.desc, style = MaterialTheme.typography.bodySmall, color = styleTokens().body)
                                    Text(p.status, style = MaterialTheme.typography.labelSmall,
                                        color = when (p.status) { "已完成" -> Color(0xFF2E7D32); "暂停" -> Color.Gray; else -> Color(0xFF1565C0) })
                                    MediaThumbRow(
                                        imagePath = p.imagePath,
                                        videoPath = p.videoPath,
                                        modifier = Modifier.padding(top = 6.dp)
                                    )
                                }
                                IconButton(onClick = { pendingDelete = { scope.launch {
                                    // 级联删除进展前先把整体附件文件清理掉
                                    val children = AppGraph.database.selfDao().devProgressOf(p.id).first()
                                    deleteAttachments(AppGraph.appContext, p.imagePath, p.videoPath)
                                    children.forEach { deleteAttachments(AppGraph.appContext, it.imagePath, it.videoPath) }
                                    AppGraph.database.selfDao().deleteDevProject(p)
                                    if (selectedProject?.id == p.id) selectedProject = null
                                } } }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "删除", tint = Color.Red)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddProject) DevProjectAddDialog(onDismiss = { showAddProject = false }, onSave = { p -> scope.launch { AppGraph.database.selfDao().upsertDevProject(p); showAddProject = false } })

    PendingDeleteDialog(pendingDelete, { pendingDelete = null }, "删除项目会把该项目下的任务与进展一起删除，且无法恢复。")
}

@Composable private fun DevProjectDetail(
    project: DevProject,
    onBack: () -> Unit,
    scaffoldPadding: androidx.compose.foundation.layout.PaddingValues
) {
    val scope = rememberCoroutineScope()
    // 项目列表是 Flow，编辑保存后用最新数据渲染，避免详情停留在旧的快照上
    val liveProjects by AppGraph.database.selfDao().devProjects()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val current = liveProjects.firstOrNull { it.id == project.id } ?: project
    val tasks by AppGraph.database.selfDao().devTasksOf(project.id).collectAsStateWithLifecycle(initialValue = emptyList())
    val progress by AppGraph.database.selfDao().devProgressOf(project.id).collectAsStateWithLifecycle(initialValue = emptyList())
    var showAddTask by remember { mutableStateOf(false) }
    var showAddProgress by remember { mutableStateOf(false) }
    var showEditProject by remember { mutableStateOf(false) }
    var editingProgress by remember { mutableStateOf<DevProgress?>(null) }
    var pendingDelete by remember { mutableStateOf<(() -> Unit)?>(null) }

    val doneCount = tasks.count { it.done }

    // 整页用一个 LazyColumn：之前是「固定 220dp 任务列表 + 另一个 LazyColumn」，
    // 任务多了以后进展备注会被挤成很窄的一条，还出现两个独立的滚动区。
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(scaffoldPadding).padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            ThemedCard(contentPadding = PaddingValues(0.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(current.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    if (current.desc.isNotBlank()) Text(current.desc, color = styleTokens().body)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("状态: ", style = MaterialTheme.typography.labelMedium)
                        Text(current.status, fontWeight = FontWeight.Bold,
                            color = when (current.status) { "已完成" -> Color(0xFF2E7D32); "暂停" -> Color.Gray; else -> Color(0xFF1565C0) })
                        Spacer(Modifier.width(12.dp))
                        Text("任务: $doneCount/${tasks.size}", style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { showEditProject = true }) { Text("编辑") }
                    }
                }
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("任务清单", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { showAddTask = true }) { Text("+ 任务") }
            }
        }
        items(tasks) { t ->
            ThemedCard(contentPadding = PaddingValues(0.dp)) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { scope.launch { AppGraph.database.selfDao().upsertDevTask(t.copy(done = !t.done)) } }) {
                        Icon(if (t.done) Icons.Filled.Check else Icons.Filled.Add, contentDescription = null,
                            tint = if (t.done) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary)
                    }
                    Text(t.content, modifier = Modifier.weight(1f),
                        color = if (t.done) Color.Gray else styleTokens().title)
                    Text(t.priority, style = MaterialTheme.typography.labelSmall, color = when(t.priority){"高"->Color.Red;"低"->Color.Gray;else->Color.Unspecified})
                    IconButton(onClick = { pendingDelete = { scope.launch { AppGraph.database.selfDao().deleteDevTask(t) } } }) {
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = Color.Red)
                    }
                }
            }
        }
        if (tasks.isEmpty()) {
            item { Text("暂无任务，点 + 任务添加", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("进展备注", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { showAddProgress = true }) { Text("+ 备注") }
            }
        }
        items(progress) { p ->
            ThemedCard(contentPadding = PaddingValues(0.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(DateUtils.formatDate(p.date), style = MaterialTheme.typography.labelSmall, color = styleTokens().body)
                        Text(p.content, style = MaterialTheme.typography.bodySmall, color = styleTokens().title)
                        MediaThumbRow(
                            imagePath = p.imagePath,
                            videoPath = p.videoPath,
                            modifier = Modifier.padding(top = 6.dp),
                            size = 56.dp
                        )
                    }
                    IconButton(onClick = { editingProgress = p }) {
                        Icon(Icons.Filled.Edit, contentDescription = "编辑", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { pendingDelete = { scope.launch { deleteAttachments(AppGraph.appContext, p.imagePath, p.videoPath); AppGraph.database.selfDao().deleteDevProgress(p) } } }) {
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = Color.Red, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        if (progress.isEmpty()) {
            item { Text("暂无进展备注", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showAddTask) DevTaskAddDialog({ showAddTask = false }) { scope.launch { AppGraph.database.selfDao().upsertDevTask(DevTask(projectId = project.id, content = it.content, priority = it.priority)) }; showAddTask = false }
    if (showAddProgress) DevProgressAddDialog(projectId = project.id, initial = null, onDismiss = { showAddProgress = false }) { scope.launch { AppGraph.database.selfDao().upsertDevProgress(it) }; showAddProgress = false }
    editingProgress?.let { p -> DevProgressAddDialog(projectId = project.id, initial = p, onDismiss = { editingProgress = null }) { scope.launch { AppGraph.database.selfDao().upsertDevProgress(it) }; editingProgress = null } }
    if (showEditProject) DevProjectAddDialog(onDismiss = { showEditProject = false }, onSave = { scope.launch { AppGraph.database.selfDao().upsertDevProject(current.copy(name = it.name, desc = it.desc, status = it.status, imagePath = it.imagePath, videoPath = it.videoPath)); showEditProject = false } }, initial = current)

    PendingDeleteDialog(pendingDelete, { pendingDelete = null }, "删除后无法恢复，确定删除吗？")
}

@Composable private fun DevProjectAddDialog(onDismiss: () -> Unit, onSave: (DevProject) -> Unit, initial: DevProject? = null) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var desc by remember { mutableStateOf(initial?.desc ?: "") }
    var status by remember { mutableStateOf(initial?.status ?: "进行中") }
    var imagePath by remember { mutableStateOf(initial?.imagePath) }
    var videoPath by remember { mutableStateOf(initial?.videoPath) }
    var expanded by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (initial == null) "添加项目" else "编辑项目") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("项目名") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("描述") }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 5)
            Row { TextButton(onClick = { expanded = true }) { Text("状态: $status") }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    listOf("进行中","暂停","已完成").forEach { DropdownMenuItem(text = { Text(it) }, onClick = { status = it; expanded = false }) }
                }
            }
            MediaAttachField(
                imagePath = imagePath,
                videoPath = videoPath,
                onImageChange = { imagePath = it },
                onVideoChange = { videoPath = it }
            )
        } },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onSave(DevProject(name = name, desc = desc, status = status, imagePath = imagePath, videoPath = videoPath)) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable private fun DevTaskAddDialog(onDismiss: () -> Unit, onSave: (DevTask) -> Unit) {
    var content by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf("中") }
    var expanded by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("添加任务") },
        text = { Column {
            OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("任务内容") }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 5)
            Row { TextButton(onClick = { expanded = true }) { Text("优先级: $priority") }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    listOf("高","中","低").forEach { DropdownMenuItem(text = { Text(it) }, onClick = { priority = it; expanded = false }) }
                }
            }
        } },
        confirmButton = { TextButton(onClick = { if (content.isNotBlank()) onSave(DevTask(projectId = 0, content = content, priority = priority)) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable private fun DevProgressAddDialog(projectId: Long, initial: DevProgress?, onDismiss: () -> Unit, onSave: (DevProgress) -> Unit) {
    var content by remember { mutableStateOf(initial?.content ?: "") }
    var date by remember { mutableStateOf(DateUtils.startOfDay(initial?.date ?: DateUtils.startOfToday())) }
    var imagePath by remember { mutableStateOf(initial?.imagePath) }
    var videoPath by remember { mutableStateOf(initial?.videoPath) }
    var showDatePicker by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "添加进展备注" else "编辑进展备注") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("备注内容") }, modifier = Modifier.fillMaxWidth(), minLines = 4, maxLines = 8)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("日期：${DateUtils.formatDate(date)}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { showDatePicker = true }) { Text("更改") }
                }
                MediaAttachField(
                    imagePath = imagePath,
                    videoPath = videoPath,
                    onImageChange = { imagePath = it },
                    onVideoChange = { videoPath = it }
                )
            }
        },
        confirmButton = { TextButton(onClick = { if (content.isNotBlank()) onSave(DevProgress(id = initial?.id ?: 0, projectId = projectId, date = date, content = content, imagePath = imagePath, videoPath = videoPath)) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
    if (showDatePicker) DatePickerDialogCompat(initialMillis = date, onSelect = { date = DateUtils.startOfDay(it); showDatePicker = false }, onDismiss = { showDatePicker = false })
}
