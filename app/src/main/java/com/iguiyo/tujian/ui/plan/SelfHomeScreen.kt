package com.iguiyo.tujian.ui.plan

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
            // ===== 模块入口 =====
            item {
                ModuleGrid(navController)
            }

            // ===== 今日计划（数值打卡）=====
            item {
                Section(title = "📋 今日计划") {
                    if (plans.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("还没有计划", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.size(8.dp))
                            TextButton(onClick = { navController.navigate(Routes.PLAN_DETAIL.replace("{planId}", "0")) }) {
                                Text("➕ 添加第一个计划")
                            }
                        }
                    } else {
                        Column {
                            plans.forEach { plan ->
                                PlanTodayRow(
                                    plan = plan,
                                    onClick = { navController.navigate(Routes.planDetail(plan.id)) },
                                    onQuickCheck = {
                                        scope.launch {
                                            AppGraph.planRepository.addCheckIn(
                                                PlanCheckIn(
                                                    planId = plan.id,
                                                    checkDate = DateUtils.startOfToday(),
                                                    value = plan.targetValue
                                                )
                                            )
                                        }
                                    }
                                )
                                Spacer(Modifier.height(6.dp))
                            }
                        }
                    }
                }
            }

            // ===== 今日统计 =====
            item {
                Section(title = "📊 今日统计") {
                    val today = DateUtils.startOfToday()
                    var summary by remember { mutableStateOf("") }
                    LaunchedEffect(plans) {
                        if (plans.isNotEmpty()) {
                            val parts = mutableListOf<String>()
                            plans.forEach { plan ->
                                val sum = AppGraph.planRepository.todaySum(plan.id)
                                if (sum >= plan.targetValue) parts.add("✅ ${plan.name} ${sum}${plan.unit}")
                                else if (sum > 0) parts.add("⏳ ${plan.name} ${sum}/${plan.targetValue}${plan.unit}")
                            }
                            summary = if (parts.isEmpty()) "今天还没有打卡记录哦" else parts.joinToString("\n")
                        } else {
                            summary = "今天还没有打卡记录哦"
                        }
                    }
                    Text(summary.ifBlank { "今天还没有打卡记录哦" }, style = MaterialTheme.typography.bodyMedium)
                }
            }

            // ===== 快捷入口 =====
            item {
                Section(title = "🎯 快捷入口") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickEntryCard(
                            emoji = "🏃",
                            title = "健身打卡",
                            onClick = { navController.navigate(Routes.planDetail(plans.firstOrNull()?.id ?: 0L)) },
                            modifier = Modifier.weight(1f)
                        )
                        QuickEntryCard(
                            emoji = "🏠",
                            title = "图鉴",
                            onClick = { navController.navigate(Routes.GALLERY) },
                            modifier = Modifier.weight(1f)
                        )
                        QuickEntryCard(
                            emoji = "🤖",
                            title = "AI 对话",
                            onClick = { navController.navigate(Routes.AI) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(60.dp)) }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.size(12.dp))
            content()
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ModuleGrid(navController: NavHostController) {
    val entries = listOf(
        "📋 计划" to { navController.navigate(Routes.PLAN_DETAIL.replace("{planId}", "0")) },
        "🏠 图鉴" to { navController.navigate(Routes.GALLERY) },
        "🤖 AI" to { navController.navigate(Routes.AI) },
        "💻 开发" to { navController.navigate(Routes.PROFILE) },
        "🎮 游戏" to { navController.navigate(Routes.PROFILE) },
        "🏃 健身" to { navController.navigate(Routes.PLAN_DETAIL.replace("{planId}", "0")) },
        "🍚 饮食" to { navController.navigate(Routes.PROFILE) },
        "⚙️ 设置" to { navController.navigate(Routes.PROFILE) }
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        entries.forEach { (label, onClick) ->
            FilterChip(selected = false, onClick = onClick, label = { Text(label) })
        }
    }
}

@Composable
private fun QuickEntryCard(emoji: String, title: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(onClick = onClick, modifier = modifier) {
        Column(Modifier.padding(12.dp)) {
            Text(emoji, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.size(4.dp))
            Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun PlanTodayRow(plan: PlanGoal, onClick: () -> Unit, onQuickCheck: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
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
            IconButton(onClick = { onQuickCheck() }) {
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
