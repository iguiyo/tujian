package com.iguiyo.tujian.ui.self

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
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
import com.iguiyo.tujian.util.DateUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevScreen(navController: NavHostController) {
    val scope = rememberCoroutineScope()
    val projects by AppGraph.database.selfDao().devProjects().collectAsStateWithLifecycle(initialValue = emptyList())
    var filter by remember { mutableStateOf("全部") }
    var showAddProject by remember { mutableStateOf(false) }
    var selectedProjectId by remember { mutableStateOf<Long?>(null) }
    val selectedId = selectedProjectId
    val selectedProject = if (selectedId != null) projects.find { it.id == selectedId } else null

    Scaffold(
        topBar = { TopAppBar(title = { Text("💻 开发工作") }, navigationIcon = {
            IconButton(onClick = { if (selectedProjectId != null) selectedProjectId = null else navController.popBackStack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
        }, actions = {
            IconButton(onClick = { showAddProject = true }) { Icon(Icons.Filled.Add, contentDescription = "添加项目") }
        }) }
    ) { padding ->
        if (selectedProject != null) {
            DevProjectDetail(selectedProject, { selectedProjectId = null })
        } else {
            Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("全部","进行中","暂停","已完成").forEach { s ->
                        FilterChip(selected = filter == s, onClick = { filter = s }, label = { Text(s) })
                    }
                }
                Spacer(Modifier.height(12.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(projects.filter { filter == "全部" || it.status == filter }) { p ->
                        Card(onClick = { selectedProjectId = p.id }) {
                            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(p.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    Text(p.status, color = when(p.status) {"已完成"->Color(0xFF2E7D32);"暂停"->Color.Gray;else->Color(0xFF1565C0)}.let { Color(it.value.toInt()) })
                                }
                                if (p.desc.isNotBlank()) Text(p.desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddProject) DevProjectAddDialog({ showAddProject = false }) { scope.launch { AppGraph.database.selfDao().upsertDevProject(it); showAddProject = false } }
}

@Composable
private fun DevProjectDetail(project: DevProject, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val tasks by AppGraph.database.selfDao().devTasksOf(project.id).collectAsStateWithLifecycle(initialValue = emptyList())
    val progress by AppGraph.database.selfDao().devProgressOf(project.id).collectAsStateWithLifecycle(initialValue = emptyList())
    var showAddTask by remember { mutableStateOf(false) }
    var showAddProgress by remember { mutableStateOf(false) }

    val doneCount = tasks.count { it.done }
    val statusColor = when (project.status) {
        "已完成" -> Color(0xFF2E7D32); "暂停" -> Color.Gray; else -> Color(0xFF1565C0)
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Card {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(project.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (project.desc.isNotBlank()) Text(project.desc, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Row {
                    Text("状态: ", style = MaterialTheme.typography.labelMedium)
                    Text(project.status, color = statusColor, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.size(12.dp))
                    Text("任务: $doneCount/${tasks.size}", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("任务清单", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { showAddTask = true }) { Text("+ 任务") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.height(200.dp)) {
            items(tasks) { t ->
                Card {
                    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { scope.launch { AppGraph.database.selfDao().upsertDevTask(t.copy(done = !t.done)) } }) {
                            Icon(if (t.done) Icons.Filled.Check else Icons.Filled.Add, contentDescription = null,
                                tint = if (t.done) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary)
                        }
                        Text(t.content, modifier = Modifier.weight(1f),
                            color = if (t.done) Color.Gray else MaterialTheme.colorScheme.onSurface)
                        Text(t.priority, style = MaterialTheme.typography.labelSmall, color = when(t.priority){"高"->Color.Red;"低"->Color.Gray;else->Color.Unspecified})
                        IconButton(onClick = { scope.launch { AppGraph.database.selfDao().deleteDevTask(t) } }) { Icon(Icons.Filled.Delete, contentDescription = null) }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("进展备注", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { showAddProgress = true }) { Text("+ 备注") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(progress) { p ->
                Text("· ${DateUtils.formatDate(p.date)} — ${p.content}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (showAddTask) DevTaskAddDialog({ showAddTask = false }) { scope.launch { AppGraph.database.selfDao().upsertDevTask(DevTask(projectId = project.id, content = it.content, priority = it.priority)) } }
    if (showAddProgress) DevProgressAddDialog(DateUtils.startOfToday(), { showAddProgress = false }) { scope.launch { AppGraph.database.selfDao().upsertDevProgress(DevProgress(projectId = project.id, date = it.date, content = it.content)); showAddProgress = false } }
}

@Composable private fun DevProjectAddDialog(onDismiss: () -> Unit, onSave: (DevProject) -> Unit) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("进行中") }
    var expanded by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("添加项目") },
        text = { Column {
            OutlinedTextField(name, { name = it }, label = { Text("项目名") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(desc, { desc = it }, label = { Text("描述") }, modifier = Modifier.fillMaxWidth())
            Row { TextButton(onClick = { expanded = true }) { Text("状态: $status") }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    listOf("进行中","暂停","已完成").forEach { DropdownMenuItem(text = { Text(it) }, onClick = { status = it; expanded = false }) }
                }
            }
        } },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onSave(DevProject(name = name, desc = desc, status = status)) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable private fun DevTaskAddDialog(onDismiss: () -> Unit, onSave: (DevTask) -> Unit) {
    var content by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf("中") }
    var expanded by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("添加任务") },
        text = { Column {
            OutlinedTextField(content, { content = it }, label = { Text("任务内容") }, modifier = Modifier.fillMaxWidth())
            Row { TextButton(onClick = { expanded = true }) { Text("优先级: $priority") }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    listOf("高","中","低").forEach { DropdownMenuItem(text = { Text(it) }, onClick = { priority = it; expanded = false }) }
                }
            }
        } },
        confirmButton = { TextButton(onClick = { if (content.isNotBlank()) onSave(DevTask(projectId = 0, content = content, priority = priority)) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable private fun DevProgressAddDialog(date: Long, onDismiss: () -> Unit, onSave: (DevProgress) -> Unit) {
    var content by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("进展备注") },
        text = { OutlinedTextField(content, { content = it }, label = { Text("备注内容") }, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { if (content.isNotBlank()) onSave(DevProgress(projectId = 0, date = date, content = content)) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}
