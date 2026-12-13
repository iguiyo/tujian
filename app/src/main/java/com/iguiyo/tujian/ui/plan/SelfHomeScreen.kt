package com.iguiyo.tujian.ui.plan

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.data.db.entity.PlanGoal
import com.iguiyo.tujian.data.model.TrackType
import com.iguiyo.tujian.ui.Routes
import com.iguiyo.tujian.ui.components.AppSection
import com.iguiyo.tujian.ui.components.ConfirmDialog
import com.iguiyo.tujian.ui.components.themedAccent
import com.iguiyo.tujian.ui.components.toast
import com.iguiyo.tujian.ui.theme.ThemedCard
import com.iguiyo.tujian.ui.theme.styleTokens
import com.iguiyo.tujian.util.DateUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private data class SelfModule(
    val key: String,
    val emoji: String,
    val name: String,
    val color: Color
)

private val MODULES = listOf(
    SelfModule("fitness", "🏃", "健身", Color(0xFFE53935)),
    SelfModule("diet", "🍚", "饮食", Color(0xFFFB8C00)),
    SelfModule("dev", "💻", "开发", Color(0xFF1E88E5)),
    SelfModule("media", "🎬", "自媒体", Color(0xFF8E24AA)),
    SelfModule("consult", "🤝", "咨询", Color(0xFF00897B)),
    SelfModule("game", "🎮", "游戏", Color(0xFF6D4C41)),
    SelfModule("plan", "📋", "通用", Color(0xFF2F5D50))
)
/** 宫格只展示 6 个实体板块；「通用」不再占卡片，计划并入今日计划统计 */
private val GRID_KEYS = MODULES.filter { it.key != "plan" }.map { it.key }

private fun moduleOf(key: String): SelfModule =
    MODULES.firstOrNull { it.key == key } ?: MODULES.last()

/** 板块顺序持久化：拖动排序后记住，下次进来保持 */
private object ModuleOrderStore {
    private const val PREF = "self_home"
    private const val KEY = "module_order"

    fun load(context: Context): List<String> {
        val saved = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getString(KEY, null)
            ?.split(",")
            ?.filter { it.isNotBlank() }
            .orEmpty()
        return (saved + GRID_KEYS).distinct().filter { it in GRID_KEYS }
    }

    fun save(context: Context, order: List<String>) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, order.joinToString(","))
            .apply()
    }
}

private fun fmt(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString()
    else String.format(Locale.getDefault(), "%.1f", v)

/** 首页顶部问候语 */
private fun greetingText(): String {
    val hour = java.time.LocalTime.now().hour
    return when {
        hour < 6 -> "凌晨好"
        hour < 12 -> "早上好"
        hour < 14 -> "中午好"
        hour < 18 -> "下午好"
        else -> "晚上好"
    }
}

/** 首页顶部日期：12月13日 周日 */
private fun greetingDateText(): String {
    val date = java.time.LocalDate.now()
    val weeks = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    return "${date.monthValue}月${date.dayOfMonth}日 ${weeks[date.dayOfWeek.value - 1]}"
}

/** 行内一键打卡的反馈文案 */
internal fun fastCheckToast(plan: PlanGoal, before: Double, added: Boolean): String {
    val target = if (plan.targetValue <= 0.0) 1.0 else plan.targetValue
    val step = (if (plan.stepValue > 0.0) plan.stepValue else 1.0)
        .coerceAtMost((target - before).coerceAtLeast(0.0))
    return when {
        added && plan.trackType == TrackType.BOOLEAN -> "已打卡"
        added && before + step >= target -> "已完成"
        added -> "已记录 +${fmt(step)}"
        plan.trackType == TrackType.BOOLEAN -> "今天已经打过卡了"
        else -> "今天已经达标了"
    }
}

/**
 * self 首页 = 今日计划主导览：
 * 今日完成进度 + 两列板块宫格（每个板块显示今日计划和一键打卡），
 * 点板块进入板块计划页，底部是各模块今日真实记录摘要。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelfHomeScreen(navController: NavHostController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val syncReminder = rememberPlanReminderSync()
    val plans by AppGraph.planRepository.allPlans.collectAsStateWithLifecycle(initialValue = emptyList())
    val today = DateUtils.startOfToday()
    // 只订阅今天的打卡：历史数据再多，首页也不会因为一次打卡全量重算
    val checkIns by remember(today) {
        AppGraph.planRepository.checkInsBetween(today, DateUtils.addDays(today, 1) - 1)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    var order by remember { mutableStateOf(ModuleOrderStore.load(context)) }
    var templateModule by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<PlanGoal?>(null) }
    var editorModule by remember { mutableStateOf<String?>(null) }
    var showOrder by remember { mutableStateOf(false) }
    var showArchived by remember { mutableStateOf(false) }
    var deleteArchiveTarget by remember { mutableStateOf<PlanGoal?>(null) }

    val activePlans = remember(plans) { plans.filter { !it.archived } }
    val archivedPlans = remember(plans) { plans.filter { it.archived } }
    // 「仅今天」只在该日期出现；其余计划按周期（每日/每周指定星期）判断今天是否该做
    val todayPlans = remember(activePlans, today) {
        activePlans.filter { plan ->
            if (plan.planDate != 0L) DateUtils.startOfDay(plan.planDate) == today
            else AppGraph.planRepository.isExpectedDay(plan, today)
        }
    }
    val todaySums = remember(checkIns) {
        checkIns.groupBy { it.planId }
            .mapValues { entry -> entry.value.sumOf { it.value } }
    }
    val targets = remember(todayPlans) {
        todayPlans.associate { it.id to (if (it.targetValue <= 0.0) 1.0 else it.targetValue) }
    }
    // 每条计划的完成比例，用来画卡内进度条与板块总进度
    val progressById = remember(todayPlans, todaySums, targets) {
        todayPlans.associate { plan ->
            val target = targets[plan.id] ?: 1.0
            plan.id to ((todaySums[plan.id] ?: 0.0) / target).coerceIn(0.0, 1.0).toFloat()
        }
    }
    // 达标判定与板块页保持一致：当日累计 >= 目标值
    val doneIds = remember(todayPlans, todaySums, targets) {
        todayPlans.filter { (todaySums[it.id] ?: 0.0) >= (targets[it.id] ?: 1.0) }
            .map { it.id }.toSet()
    }
    val todayIds = remember(todayPlans) { todayPlans.map { it.id }.toSet() }
    val otherCounts = remember(activePlans, todayIds) {
        activePlans.filter { it.id !in todayIds }.groupingBy { it.selfModule }.eachCount()
    }
    val plansByModule = remember(todayPlans) { todayPlans.groupBy { it.selfModule } }
    val doneCount = todayPlans.count { it.id in doneIds }

    fun openModule(key: String) {
        // Tab 切换动画期间忽略点击，避免点到上一个界面残留的卡片
        if (!com.iguiyo.tujian.ui.NavGuard.allowContentClick()) return
        navController.navigate(Routes.selfModule(key))
    }

    fun addTemplate(plan: PlanGoal) {
        scope.launch {
            val id = AppGraph.planRepository.createPlan(plan)
            syncReminder(plan.copy(id = id))
            context.toast("已添加「${plan.name}」")
        }
    }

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
                    Column {
                        Text(greetingText(), fontWeight = FontWeight.Bold)
                        Text(
                            greetingDateText(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    TextButton(onClick = { showOrder = true }) { Text("排序") }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                TodayOverviewCard(done = doneCount, total = todayPlans.size)
            }
            item {
                // 两列板块宫格：每张卡显示今日计划，可直接一键打卡
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    order.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { key ->
                                val modulePlans = plansByModule[key].orEmpty()
                                ModuleGridCard(
                                    modifier = Modifier.weight(1f),
                                    module = moduleOf(key),
                                    plans = modulePlans,
                                    values = todaySums,
                                    progress = progressById,
                                    doneIds = doneIds,
                                    otherCount = otherCounts[key] ?: 0,
                                    onOpen = { openModule(key) },
                                    onFastCheck = { fastCheck(it) },
                                    onAdd = { templateModule = key }
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            item {
                ModuleWideCard(
                    module = moduleOf("plan"),
                    plans = plansByModule["plan"].orEmpty(),
                    values = todaySums,
                    progress = progressById,
                    doneIds = doneIds,
                    onOpen = { openModule("plan") },
                    onAdd = { templateModule = "plan" }
                )
            }
            if (archivedPlans.isNotEmpty()) {
                item {
                    TextButton(onClick = { showArchived = !showArchived }) {
                        Text(
                            if (showArchived) "收起已归档（${archivedPlans.size}）"
                            else "已归档计划（${archivedPlans.size}）"
                        )
                    }
                }
                if (showArchived) {
                    items(archivedPlans, key = { "archived_${it.id}" }) { plan ->
                        ArchivedPlanRow(
                            plan = plan,
                            onRestore = {
                                scope.launch {
                                    // 过期的「仅今天」计划恢复后回到每天重复，否则恢复了也看不见
                                    val restored = if (plan.planDate != 0L &&
                                        DateUtils.startOfDay(plan.planDate) < today
                                    ) plan.copy(planDate = 0L) else plan
                                    if (restored != plan) AppGraph.planRepository.updatePlan(restored)
                                    AppGraph.planRepository.setArchived(restored, false)
                                    syncReminder(restored)
                                    context.toast(if (restored != plan) "已恢复为每天重复" else "已恢复")
                                }
                            },
                            onDelete = { deleteArchiveTarget = plan }
                        )
                    }
                }
            }
            item {
                TodayPlanSection(
                    plans = todayPlans,
                    values = todaySums,
                    doneIds = doneIds,
                    onOpenModule = { openModule(it) }
                )
            }
            item { TodayRecordsSection() }
        }
    }

    templateModule?.let { key ->
        PlanTemplatePicker(
            moduleKey = key,
            moduleName = moduleOf(key).name,
            existingNames = todayPlans.filter { it.selfModule == key }.map { it.name }.toSet(),
            onAdd = { addTemplate(it) },
            onCustom = {
                editorModule = key
                templateModule = null
            },
            onDismiss = { templateModule = null }
        )
    }

    if (editing != null || editorModule != null) {
        PlanEditorDialog(
            existing = editing,
            moduleKey = editorModule,
            onDismiss = { editing = null; editorModule = null },
            onSave = { plan ->
                scope.launch {
                    val id = if (plan.id == 0L) {
                        AppGraph.planRepository.createPlan(plan)
                    } else {
                        AppGraph.planRepository.updatePlan(plan)
                        plan.id
                    }
                    syncReminder(plan.copy(id = id))
                    editing = null
                    editorModule = null
                    context.toast("已保存")
                }
            }
        )
    }

    if (showOrder) {
        ModuleOrderDialog(
            initial = order,
            onDismiss = { showOrder = false },
            onSave = { newOrder ->
                order = newOrder
                ModuleOrderStore.save(context, newOrder)
                showOrder = false
            }
        )
    }

    deleteArchiveTarget?.let { plan ->
        ConfirmDialog(
            title = "删除计划",
            message = "「${plan.name}」的全部打卡记录都会被删除，且无法恢复。",
            confirmText = "删除",
            onConfirm = {
                scope.launch {
                    AppGraph.planRepository.deletePlan(plan)
                    cancelPlanReminder(plan.id)
                    deleteArchiveTarget = null
                    context.toast("已删除")
                }
            },
            onDismiss = { deleteArchiveTarget = null }
        )
    }
}

@Composable
private fun TodayOverviewCard(done: Int, total: Int) {
    val tokens = styleTokens()
    val ratio = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    ThemedCard(
        modifier = Modifier.fillMaxWidth(),
        tint = moduleOf("plan").color,
        contentPadding = PaddingValues(0.dp),
        radius = 18.dp
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("📋", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.size(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "今日完成 $done / $total",
                        fontWeight = FontWeight.Bold,
                        color = themedAccent(moduleOf("plan").color)
                    )
                    Text(
                        if (total == 0) "先给今天的板块加几条计划" else "点计划右侧圆形按钮即可打卡",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.body
                    )
                }
            }
            if (total > 0) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { ratio },
                    modifier = Modifier.fillMaxWidth().height(5.dp),
                    color = themedAccent(moduleOf("plan").color)
                )
            }
        }
    }
}

/** 两列宫格里的板块卡：板块名、完成进度、今日计划（最多 3 条，可一键打卡） */
@Composable
private fun ModuleGridCard(
    modifier: Modifier = Modifier,
    module: SelfModule,
    plans: List<PlanGoal>,
    values: Map<Long, Double>,
    progress: Map<Long, Float>,
    doneIds: Set<Long>,
    otherCount: Int = 0,
    onOpen: () -> Unit,
    onFastCheck: (PlanGoal) -> Unit,
    onAdd: () -> Unit
) {
    val tokens = styleTokens()
    val accent = themedAccent(module.color)
    val done = plans.count { it.id in doneIds }
    // 板块总进度按每条计划的完成比例平均，喝了一半水也能看到进度
    val ratio = if (plans.isEmpty()) 0f else plans.sumOf { (progress[it.id] ?: 0f).toDouble() }
        .div(plans.size).toFloat()
    val maxRows = if (plans.size > 3) 2 else 3

    ThemedCard(
        modifier = modifier.height(168.dp),
        onClick = onOpen,
        tint = module.color,
        contentPadding = PaddingValues(0.dp),
        radius = 16.dp
    ) {
        Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) { Text(module.emoji, style = MaterialTheme.typography.labelLarge) }
                Spacer(Modifier.size(7.dp))
                Text(
                    module.name,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text("$done/${plans.size}", style = MaterialTheme.typography.labelSmall, color = tokens.body)
                Spacer(Modifier.size(4.dp))
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.12f))
                        .clickable { onAdd() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("＋", color = accent, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                }
            }
            Spacer(Modifier.height(7.dp))
            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = accent,
                trackColor = accent.copy(alpha = 0.12f)
            )
            Spacer(Modifier.height(6.dp))
            if (plans.isEmpty()) {
                Text(
                    if (otherCount > 0) "今天没有计划\n还有 $otherCount 条不在今天"
                    else "还没有计划\n点右上 ＋ 从模板添加",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.body
                )
            } else {
                plans.take(maxRows).forEach { plan ->
                    MiniPlanRow(
                        plan = plan,
                        value = values[plan.id] ?: 0.0,
                        target = if (plan.targetValue <= 0.0) 1.0 else plan.targetValue,
                        progress = progress[plan.id] ?: 0f,
                        done = plan.id in doneIds,
                        accent = accent,
                        onFastCheck = { onFastCheck(plan) }
                    )
                }
                if (plans.size > maxRows) {
                    Text(
                        "还有 ${plans.size - maxRows} 条 ›",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.body
                    )
                }
            }
        }
    }
}

/** 「通用」横条：占满两列宽度，放自定义计划，结构与宫格卡一致但更紧凑 */
@Composable
private fun ModuleWideCard(
    module: SelfModule,
    plans: List<PlanGoal>,
    values: Map<Long, Double>,
    progress: Map<Long, Float>,
    doneIds: Set<Long>,
    onOpen: () -> Unit,
    onAdd: () -> Unit
) {
    val tokens = styleTokens()
    val accent = themedAccent(module.color)
    val done = plans.count { it.id in doneIds }
    val ratio = if (plans.isEmpty()) 0f
    else plans.sumOf { (progress[it.id] ?: 0f).toDouble() }.div(plans.size).toFloat()

    ThemedCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpen,
        tint = module.color,
        contentPadding = PaddingValues(0.dp),
        radius = 16.dp
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 10.dp, top = 9.dp, bottom = 9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) { Text(module.emoji, style = MaterialTheme.typography.labelLarge) }
                Spacer(Modifier.size(8.dp))
                Text(
                    module.name,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium,
                    color = accent
                )
                Spacer(Modifier.size(8.dp))
                Text("$done/${plans.size}", style = MaterialTheme.typography.labelSmall, color = tokens.body)
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.12f))
                        .clickable { onAdd() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("＋", color = accent, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.size(6.dp))
                Text("›", color = tokens.body)
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier.fillMaxWidth().height(4.dp),
                color = accent,
                trackColor = accent.copy(alpha = 0.12f)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (plans.isEmpty()) {
                    "还没有计划，点＋添加自定义计划"
                } else {
                    plans.take(3).joinToString(" · ") { plan ->
                        val target = if (plan.targetValue <= 0.0) 1.0 else plan.targetValue
                        "${plan.name} ${fmt(values[plan.id] ?: 0.0)}/${fmt(target)}${plan.unit}"
                    } + if (plans.size > 3) " 等 ${plans.size} 条" else ""
                },
                style = MaterialTheme.typography.labelSmall,
                color = tokens.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** 宫格卡内的迷你计划行：名称 + 数值进度 + 细进度条 + 打卡圆钮 */
@Composable
private fun MiniPlanRow(
    plan: PlanGoal,
    value: Double,
    target: Double,
    progress: Float,
    done: Boolean,
    accent: Color,
    onFastCheck: () -> Unit
) {
    val tokens = styleTokens()
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    plan.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (done) tokens.body else tokens.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.size(4.dp))
                Text(
                    "${fmt(value)}/${fmt(target)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (done) Color(0xFF2E8B57) else tokens.body
                )
            }
            Spacer(Modifier.height(3.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = if (done) Color(0xFF2E8B57) else accent,
                trackColor = accent.copy(alpha = 0.12f)
            )
        }
        Spacer(Modifier.size(6.dp))
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(
                    if (done) Color(0xFF2E8B57).copy(alpha = 0.16f) else accent.copy(alpha = 0.12f)
                )
                .clickable(enabled = !done) { onFastCheck() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (done) "✓" else "＋",
                color = if (done) Color(0xFF2E8B57) else accent,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

/** 板块页与首页共用的计划行：名称、今日进度条、一键打卡 */
@Composable
internal fun PlanRow(
    plan: PlanGoal,
    value: Double,
    done: Boolean,
    onFastCheck: () -> Unit,
    onOpen: () -> Unit
) {
    val tokens = styleTokens()
    val target = if (plan.targetValue <= 0.0) 1.0 else plan.targetValue
    val unit = plan.unit.ifBlank { if (plan.trackType == TrackType.BOOLEAN) "次" else "" }
    val accent = themedAccent(moduleOf(plan.selfModule).color)
    val progress = (value / target).coerceIn(0.0, 1.0).toFloat()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) { Text(plan.icon, style = MaterialTheme.typography.bodyMedium) }
        Spacer(Modifier.size(10.dp))
        Column(Modifier.weight(1f).clickable { onOpen() }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    plan.name,
                    fontWeight = FontWeight.Medium,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (done) tokens.body else tokens.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (plan.planDate != 0L) {
                    Spacer(Modifier.size(6.dp))
                    Text("仅今天", style = MaterialTheme.typography.labelSmall, color = accent)
                }
            }
            Spacer(Modifier.height(5.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(4.dp),
                color = accent,
                trackColor = accent.copy(alpha = 0.12f)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                buildString {
                    append("今日 ${fmt(value)} / ${fmt(target)} $unit".trim())
                    if (plan.trackType != TrackType.BOOLEAN &&
                        (plan.stepValue > 1.0 || target >= 10.0)
                    ) {
                        append(" · 每次 +${fmt(plan.stepValue)}")
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = tokens.body
            )
        }
        Spacer(Modifier.size(10.dp))
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(
                    if (done) Color(0xFF2E8B57).copy(alpha = 0.16f) else accent.copy(alpha = 0.12f)
                )
                .clickable(enabled = !done) { onFastCheck() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (done) "✓" else "＋",
                color = if (done) Color(0xFF2E8B57) else accent,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

/** 已归档计划：只保留恢复与删除，不参与今日统计 */
@Composable
private fun ArchivedPlanRow(
    plan: PlanGoal,
    onRestore: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = styleTokens()
    ThemedCard(
        modifier = Modifier.fillMaxWidth(),
        tint = moduleOf(plan.selfModule).color,
        contentPadding = PaddingValues(0.dp),
        radius = 14.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(plan.icon, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.size(6.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    plan.name,
                    fontWeight = FontWeight.Medium,
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    moduleOf(plan.selfModule).name,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.body
                )
            }
            TextButton(onClick = onRestore) { Text("恢复") }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "删除",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/** 拖动排序板块：长按行拖动，松手时按位移换位 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModuleOrderDialog(
    initial: List<String>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit
) {
    val order = remember { mutableStateListOf<String>().apply { addAll(initial) } }
    val rowHeight = 56.dp
    val rowHeightPx = with(LocalDensity.current) { rowHeight.toPx() }
    var dragIndex by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("调整板块顺序") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "长按一行上下拖动，松手后换位",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                order.forEachIndexed { index, key ->
                    val module = moduleOf(key)
                    val dragging = dragIndex == index
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowHeight)
                            .offset { IntOffset(0, if (dragging) dragOffset.roundToInt() else 0) }
                            .zIndex(if (dragging) 1f else 0f)
                            .background(
                                if (dragging) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent
                            )
                            .pointerInput(index) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        dragIndex = index
                                        dragOffset = 0f
                                    },
                                    onDragCancel = {
                                        dragIndex = -1
                                        dragOffset = 0f
                                    },
                                    onDragEnd = {
                                        val from = dragIndex
                                        if (from >= 0) {
                                            val target = (from + (dragOffset / rowHeightPx).roundToInt())
                                                .coerceIn(0, order.lastIndex)
                                            if (target != from) {
                                                val item = order.removeAt(from)
                                                order.add(target, item)
                                            }
                                        }
                                        dragIndex = -1
                                        dragOffset = 0f
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragOffset += amount.y
                                    }
                                )
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("☰", modifier = Modifier.padding(start = 8.dp))
                        Text(
                            "${module.emoji} ${module.name}",
                            modifier = Modifier.padding(start = 12.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(order.toList()) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

/**
 * 今日计划：只统计计划打卡（与上方宫格、板块页同一份数据）。
 * 每行可点进对应板块计划页，包含不占宫格卡片的「通用」。
 */
@Composable
private fun TodayPlanSection(
    plans: List<PlanGoal>,
    values: Map<Long, Double>,
    doneIds: Set<Long>,
    onOpenModule: (String) -> Unit
) {
    val lines = remember(plans, values, doneIds) {
        MODULES.mapNotNull { module ->
            val group = plans.filter { it.selfModule == module.key }
            if (group.isEmpty()) return@mapNotNull null
            val done = group.count { it.id in doneIds }
            val sample = group.first()
            val target = if (sample.targetValue <= 0.0) 1.0 else sample.targetValue
            val detail = if (target > 1.0) {
                " · ${sample.name} ${fmt(values[sample.id] ?: 0.0)}/${fmt(target)}${sample.unit}"
            } else ""
            module to "${module.emoji} ${module.name}：$done/${group.size} 条$detail"
        }
    }

    AppSection(title = "📋 今日计划") {
        if (plans.isEmpty()) {
            Text(
                "今天还没有计划，在上方板块卡片点 ＋ 添加",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
        } else {
            Column {
                Text(
                    "完成 ${plans.count { it.id in doneIds }} / ${plans.size} 条",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(4.dp))
                lines.forEach { (module, text) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenModule(module.key) }
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/**
 * 今日记录：各模块真实记录摘要（健身/饮食/开发/自媒体/咨询/游戏），
 * 数据来自各自的表，Room Flow 变化后自动刷新。
 */
@Composable
private fun TodayRecordsSection() {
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

    val lines = remember(
        fitnessLogs, dietLogs, gameRecords, consultIncomes, mediaVideos, devProjects, today
    ) {
        buildList {
            if (fitnessLogs.isNotEmpty()) {
                add("🏃 健身记录：${fitnessLogs.size} 条 · ${fitnessLogs.sumOf { it.durationMin }} 分钟")
            }
            if (dietLogs.isNotEmpty()) add("🍚 饮食记录：${dietLogs.size} 条")
            val ongoing = devProjects.count { it.status == "进行中" }
            if (ongoing > 0) add("💻 开发：进行中项目 $ongoing 个")
            val published = mediaVideos.count { DateUtils.startOfDay(it.publishDate) == today }
            if (published > 0) add("🎬 自媒体：今日发布 $published 条")
            val income = consultIncomes.filter { DateUtils.startOfDay(it.date) == today }.sumOf { it.amount }
            if (income > 0) add("🤝 咨询：今日收入 ¥${"%.2f".format(income)}")
            val gameMinutes = gameRecords.sumOf { it.durationMin }
            if (gameMinutes > 0) add("🎮 游戏：$gameMinutes 分钟")
        }
    }

    AppSection(title = "📊 今日记录") {
        if (lines.isEmpty()) {
            Text(
                "今天还没有模块记录",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
        } else {
            Column { lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall) } }
        }
    }
}
