package com.iguiyo.tujian.ui.self

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.data.db.entity.ConsultClient
import com.iguiyo.tujian.data.db.entity.ConsultIncome
import com.iguiyo.tujian.data.db.entity.ConsultProject
import com.iguiyo.tujian.ui.components.MultiLineChart
import com.iguiyo.tujian.ui.components.DatePickerDialogCompat
import com.iguiyo.tujian.ui.components.MediaAttachField
import com.iguiyo.tujian.ui.components.MediaThumbRow
import com.iguiyo.tujian.ui.components.SeriesRow
import com.iguiyo.tujian.ui.components.aggregateSeries
import com.iguiyo.tujian.ui.components.deleteAttachments
import com.iguiyo.tujian.ui.components.PendingDeleteDialog
import com.iguiyo.tujian.ui.components.SectionCard
import com.iguiyo.tujian.ui.theme.ThemedCard
import com.iguiyo.tujian.ui.theme.styleTokens
import com.iguiyo.tujian.util.DateUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConsultScreen(navController: NavHostController) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("client") }
    var showAdd by remember { mutableStateOf(false) }
    var editingClient by remember { mutableStateOf<ConsultClient?>(null) }
    var editingProject by remember { mutableStateOf<ConsultProject?>(null) }
    var editingIncome by remember { mutableStateOf<ConsultIncome?>(null) }
    var pendingDelete by remember { mutableStateOf<(() -> Unit)?>(null) }

    val clients by AppGraph.database.selfDao().consultClients().collectAsStateWithLifecycle(initialValue = emptyList())
    val projects by AppGraph.database.selfDao().consultProjectsAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val incomes by AppGraph.database.selfDao().consultIncomes().collectAsStateWithLifecycle(initialValue = emptyList())

    val monthStart = DateUtils.startOfMonth(DateUtils.startOfToday())
    val monthIncome = incomes.filter { it.date >= monthStart }.sumOf { it.amount }
    val unpaidIncome = incomes.filter { !it.received }.sumOf { it.amount }
    val activeClients = projects.filter { it.status == "进行中" }.map { it.clientName }.distinct()

    // 近 14 天收入趋势：每个客户一条折线（客户留空时退回项目名）
    val trendDates = remember { DateUtils.lastDays(DateUtils.startOfToday(), 14) }
    val incomeSeries = aggregateSeries(
        dates = trendDates,
        rows = incomes.map { income ->
            SeriesRow(
                date = DateUtils.startOfDay(income.date),
                group = income.client.ifBlank { income.project.ifBlank { "未标注" } },
                value = income.amount.toFloat()
            )
        }
    )

    Scaffold(
        topBar = { TopAppBar(title = { Text("🤝 咨询工作") }, navigationIcon = {
            IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
        }, actions = {
            IconButton(onClick = { showAdd = true }) { Icon(Icons.Filled.Add, contentDescription = "添加") }
        }) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // 页签固定顶部，统计卡与列表放在同一个 LazyColumn 里整体滚动
            TabRow(selectedTabIndex = when(tab){"client"->0;"project"->1;"income"->2;else->0}) {
                Tab(selected = tab == "client", onClick = { tab = "client" }, text = { Text("客户") })
                Tab(selected = tab == "project", onClick = { tab = "project" }, text = { Text("项目") })
                Tab(selected = tab == "income", onClick = { tab = "income" }, text = { Text("收入") })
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
                        ThemedCard(Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Column(Modifier.padding(12.dp)) { Text("本月收入", style = MaterialTheme.typography.labelSmall, color = styleTokens().body); Text("¥$monthIncome", fontWeight = FontWeight.Bold) } }
                        ThemedCard(Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Column(Modifier.padding(12.dp)) { Text("未收款", style = MaterialTheme.typography.labelSmall, color = styleTokens().body); Text("¥$unpaidIncome", fontWeight = FontWeight.Bold, color = Color.Red) } }
                        ThemedCard(Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Column(Modifier.padding(12.dp)) { Text("进行中客户", style = MaterialTheme.typography.labelSmall, color = styleTokens().body); Text("${activeClients.size}", fontWeight = FontWeight.Bold) } }
                    }
                }
                when (tab) {
                    "client" -> items(clients) { c ->
                        ThemedCard(contentPadding = PaddingValues(0.dp)) { Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.name, fontWeight = FontWeight.Bold)
                                if (c.industry.isNotBlank()) Text(c.industry, style = MaterialTheme.typography.labelSmall, color = styleTokens().body)
                                if (c.note.isNotBlank()) Text(c.note, style = MaterialTheme.typography.bodySmall)
                                MediaThumbRow(
                                    imagePath = c.imagePath,
                                    videoPath = c.videoPath,
                                    modifier = Modifier.padding(top = 6.dp),
                                    size = 56.dp
                                )
                            }
                            IconButton(onClick = { editingClient = c }) { Icon(Icons.Filled.Edit, contentDescription = "编辑") }
                            IconButton(onClick = { pendingDelete = { scope.launch { deleteAttachments(AppGraph.appContext, c.imagePath, c.videoPath); AppGraph.database.selfDao().deleteConsultClient(c) } } }) { Icon(Icons.Filled.Delete, contentDescription = "删除", tint = Color.Red) }
                        } }
                    }
                    "project" -> items(projects) { p ->
                        ThemedCard(contentPadding = PaddingValues(0.dp)) { Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text(p.name, fontWeight = FontWeight.Bold); Text(p.clientName, style = MaterialTheme.typography.labelSmall, color = styleTokens().body)
                                if (p.note.isNotBlank()) Text(p.note, style = MaterialTheme.typography.bodySmall)
                                MediaThumbRow(
                                    imagePath = p.imagePath,
                                    videoPath = p.videoPath,
                                    modifier = Modifier.padding(top = 6.dp),
                                    size = 56.dp
                                )
                            }
                            Text("¥${"%.0f".format(p.amount)}", fontWeight = FontWeight.Bold)
                            TextButton(onClick = { scope.launch { AppGraph.database.selfDao().upsertConsultProject(p.copy(status = if (p.status == "进行中") "已结束" else "进行中")) } }) { Text(p.status) }
                            IconButton(onClick = { editingProject = p }) { Icon(Icons.Filled.Edit, contentDescription = "编辑") }
                            IconButton(onClick = { pendingDelete = { scope.launch { deleteAttachments(AppGraph.appContext, p.imagePath, p.videoPath); AppGraph.database.selfDao().deleteConsultProject(p) } } }) { Icon(Icons.Filled.Delete, contentDescription = "删除", tint = Color.Red) }
                        } }
                    }
                    "income" -> {
                        item {
                            SectionCard(title = "趋势 · 各客户收入（近 14 天）") {
                                MultiLineChart(
                                    dates = trendDates,
                                    series = incomeSeries,
                                    height = 150.dp,
                                    unit = " 元",
                                    exportName = "咨询_客户收入"
                                )
                            }
                        }
                        items(incomes) { i ->
                            ThemedCard(contentPadding = PaddingValues(0.dp)) { Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${i.client} · ${i.project}", fontWeight = FontWeight.Medium)
                                    Text(DateUtils.formatDate(i.date), style = MaterialTheme.typography.labelSmall, color = styleTokens().body)
                                }
                                Text("¥${"%.2f".format(i.amount)}", fontWeight = FontWeight.Bold)
                                TextButton(onClick = { scope.launch { AppGraph.database.selfDao().upsertConsultIncome(i.copy(received = !i.received)) } }) {
                                    Text(if (i.received) "已收" else "未收", color = if (i.received) Color(0xFF2E7D32) else Color.Gray)
                                }
                                IconButton(onClick = { editingIncome = i }) { Icon(Icons.Filled.Edit, contentDescription = "编辑") }
                                IconButton(onClick = { pendingDelete = { scope.launch { AppGraph.database.selfDao().deleteConsultIncome(i) } } }) { Icon(Icons.Filled.Delete, contentDescription = "删除", tint = Color.Red) }
                            } }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) ConsultAddDialog(tab, clients, projects, { showAdd = false }) { item ->
        scope.launch {
            try {
                when (item) {
                    is ConsultClient -> AppGraph.database.selfDao().upsertConsultClient(item)
                    is ConsultProject -> AppGraph.database.selfDao().upsertConsultProject(item)
                    is ConsultIncome -> AppGraph.database.selfDao().upsertConsultIncome(item)
                }
            } catch (e: Exception) {
                android.util.Log.e("Consult", "upsert failed", e)
            }
        }; showAdd = false
    }

    editingClient?.let { c ->
        ConsultEditClientDialog(c, { editingClient = null }) { scope.launch { AppGraph.database.selfDao().upsertConsultClient(it) }; editingClient = null }
    }
    editingProject?.let { p ->
        ConsultEditProjectDialog(p, clients, { editingProject = null }) { scope.launch { AppGraph.database.selfDao().upsertConsultProject(it) }; editingProject = null }
    }
    editingIncome?.let { i ->
        ConsultEditIncomeDialog(i, { editingIncome = null }) { scope.launch { AppGraph.database.selfDao().upsertConsultIncome(it) }; editingIncome = null }
    }

    PendingDeleteDialog(pendingDelete, { pendingDelete = null }, "删除后无法恢复，确定删除这条记录吗？")
}

@Composable private fun ConsultAddDialog(tab: String, clients: List<ConsultClient>, projects: List<ConsultProject>, onDismiss: () -> Unit, onSave: (Any) -> Unit) {
    var name by remember { mutableStateOf("") }
    var industry by remember { mutableStateOf("") }
    var projectName by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var clientName by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var imagePath by remember { mutableStateOf<String?>(null) }
    var videoPath by remember { mutableStateOf<String?>(null) }
    var date by remember { mutableStateOf(DateUtils.startOfToday()) }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(onDismissRequest = onDismiss, title = { Text(when(tab){"client"->"添加客户";"project"->"添加项目";"income"->"添加收入";else->"添加"}) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            if (tab == "client") {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("客户名") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = industry, onValueChange = { industry = it }, label = { Text("行业") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("备注") }, modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 6)
            } else if (tab == "project") {
                OutlinedTextField(value = clientName, onValueChange = { clientName = it }, label = { Text("客户名") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = projectName, onValueChange = { projectName = it }, label = { Text("项目名") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("金额") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("备注") }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 5)
            } else {
                OutlinedTextField(value = clientName, onValueChange = { clientName = it }, label = { Text("客户名") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = projectName, onValueChange = { projectName = it }, label = { Text("项目名") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("金额") }, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("日期：${DateUtils.formatDate(date)}", modifier = Modifier.weight(1f))
                    TextButton(onClick = { showDatePicker = true }) { Text("更改") }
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
        } },
        confirmButton = { TextButton(onClick = {
            when (tab) {
                "client" -> onSave(ConsultClient(name = name.ifBlank { "未命名" }, industry = industry, note = note, imagePath = imagePath, videoPath = videoPath))
                "project" -> {
                    onSave(ConsultProject(clientName = clientName, name = projectName.ifBlank { "未命名" }, amount = amount.toDoubleOrNull() ?: 0.0, note = note, imagePath = imagePath, videoPath = videoPath))
                }
                "income" -> onSave(ConsultIncome(date = date, client = clientName, project = projectName, amount = amount.toDoubleOrNull() ?: 0.0))
            }
        }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
    if (showDatePicker) DatePickerDialogCompat(initialMillis = date, onSelect = { date = DateUtils.startOfDay(it); showDatePicker = false }, onDismiss = { showDatePicker = false })
}

@Composable private fun ConsultEditClientDialog(client: ConsultClient, onDismiss: () -> Unit, onSave: (ConsultClient) -> Unit) {
    var name by remember { mutableStateOf(client.name) }
    var industry by remember { mutableStateOf(client.industry) }
    var note by remember { mutableStateOf(client.note) }
    var imagePath by remember { mutableStateOf(client.imagePath) }
    var videoPath by remember { mutableStateOf(client.videoPath) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("编辑客户") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("客户名") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = industry, onValueChange = { industry = it }, label = { Text("行业") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("备注") }, modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 6)
            MediaAttachField(
                imagePath = imagePath,
                videoPath = videoPath,
                onImageChange = { imagePath = it },
                onVideoChange = { videoPath = it }
            )
        } },
        confirmButton = { TextButton(onClick = { onSave(client.copy(name = name, industry = industry, note = note, imagePath = imagePath, videoPath = videoPath)) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable private fun ConsultEditProjectDialog(project: ConsultProject, clients: List<ConsultClient>, onDismiss: () -> Unit, onSave: (ConsultProject) -> Unit) {
    var pname by remember { mutableStateOf(project.name) }
    var amount by remember { mutableStateOf(project.amount.toString()) }
    var status by remember { mutableStateOf(project.status) }
    var note by remember { mutableStateOf(project.note) }
    var imagePath by remember { mutableStateOf(project.imagePath) }
    var videoPath by remember { mutableStateOf(project.videoPath) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("编辑项目") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            OutlinedTextField(value = pname, onValueChange = { pname = it }, label = { Text("项目名") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("金额") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("备注") }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 5)
            Row { listOf("进行中", "已结束", "暂停").forEach { s -> FilterChip(selected = status == s, onClick = { status = s }, label = { Text(s) }); Spacer(Modifier.size(6.dp)) } }
            MediaAttachField(
                imagePath = imagePath,
                videoPath = videoPath,
                onImageChange = { imagePath = it },
                onVideoChange = { videoPath = it }
            )
        } },
        confirmButton = { TextButton(onClick = { onSave(project.copy(name = pname, amount = amount.toDoubleOrNull() ?: 0.0, status = status, note = note, imagePath = imagePath, videoPath = videoPath)) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable private fun ConsultEditIncomeDialog(income: ConsultIncome, onDismiss: () -> Unit, onSave: (ConsultIncome) -> Unit) {
    var client by remember { mutableStateOf(income.client) }
    var project by remember { mutableStateOf(income.project) }
    var amount by remember { mutableStateOf(income.amount.toString()) }
    var date by remember { mutableStateOf(DateUtils.startOfDay(income.date)) }
    var showDatePicker by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("编辑收入") },
        text = { Column {
            OutlinedTextField(value = client, onValueChange = { client = it }, label = { Text("客户名") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = project, onValueChange = { project = it }, label = { Text("项目名") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("金额") }, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("日期：${DateUtils.formatDate(date)}", modifier = Modifier.weight(1f))
                TextButton(onClick = { showDatePicker = true }) { Text("更改") }
            }
        } },
        confirmButton = { TextButton(onClick = { onSave(income.copy(client = client, project = project, amount = amount.toDoubleOrNull() ?: 0.0, date = date)) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
    if (showDatePicker) DatePickerDialogCompat(initialMillis = date, onSelect = { date = DateUtils.startOfDay(it); showDatePicker = false }, onDismiss = { showDatePicker = false })
}
