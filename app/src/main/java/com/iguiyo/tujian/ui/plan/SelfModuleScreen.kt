package com.iguiyo.tujian.ui.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.data.db.entity.PlanGoal
import com.iguiyo.tujian.ui.Routes
import com.iguiyo.tujian.ui.components.themedAccent
import com.iguiyo.tujian.ui.components.toast
import com.iguiyo.tujian.ui.theme.ThemedCard
import com.iguiyo.tujian.ui.theme.styleTokens
import com.iguiyo.tujian.util.DateUtils
import kotlinx.coroutines.launch

private data class ModuleMeta(val key: String, val emoji: String, val name: String, val desc: String, val color: Color)

private val ALL_MODULES = listOf(
    ModuleMeta("fitness", "🏃", "健身", "跑步/力量/拉伸等运动计划", Color(0xFFE53935)),
    ModuleMeta("diet", "🍚", "饮食", "早/午/晚/加餐/水/水果", Color(0xFFFB8C00)),
    ModuleMeta("dev", "💻", "开发", "项目进度/任务/备注", Color(0xFF1E88E5)),
    ModuleMeta("media", "🎬", "自媒体", "选题/发布/数据/收益", Color(0xFF8E24AA)),
    ModuleMeta("consult", "🤝", "咨询", "客户/项目/沟通/收入", Color(0xFF00897B)),
    ModuleMeta("game", "🎮", "游戏", "游戏列表/游玩时长/记录", Color(0xFF6D4C41)),
    ModuleMeta("plan", "📋", "通用", "不属于其它板块的计划", Color(0xFF2F5D50))
)

/**
 * 板块计划页：从首页宫格点进来，管理这一板块今天的全部计划。
 * 与首页共用一行式计划行（一键打卡），新建走模板或完整表单。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelfModuleScreen(navController: NavHostController, moduleKey: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val syncReminder = rememberPlanReminderSync()
    val meta = ALL_MODULES.firstOrNull { it.key == moduleKey } ?: ALL_MODULES.last()
    val plans by AppGraph.planRepository.allPlans.collectAsStateWithLifecycle(initialValue = emptyList())
    val today = DateUtils.startOfToday()
    // 只订阅今天的打卡，避免历史数据全量刷新
    val checkIns by remember(today) {
        AppGraph.planRepository.checkInsBetween(today, DateUtils.addDays(today, 1) - 1)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val modulePlans = plans.filter {
        it.selfModule == moduleKey && !it.archived &&
            if (it.planDate != 0L) DateUtils.startOfDay(it.planDate) == today
            else AppGraph.planRepository.isExpectedDay(it, today)
    }
    val todayIds = modulePlans.map { it.id }.toSet()
    // 不在今天的计划（每周未到日子 / 已过期的仅今天）也要能进详情，否则无法编辑或删除
    val otherPlans = plans.filter {
        it.selfModule == moduleKey && !it.archived && it.id !in todayIds
    }
    val todaySums = remember(checkIns, today) {
        checkIns.filter { DateUtils.startOfDay(it.checkDate) == today }
            .groupBy { it.planId }
            .mapValues { entry -> entry.value.sumOf { it.value } }
    }
    val accent = themedAccent(meta.color)
    val done = modulePlans.count {
        val target = if (it.targetValue <= 0.0) 1.0 else it.targetValue
        (todaySums[it.id] ?: 0.0) >= target
    }

    var showTemplates by remember { mutableStateOf(false) }
    var showEditor by remember { mutableStateOf(false) }

    fun fastCheck(plan: PlanGoal) {
        scope.launch {
            val before = todaySums[plan.id] ?: 0.0
            val added = AppGraph.planRepository.fastCheckIn(plan)
            context.toast(fastCheckToast(plan, before, added))
        }
    }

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
                    IconButton(onClick = { showTemplates = true }) {
                        Icon(Icons.Filled.Add, contentDescription = "添加计划")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                // 本板块今日完成进度
                ThemedCard(
                    modifier = Modifier.fillMaxWidth(),
                    tint = meta.color,
                    contentPadding = PaddingValues(0.dp),
                    radius = 16.dp
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) { Text(meta.emoji, style = MaterialTheme.typography.bodyMedium) }
                            Spacer(Modifier.size(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "今日完成 $done / ${modulePlans.size}",
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                )
                                Text(
                                    meta.desc,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = styleTokens().body
                                )
                            }
                        }
                        if (modulePlans.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = {
                                    if (modulePlans.isEmpty()) 0f
                                    else done.toFloat() / modulePlans.size
                                },
                                modifier = Modifier.fillMaxWidth().height(5.dp),
                                color = accent,
                                trackColor = accent.copy(alpha = 0.12f)
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    "点右侧圆形按钮即可打卡；写备注、配图、补录历史日期在计划详情里",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            if (modulePlans.isEmpty()) {
                item {
                    ThemedCard(
                        modifier = Modifier.fillMaxWidth(),
                        tint = meta.color,
                        contentPadding = PaddingValues(0.dp),
                        radius = 16.dp
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "今天还没有计划",
                                fontWeight = FontWeight.Medium,
                                color = styleTokens().body
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "点右上 ＋ 从常用模板一键添加",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                item {
                    ThemedCard(
                        modifier = Modifier.fillMaxWidth(),
                        tint = meta.color,
                        contentPadding = PaddingValues(vertical = 4.dp),
                        radius = 16.dp
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            modulePlans.forEach { plan ->
                                PlanRow(
                                    plan = plan,
                                    value = todaySums[plan.id] ?: 0.0,
                                    done = (todaySums[plan.id] ?: 0.0) >=
                                        (if (plan.targetValue <= 0.0) 1.0 else plan.targetValue),
                                    onFastCheck = { fastCheck(plan) },
                                    onOpen = { navController.navigate(Routes.planDetail(plan.id)) }
                                )
                            }
                        }
                    }
                }
            }

            if (otherPlans.isNotEmpty()) {
                item {
                    ThemedCard(
                        modifier = Modifier.fillMaxWidth(),
                        tint = meta.color,
                        contentPadding = PaddingValues(vertical = 4.dp),
                        radius = 16.dp
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(
                                "不在今天（${otherPlans.size}）",
                                style = MaterialTheme.typography.labelMedium,
                                color = styleTokens().body,
                                modifier = Modifier.padding(start = 14.dp, top = 6.dp, bottom = 2.dp)
                            )
                            otherPlans.forEach { plan ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { navController.navigate(Routes.planDetail(plan.id)) }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(plan.icon, style = MaterialTheme.typography.bodyMedium)
                                    Spacer(Modifier.size(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            plan.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1
                                        )
                                        Text(
                                            if (plan.planDate != 0L) {
                                                "仅 ${DateUtils.formatDate(plan.planDate)}"
                                            } else {
                                                cycleLabel(plan)
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = styleTokens().body
                                        )
                                    }
                                    Text("›", color = styleTokens().body)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    TextButton(onClick = { showTemplates = true }) { Text("＋ 从模板添加") }
                    TextButton(onClick = { showEditor = true }) { Text("自定义计划") }
                }
            }

            if (moduleKey != "plan") {
                item {
                    TextButton(
                        onClick = {
                            when (moduleKey) {
                                "fitness" -> navController.navigate(Routes.SELF_FITNESS)
                                "diet" -> navController.navigate(Routes.SELF_DIET)
                                "dev" -> navController.navigate(Routes.SELF_DEV)
                                "media" -> navController.navigate(Routes.SELF_MEDIA)
                                "consult" -> navController.navigate(Routes.SELF_CONSULT)
                                "game" -> navController.navigate(Routes.SELF_GAME)
                            }
                        }
                    ) { Text("查看${meta.name}记录 ›") }
                }
            }
        }
    }

    if (showTemplates) {
        PlanTemplatePicker(
            moduleKey = moduleKey,
            moduleName = meta.name,
            existingNames = modulePlans.map { it.name }.toSet(),
            onAdd = { plan ->
                scope.launch {
                    val id = AppGraph.planRepository.createPlan(plan)
                    syncReminder(plan.copy(id = id))
                    context.toast("已添加「${plan.name}」")
                }
            },
            onCustom = {
                showTemplates = false
                showEditor = true
            },
            onDismiss = { showTemplates = false }
        )
    }

    if (showEditor) {
        PlanEditorDialog(
            existing = null,
            moduleKey = moduleKey,
            onDismiss = { showEditor = false },
            onSave = { plan ->
                scope.launch {
                    val id = AppGraph.planRepository.createPlan(plan.copy(selfModule = moduleKey))
                    syncReminder(plan.copy(id = id, selfModule = moduleKey))
                    showEditor = false
                    context.toast("已保存")
                }
            }
        )
    }
}
