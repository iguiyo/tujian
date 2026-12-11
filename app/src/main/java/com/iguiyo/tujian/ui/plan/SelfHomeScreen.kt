package com.iguiyo.tujian.ui.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.data.db.entity.PlanGoal
import com.iguiyo.tujian.data.model.CategoryProgress
import com.iguiyo.tujian.data.model.CollectLevel
import com.iguiyo.tujian.data.model.GalleryProgress
import com.iguiyo.tujian.ui.Routes
import com.iguiyo.tujian.ui.components.toast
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val plans by AppGraph.planRepository.allPlans.collectAsStateWithLifecycle(initialValue = emptyList())
    val checkIns by AppGraph.planRepository.allCheckIns.collectAsStateWithLifecycle(initialValue = emptyList())
    // 图鉴收集进度：与图鉴板块共用同一个 Room Flow，任一侧变更都会实时刷新
    val galleryProgress by AppGraph.galleryRepository.progress
        .collectAsStateWithLifecycle(initialValue = GalleryProgress())

    val today = DateUtils.startOfToday()
    val activePlans = remember(plans) { plans.filter { !it.archived } }
    /** planId -> 今日累计值 */
    val todaySums = remember(checkIns, today) {
        checkIns.filter { DateUtils.startOfDay(it.checkDate) == today }
            .groupBy { it.planId }
            .mapValues { entry -> entry.value.sumOf { it.value } }
    }
    fun achieved(plan: PlanGoal): Boolean {
        val target = if (plan.targetValue <= 0.0) 1.0 else plan.targetValue
        return (todaySums[plan.id] ?: 0.0) >= target
    }

    fun openModule(key: String) {
        when (key) {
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(greeting(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                        Text(
                            DateUtils.format(today) + " " + DateUtils.weekdayName(today),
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
                    Text(
                        "self 模块",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        MODULES.chunked(2).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { m ->
                                    val modulePlans = activePlans.filter { it.selfModule == m.key }
                                    Box(Modifier.weight(1f)) {
                                        ModuleCard(
                                            m = m,
                                            planCount = modulePlans.size,
                                            doneCount = modulePlans.count { achieved(it) },
                                            onClick = { openModule(m.key) }
                                        )
                                    }
                                }
                                if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // 全模块总览：把各二级模块的计划汇总到一处，避免漏打卡
            item {
                Section(title = "📋 今日计划 · 全模块") {
                    if (activePlans.isEmpty()) {
                        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("还没有计划，点上方模块卡片添加", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        val expected = activePlans.filter { AppGraph.planRepository.isExpectedDay(it, today) }
                        val doneCount = expected.count { achieved(it) }
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "今日已完成 $doneCount / ${expected.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.weight(1f))
                                Text(
                                    "点 + 快速打卡",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            MODULES.forEach { m ->
                                val groupPlans = activePlans.filter { it.selfModule == m.key }
                                if (groupPlans.isNotEmpty()) {
                                    Spacer(Modifier.height(10.dp))
                                    ModuleGroupHeader(
                                        m = m,
                                        done = groupPlans.count { achieved(it) },
                                        total = groupPlans.size,
                                        onClick = { openModule(m.key) }
                                    )
                                    groupPlans.forEach { plan ->
                                        Spacer(Modifier.height(6.dp))
                                        PlanQuickRow(
                                            plan = plan,
                                            value = todaySums[plan.id] ?: 0.0,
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
                    }
                }
            }

            // 图鉴收集：与图鉴板块双向联动的成就/收集模块
            item {
                Section(title = "🏠 图鉴收集") {
                    if (galleryProgress.isEmpty) {
                        Column(
                            Modifier.fillMaxWidth().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("还没有图鉴栏目", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            TextButton(onClick = { navController.navigate(Routes.GALLERY) }) { Text("去图鉴新建") }
                        }
                    } else {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "已解锁 ${galleryProgress.unlockedCategories}/${galleryProgress.totalCategories} 个栏目",
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    "共 ${galleryProgress.totalRecords} 条 · 今日 +${galleryProgress.todayRecords}",
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { galleryProgress.unlockRatio.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(6.dp)
                            )
                            galleryProgress.categories.forEach { item ->
                                Spacer(Modifier.height(6.dp))
                                CategoryProgressRow(item) {
                                    navController.navigate(Routes.galleryDetail(item.categoryId))
                                }
                            }
                        }
                    }
                }
            }

            item { TodayRecordsSection(galleryToday = galleryProgress.todayRecords) }

            item { Spacer(Modifier.height(60.dp)) }
        }
    }
}

/** 各二级模块今日实际记录汇总（与打卡计划联动，但统计数据来自真实记录表） */
@Composable
private fun TodayRecordsSection(galleryToday: Int) {
    val today = DateUtils.startOfToday()
    val dayEnd = DateUtils.addDays(today, 1) - 1
    val dao = remember { AppGraph.database.selfDao() }
    val fitnessLogs by remember(today) { dao.fitnessBetween(today, dayEnd) }
        .collectAsStateWithLifecycle(emptyList())
    val dietLogs by remember(today) { dao.dietOfDay(today) }
        .collectAsStateWithLifecycle(emptyList())
    val gameRecords by remember(today) { dao.gameRecordsBetween(today, dayEnd) }
        .collectAsStateWithLifecycle(emptyList())
    val consultIncomes by remember { dao.consultIncomes() }
        .collectAsStateWithLifecycle(emptyList())
    val mediaVideos by remember { dao.mediaVideos() }
        .collectAsStateWithLifecycle(emptyList())
    val devProjects by remember { dao.devProjects() }
        .collectAsStateWithLifecycle(emptyList())

    val lines = buildList {
        if (fitnessLogs.isNotEmpty()) {
            add("🏃 健身：${fitnessLogs.size} 条 · ${fitnessLogs.sumOf { it.durationMin }} 分钟")
        }
        if (dietLogs.isNotEmpty()) add("🍚 饮食：${dietLogs.size} 条记录")
        val ongoing = devProjects.count { it.status == "进行中" }
        if (ongoing > 0) add("💻 开发：进行中项目 $ongoing 个")
        val published = mediaVideos.count { DateUtils.startOfDay(it.publishDate) == today }
        if (published > 0) add("🎬 自媒体：今日发布 $published 条")
        val income = consultIncomes.filter { DateUtils.startOfDay(it.date) == today }.sumOf { it.amount }
        if (income > 0) add("🤝 咨询：今日收入 ${money(income)}")
        val gameMinutes = gameRecords.sumOf { it.durationMin }
        if (gameMinutes > 0) add("🎮 游戏：$gameMinutes 分钟")
        if (galleryToday > 0) add("🏠 图鉴：今日新增 $galleryToday 条记录")
    }

    Section(title = "📊 今日记录") {
        if (lines.isEmpty()) {
            Text("今天还没有模块记录", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        } else {
            Column { lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) } }
        }
    }
}

@Composable
private fun CategoryProgressRow(item: CategoryProgress, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(levelEmoji(item.level), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.size(8.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, fontWeight = FontWeight.Medium, maxLines = 1)
                Text(
                    buildString {
                        append(if (item.unlocked) "${item.recordCount} 条记录" else "暂无记录")
                        if (item.todayCount > 0) append(" · 今日 +${item.todayCount}")
                        if (item.activeDays > 0) append(" · ${item.activeDays} 天")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                item.level.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (item.unlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(" ›", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun levelEmoji(level: CollectLevel): String = when (level) {
    CollectLevel.LOCKED -> "🔒"
    CollectLevel.STARTED -> "🌱"
    CollectLevel.GROWING -> "🌿"
    CollectLevel.RICH -> "🌳"
}

@Composable
private fun ModuleCard(m: SelfModule, planCount: Int, doneCount: Int, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(100.dp),
        colors = CardDefaults.cardColors(containerColor = m.color.copy(alpha = 0.15f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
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
                    Text(
                        "今日 $doneCount/$planCount 个目标",
                        style = MaterialTheme.typography.labelSmall,
                        color = m.color
                    )
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    androidx.compose.material3.Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.size(12.dp))
            content()
        }
    }
}

@Composable
private fun ModuleGroupHeader(m: SelfModule, done: Int, total: Int, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("${m.emoji} ${m.name}", fontWeight = FontWeight.Medium, color = m.color, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.weight(1f))
        Text(
            "$done/$total",
            style = MaterialTheme.typography.labelSmall,
            color = if (done >= total) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PlanQuickRow(plan: PlanGoal, value: Double, onCheck: () -> Unit, onClick: () -> Unit) {
    val target = if (plan.targetValue <= 0.0) 1.0 else plan.targetValue
    val done = value >= target
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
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
                    if (done) {
                        "✓ 今日已打卡 ${quickValue(value)}/${quickValue(target)}${plan.unit}"
                    } else {
                        "今日 ${quickValue(value)}/${quickValue(target)}${plan.unit}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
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

private fun quickValue(v: Double): String =
    if (v % 1.0 == 0.0) v.toInt().toString() else String.format("%.1f", v)

private fun money(v: Double): String =
    if (v % 1.0 == 0.0) "¥${v.toInt()}" else String.format("¥%.2f", v)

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
