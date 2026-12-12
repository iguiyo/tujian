package com.iguiyo.tujian.ui.plan

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.data.db.entity.PlanGoal
import com.iguiyo.tujian.data.model.TrackType
import com.iguiyo.tujian.ui.Routes
import com.iguiyo.tujian.ui.components.toast
import com.iguiyo.tujian.ui.theme.ThemedCard
import com.iguiyo.tujian.ui.theme.styleTokens
import com.iguiyo.tujian.util.DateUtils
import kotlinx.coroutines.launch

private data class ModuleMeta(val key: String, val emoji: String, val name: String, val desc: String)

private val ALL_MODULES = listOf(
    ModuleMeta("plan", "📋", "今日计划", "每日任务追踪"),
    ModuleMeta("fitness", "🏃", "健身打卡", "跑步/力量/拉伸等运动记录"),
    ModuleMeta("diet", "🍚", "饮食计划", "早/午/晚/加餐/水/水果"),
    ModuleMeta("dev", "💻", "开发工作", "项目进度/任务/备注"),
    ModuleMeta("media", "🎬", "自媒体", "选题/发布/数据/收益"),
    ModuleMeta("consult", "🤝", "咨询工作", "客户/项目/沟通/收入"),
    ModuleMeta("game", "🎮", "游戏娱乐", "游戏列表/游玩时长/记录")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelfModuleScreen(navController: NavHostController, moduleKey: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val meta = ALL_MODULES.firstOrNull { it.key == moduleKey } ?: ALL_MODULES.first()
    val plans by AppGraph.planRepository.allPlans.collectAsStateWithLifecycle(initialValue = emptyList())
    val checkIns by AppGraph.planRepository.allCheckIns.collectAsStateWithLifecycle(initialValue = emptyList())
    val modulePlans = plans.filter { it.selfModule == moduleKey && !it.archived }
    val today = DateUtils.startOfToday()
    val todaySums = remember(checkIns, today) {
        checkIns.filter { DateUtils.startOfDay(it.checkDate) == today }
            .groupBy { it.planId }
            .mapValues { entry -> entry.value.sumOf { it.value } }
    }
    var showAdd by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(meta.emoji)
                        Spacer(Modifier.size(8.dp))
                        Text(meta.name)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { showAdd = true }) {
                        Icon(Icons.Filled.Add, contentDescription = "添加目标")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(meta.desc, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (modulePlans.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("${meta.emoji} ${meta.name}", style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(8.dp))
                        Text("还没有目标，点右上角 + 添加", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                items(modulePlans) { plan ->
                    val target = if (plan.targetValue <= 0.0) 1.0 else plan.targetValue
                    ModulePlanCard(
                        plan = plan,
                        value = todaySums[plan.id] ?: 0.0,
                        done = (todaySums[plan.id] ?: 0.0) >= target,
                        onCheck = {
                            scope.launch {
                                val added = AppGraph.planRepository.quickCheckIn(plan, today)
                                context.toast(if (added) "今日打卡成功" else "今日已打卡")
                            }
                        },
                        onClick = { navController.navigate(Routes.planDetail(plan.id)) }
                    )
                }
            }
        }
    }

    if (showAdd) {
        AddPlanDialog(
            moduleKey = moduleKey,
            onDismiss = { showAdd = false },
            onSave = { plan ->
                scope.launch {
                    AppGraph.planRepository.createPlan(plan.copy(selfModule = moduleKey))
                    showAdd = false
                }
            }
        )
    }
}

@Composable
private fun ModulePlanCard(plan: PlanGoal, value: Double, done: Boolean, onCheck: () -> Unit, onClick: () -> Unit) {
    val tokens = styleTokens()
    ThemedCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = PaddingValues(0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(plan.icon, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.size(10.dp))
            Column(Modifier.weight(1f)) {
                Text(plan.name, fontWeight = FontWeight.Medium, color = tokens.title)
                Text(
                    "今日 ${fmt(value)}/${fmt(plan.targetValue)}${plan.unit} · ${plan.trackType}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (done) MaterialTheme.colorScheme.primary else tokens.body
                )
            }
            if (done) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = "今日已打卡",
                    tint = MaterialTheme.colorScheme.primary
                )
            } else {
                IconButton(onClick = onCheck) {
                    Icon(Icons.Filled.Add, contentDescription = "打卡")
                }
            }
        }
    }
}

private fun fmt(v: Double): String =
    if (v % 1.0 == 0.0) v.toInt().toString() else String.format("%.1f", v)

@Composable
private fun AddPlanDialog(
    moduleKey: String,
    onDismiss: () -> Unit,
    onSave: (PlanGoal) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("🎯") }
    var unit by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("1") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加目标") },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("目标名称") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = icon, onValueChange = { icon = it }, label = { Text("Emoji 图标") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("单位（如：次、分钟、杯）") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = target, onValueChange = { target = it }, label = { Text("每日目标值") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val n = name.trim()
                    if (n.isBlank()) return@TextButton
                    val tgt = target.toDoubleOrNull() ?: 1.0
                    onSave(
                        PlanGoal(
                            name = n,
                            icon = icon.ifBlank { "🎯" },
                            unit = unit,
                            targetValue = tgt,
                            trackType = TrackType.CUSTOM,
                            selfModule = moduleKey
                        )
                    )
                },
                enabled = name.isNotBlank()
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
