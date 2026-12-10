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
import com.iguiyo.tujian.util.DateUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConsultScreen(navController: NavHostController) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("client") }
    var showAdd by remember { mutableStateOf(false) }

    val clients by AppGraph.database.selfDao().consultClients().collectAsStateWithLifecycle(initialValue = emptyList())
    val projects by AppGraph.database.selfDao().consultProjectsAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val incomes by AppGraph.database.selfDao().consultIncomes().collectAsStateWithLifecycle(initialValue = emptyList())

    val monthStart = DateUtils.startOfMonth(DateUtils.startOfToday())
    val monthIncome = incomes.filter { it.date >= monthStart }.sumOf { it.amount }
    val unpaidIncome = incomes.filter { !it.received }.sumOf { it.amount }
    val activeClients = projects.filter { it.status == "进行中" }.mapNotNull { p -> clients.find { c -> c.id == p.clientId } }.distinct()

    Scaffold(
        topBar = { TopAppBar(title = { Text("🤝 咨询工作") }, navigationIcon = {
            IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
        }, actions = {
            IconButton(onClick = { showAdd = true }) { Icon(Icons.Filled.Add, contentDescription = "添加") }
        }) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                Card(Modifier.weight(1f)) { Column(Modifier.padding(12.dp)) { Text("本月收入", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text("¥$monthIncome", fontWeight = FontWeight.Bold) } }
                Spacer(Modifier.padding(4.dp))
                Card(Modifier.weight(1f)) { Column(Modifier.padding(12.dp)) { Text("未收款", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text("¥$unpaidIncome", fontWeight = FontWeight.Bold, color = Color.Red) } }
                Spacer(Modifier.padding(4.dp))
                Card(Modifier.weight(1f)) { Column(Modifier.padding(12.dp)) { Text("进行中客户", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text("${activeClients.size}", fontWeight = FontWeight.Bold) } }
            }
            TabRow(selectedTabIndex = when(tab){"client"->0;"project"->1;"income"->2;else->0}) {
                Tab(selected = tab == "client", onClick = { tab = "client" }, text = { Text("客户") })
                Tab(selected = tab == "project", onClick = { tab = "project" }, text = { Text("项目") })
                Tab(selected = tab == "income", onClick = { tab = "income" }, text = { Text("收入") })
            }
            when (tab) {
                "client" -> LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(clients) { c ->
                        Card { Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Text(c.name, fontWeight = FontWeight.Bold)
                            if (c.industry.isNotBlank()) Text(c.industry, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (c.note.isNotBlank()) Text(c.note, style = MaterialTheme.typography.bodySmall)
                        } }
                    }
                }
                "project" -> LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(projects) { p ->
                        val client = clients.find { it.id == p.clientId }
                        Card { Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text(p.name, fontWeight = FontWeight.Bold); Text(client?.name ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            Text("¥${"%.0f".format(p.amount)}", fontWeight = FontWeight.Bold)
                            TextButton(onClick = { scope.launch { AppGraph.database.selfDao().upsertConsultProject(p.copy(status = if (p.status == "进行中") "已结束" else "进行中")) } }) { Text(p.status) }
                        } }
                    }
                }
                "income" -> LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(incomes) { i ->
                        Card { Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${i.client} · ${i.project}", fontWeight = FontWeight.Medium)
                                Text(DateUtils.formatDate(i.date), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("¥${"%.2f".format(i.amount)}", fontWeight = FontWeight.Bold)
                            TextButton(onClick = { scope.launch { AppGraph.database.selfDao().upsertConsultIncome(i.copy(received = !i.received)) } }) {
                                Text(if (i.received) "已收" else "未收", color = if (i.received) Color(0xFF2E7D32) else Color.Gray)
                            }
                        } }
                    }
                }
            }
        }
    }

    if (showAdd) ConsultAddDialog(tab, clients, projects, { showAdd = false }) { item ->
        scope.launch {
            when (item) {
                is ConsultClient -> AppGraph.database.selfDao().upsertConsultClient(item)
                is ConsultProject -> AppGraph.database.selfDao().upsertConsultProject(item)
                is ConsultIncome -> AppGraph.database.selfDao().upsertConsultIncome(item)
            }
        }; showAdd = false
    }
}

@Composable private fun ConsultAddDialog(tab: String, clients: List<ConsultClient>, projects: List<ConsultProject>, onDismiss: () -> Unit, onSave: (Any) -> Unit) {
    var name by remember { mutableStateOf("") }
    var industry by remember { mutableStateOf("") }
    var projectName by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var clientName by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    AlertDialog(onDismissRequest = onDismiss, title = { Text(when(tab){"client"->"添加客户";"project"->"添加项目";"income"->"添加收入";else->"添加"}) },
        text = { Column {
            if (tab == "client") {
                OutlinedTextField(name, { name = it }, label = { Text("客户名") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(industry, { industry = it }, label = { Text("行业") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(note, { note = it }, label = { Text("备注") }, modifier = Modifier.fillMaxWidth())
            } else if (tab == "project") {
                OutlinedTextField(clientName, { clientName = it }, label = { Text("客户名") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(projectName, { projectName = it }, label = { Text("项目名") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(amount, { amount = it }, label = { Text("金额") }, modifier = Modifier.fillMaxWidth())
            } else {
                OutlinedTextField(clientName, { clientName = it }, label = { Text("客户名") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(projectName, { projectName = it }, label = { Text("项目名") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(amount, { amount = it }, label = { Text("金额") }, modifier = Modifier.fillMaxWidth())
            }
        } },
        confirmButton = { TextButton(onClick = {
            when (tab) {
                "client" -> onSave(ConsultClient(name = name.ifBlank { "未命名" }, industry = industry, note = note))
                "project" -> {
                    val existing = clients.firstOrNull { it.name == clientName }
                    val cid = existing?.id ?: 0L
                    if (existing == null && clientName.isNotBlank()) { /* 自动创建客户 */ }
                    onSave(ConsultProject(clientId = cid, name = projectName.ifBlank { "未命名" }, amount = amount.toDoubleOrNull() ?: 0.0))
                }
                "income" -> onSave(ConsultIncome(date = DateUtils.startOfToday(), client = clientName, project = projectName, amount = amount.toDoubleOrNull() ?: 0.0))
            }
        }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}
