package com.iguiyo.tujian.ui.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.data.db.entity.PlanCheckIn
import com.iguiyo.tujian.data.db.entity.PlanGoal
import com.iguiyo.tujian.ui.Routes
import com.iguiyo.tujian.util.DateUtils
import kotlinx.coroutines.launch
import java.time.LocalTime

private data class SelfModule(
    val key: String, val emoji: String, val name: String, val desc: String, val color: Color
)

private val MODULES = listOf(
    SelfModule("plan",    "📋", "今日计划", "每日任务追踪",    Color(0xFF2F5D50)),
    SelfModule("fitness", "🏃", "健身打卡", "跑步/力量/拉伸",  Color(0xFFE53935)),
    SelfModule("diet",    "🍚", "饮食计划", "早/午/晚/加餐",   Color(0xFFFB8C00)),
    SelfModule("dev",     "💻", "开发工作", "项目 + 任务",     Color(0xFF1E88E5)),
    SelfModule("media",   "🎬", "自媒体",   "选题/发布/收益",   Color(0xFF8E24AA)),
    SelfModule("consult", "🤝", "咨询工作", "客户/收入",       Color(0xFF00897B)),
    SelfModule("game",    "🎮", "游戏娱乐", "游戏/时长/记录",   Color(0xFF6D4C41)),
    SelfModule("gallery", "🏠", "图鉴总览", "分类媒体记录",     Color(0xFF3949AB))
)

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SelfHomeScreen(navController: NavHostController) {
    val scope = rememberCoroutineScope()
    val plans by AppGraph.planRepository.allPlans.collectAsStateWithLifecycle(initialValue = emptyList())

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(greeting(), style = MaterialTheme.typography.titleMedium)
                        Text(
                            DateUtils.format(DateUtils.startOfToday()),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text("self 模块", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MODULES.forEach { m ->
                            ModuleCard(m, plans.filter { it.selfModule == m.key }.size) {
                                when (m.key) {
                                    "plan" -> navController.navigate(Routes.SELF_PLAN)
                                    "fitness" -> navController.navigate(Routes.SELF_FITNESS)
                                    "diet" -> navController.navigate(Routes.SELF_DIET)
                                    "dev" -> navController.navigate(Routes.SELF_DEV)
                                    "media" -> navController.navigate(Routes.SELF_MEDIA)
                                    "consult" -> navController.navigate(Routes.SELF_CONSULT)
                                    "game" -> navController.navigate(Routes.SELF_GAME)
                                    "gallery" -> navController.navigate(Routes.GALLERY)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Section(title = "📋 今日计划快速打卡") {
                    val modulePlans = plans.filter { it.selfModule == "plan" }
                    if (modulePlans.isEmpty()) {
                        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("还没有今日计划", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        Column {
                            modulePlans.forEach { plan ->
                                PlanQuickRow(
                                    plan = plan,
                                    onCheck = {
                                        scope.launch {
                                            AppGraph.planRepository.addCheckIn(
                                                PlanCheckIn(
                                                    planId = plan.id,
                                                    checkDate = DateUtils.startOfToday(),
                                                    value = plan.targetValue
                                                )
                                            )
                                        }
                                    },
                                    onClick = { navController.navigate(Routes.planDetail(plan.id)) }
                                )
                                Spacer(Modifier.height(6.dp))
                            }
                        }
                    }
                }
            }

            item {
                Section(title = "📊 今日统计") {
                    var summary by remember { mutableStateOf(listOf<String>()) }
                    LaunchedEffect(plans) {
                        val lines = mutableListOf<String>()
                        val today = DateUtils.startOfToday()
                        MODULES.forEach { m ->
                            val mPlans = plans.filter { it.selfModule == m.key }
                            if (mPlans.isNotEmpty()) {
                                val done = mutableListOf<String>()
                                val pending = mutableListOf<String>()
                                mPlans.forEach { plan ->
                                    val sum = AppGraph.planRepository.todaySum(plan.id)
                                    if (sum >= plan.targetValue) done.add(plan.name)
                                    else if (sum > 0) pending.add("${plan.name} ${sum}/${plan.targetValue}${plan.unit}")
                                }
                                if (done.isNotEmpty()) lines.add("✅ ${m.emoji} ${m.name}: ${done.joinToString(", ")}")
                                if (pending.isNotEmpty()) lines.add("⏳ ${m.emoji} ${m.name}: ${pending.joinToString(", ")}")
                            }
                        }
                        summary = if (lines.isEmpty()) listOf("今天还没有打卡记录哦") else lines
                    }
                    Column {
                        summary.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }

            item { Spacer(Modifier.height(60.dp)) }
        }
    }
}

@Composable
private fun ModuleCard(m: SelfModule, planCount: Int, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(100.dp),
        colors = CardDefaults.cardColors(containerColor = m.color.copy(alpha = 0.15f))
    ) {
        Column(
            Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.emoji, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.size(6.dp))
                Text(m.name, fontWeight = FontWeight.SemiBold, color = m.color)
            }
            Column {
                Text(m.desc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (planCount > 0) {
                    Text("$planCount 个目标", style = MaterialTheme.typography.labelSmall, color = m.color)
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.size(12.dp))
            content()
        }
    }
}

@Composable
private fun PlanQuickRow(plan: PlanGoal, onCheck: () -> Unit, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(plan.icon, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.size(8.dp))
            Column(Modifier.weight(1f)) {
                Text(plan.name, fontWeight = FontWeight.Medium)
                Text(
                    "目标 ${plan.targetValue}${plan.unit}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onCheck) {
                Icon(Icons.Filled.Add, contentDescription = "打卡")
            }
        }
    }
}

private fun greeting(): String {
    val h = LocalTime.now().hour
    return when {
        h < 6 -> "凌晨好"
        h < 12 -> "早上好"
        h < 14 -> "中午好"
        h < 18 -> "下午好"
        else -> "晚上好"
    }
}
