package com.iguiyo.tujian.ui.plan

import android.app.TimePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.iguiyo.tujian.data.db.entity.PlanGoal
import com.iguiyo.tujian.data.model.CycleType
import com.iguiyo.tujian.data.model.TrackType
import java.util.Locale

/** 构建"达标规则"预览文本，让用户在创建计划时就能看懂怎么才算达标 */
fun buildGoalPreview(
    trackType: TrackType,
    cycleType: CycleType,
    targetRaw: String,
    unit: String
): String {
    val cycleScope = when (cycleType) {
        CycleType.NONE -> "累计达"
        CycleType.DAILY -> "当日累计"
        CycleType.WEEKLY -> "周期累计"
    }
    val target = when (trackType) {
        TrackType.BOOLEAN -> {
            // 布尔固定目标 1
            "$cycleScope ≥ 1 次打卡"
        }
        TrackType.DURATION -> {
            val t = targetRaw.toDoubleOrNull() ?: 1.0
            val u = unit.ifBlank { "分钟" }
            "$cycleScope ≥ ${fmtNum(t)} $u"
        }
        TrackType.COUNT -> {
            val t = targetRaw.toDoubleOrNull() ?: 1.0
            val u = unit.ifBlank { "次" }
            "$cycleScope ≥ ${fmtNum(t)} $u"
        }
        TrackType.CUSTOM -> {
            val t = targetRaw.toDoubleOrNull() ?: 1.0
            val u = unit.ifBlank { "" }
            "$cycleScope ≥ ${fmtNum(t)} $u".trimEnd()
        }
    }
    return target.trim()
}

private fun fmtNum(d: Double): String =
    if (d == d.toLong().toDouble()) d.toLong().toString() else String.format(Locale.getDefault(), "%.2f", d)

val planPalette = listOf(
    0xFF2F5D50, 0xFF1F6FEB, 0xFFB3261E, 0xFFC9A227,
    0xFF7B3FA0, 0xFF2E8B57, 0xFFE07A1F, 0xFF6B7280
)

val planEmojis = listOf("🎯", "📚", "🏃", "💧", "🧘", "💰", "🎨", "🌱", "😴", "🍎")
private val weekdayNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

fun trackTypeLabel(type: TrackType): String = when (type) {
    TrackType.BOOLEAN -> "布尔打卡"
    TrackType.DURATION -> "时长统计"
    TrackType.COUNT -> "计数"
    TrackType.CUSTOM -> "自定义数值"
}

fun cycleLabel(goal: PlanGoal): String = when (goal.cycleType) {
    CycleType.NONE -> "无周期"
    CycleType.DAILY -> "每日"
    CycleType.WEEKLY -> {
        val days = goal.weekDays.split(",").mapNotNull { it.trim().toIntOrNull() }
        "每周 " + days.mapNotNull { weekdayNames.getOrNull(it - 1) }.joinToString("、")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanEditorDialog(
    existing: PlanGoal?,
    moduleKey: String? = null,
    onDismiss: () -> Unit,
    onSave: (PlanGoal) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var icon by remember { mutableStateOf(existing?.icon ?: "🎯") }
    var color by remember { mutableStateOf(existing?.color ?: planPalette[0]) }
    var category by remember { mutableStateOf(existing?.category ?: "") }
    var trackType by remember { mutableStateOf(existing?.trackType ?: TrackType.BOOLEAN) }
    var unit by remember { mutableStateOf(existing?.unit ?: "") }
    var cycleType by remember { mutableStateOf(existing?.cycleType ?: CycleType.DAILY) }
    var weekDays by remember {
        mutableStateOf(existing?.weekDays ?: "1,2,3,4,5,6,7")
    }
    var target by remember {
        mutableStateOf(
            existing?.targetValue?.let {
                if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString()
            } ?: "1"
        )
    }
    var step by remember {
        mutableStateOf(
            existing?.stepValue?.let { fmtNum(it) } ?: "1"
        )
    }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var onceToday by remember { mutableStateOf((existing?.planDate ?: 0L) != 0L) }
    var reminderEnabled by remember { mutableStateOf(existing?.reminderEnabled ?: false) }
    var hour by remember { mutableStateOf(existing?.reminderHour ?: 20) }
    var minute by remember { mutableStateOf(existing?.reminderMinute ?: 0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "新建计划" else "编辑计划") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("计划名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text("图标", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    planEmojis.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .background(
                                    if (icon == emoji) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                    else Color.Transparent,
                                    CircleShape
                                )
                                .clickable { icon = emoji },
                            contentAlignment = Alignment.Center
                        ) { Text(emoji) }
                    }
                }
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = icon,
                    onValueChange = { icon = it.take(6) },
                    label = { Text("自定义图标") },
                    placeholder = { Text("也可以直接粘贴任意 emoji") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text("标签颜色", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    planPalette.forEach { c ->
                        Box(
                            Modifier
                                .size(22.dp)
                                .background(Color(c), CircleShape)
                                .clickable { color = c }
                        ) {
                            if (color == c) {
                                Text(
                                    "✓",
                                    color = Color.White,
                                    modifier = Modifier.align(Alignment.Center),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("分类（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text("追踪类型", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TrackType.entries.forEach { type ->
                        FilterChip(
                            selected = trackType == type,
                            onClick = { trackType = type },
                            label = { Text(trackTypeLabel(type)) }
                        )
                    }
                }
                if (trackType != TrackType.BOOLEAN) {
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("单位（如 分钟、次、页）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text("周期", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        CycleType.NONE to "无周期",
                        CycleType.DAILY to "每日",
                        CycleType.WEEKLY to "每周指定星期"
                    ).forEach { (type, label) ->
                        FilterChip(
                            selected = cycleType == type,
                            onClick = { cycleType = type },
                            label = { Text(label) }
                        )
                    }
                }
                if (cycleType == CycleType.WEEKLY) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        weekdayNames.forEachIndexed { index, label ->
                            val day = index + 1
                            val selected = weekDays.split(",").contains(day.toString())
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val set = weekDays.split(",")
                                        .mapNotNull { it.trim().toIntOrNull() }
                                        .toMutableSet()
                                    if (selected) set.remove(day) else set.add(day)
                                    weekDays = set.sorted().joinToString(",")
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = target,
                    onValueChange = { target = it },
                    label = { Text(if (trackType == TrackType.BOOLEAN) "目标（布尔打卡固定为 1）" else "目标阈值") },
                    singleLine = true,
                    enabled = trackType != TrackType.BOOLEAN,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                // 达标规则预览：让用户明白"怎么才算达标"
                Spacer(Modifier.height(4.dp))
                Text(
                    "达标规则：${buildGoalPreview(trackType, cycleType, target, unit)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (trackType != TrackType.BOOLEAN) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = step,
                        onValueChange = { step = it },
                        label = { Text("每次快速打卡增加") },
                        supportingText = {
                            Text("例如跑步 30 分钟填 5，点一下记 5 分钟")
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("仅今天")
                        Text(
                            "开启后只出现在今天的今日计划，明天不再重复",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = onceToday, onCheckedChange = { onceToday = it })
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("打卡提醒")
                        Text(
                            String.format(Locale.getDefault(), "每天 %02d:%02d", hour, minute),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = {
                        TimePickerDialog(context, { _, h, m -> hour = h; minute = m }, hour, minute, true).show()
                    }) { Text("设置时间") }
                    Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val parsedTarget = if (trackType == TrackType.BOOLEAN) 1.0
                    else (target.toDoubleOrNull() ?: 1.0).coerceAtLeast(1.0)
                    val parsedStep = if (trackType == TrackType.BOOLEAN) 1.0
                    else (step.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 1.0)
                    val base = existing ?: PlanGoal(
                        name = name,
                        selfModule = moduleKey ?: "plan",
                        createdAt = System.currentTimeMillis()
                    )
                    onSave(
                        base.copy(
                            name = name.trim(),
                            icon = icon.ifBlank { "🎯" },
                            color = color,
                            category = category.trim(),
                            trackType = trackType,
                            unit = unit.trim(),
                            cycleType = cycleType,
                            weekDays = weekDays.ifBlank { "1,2,3,4,5,6,7" },
                            targetValue = parsedTarget,
                            stepValue = parsedStep,
                            planDate = if (onceToday) {
                                // 编辑已有「仅今天」计划时保留原日期，避免自动复活到今天
                                existing?.planDate?.takeIf { it != 0L }
                                    ?: com.iguiyo.tujian.util.DateUtils.startOfToday()
                            } else 0L,
                            note = note.trim(),
                            reminderEnabled = reminderEnabled,
                            reminderHour = hour,
                            reminderMinute = minute,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

/** 各板块的常用计划模板：点一下就能建好，避免每次都填完整表单 */
data class PlanTemplate(
    val name: String,
    val icon: String,
    val trackType: TrackType,
    val unit: String = "",
    val target: Double = 1.0,
    /** 每次快速打卡增加的量，数值型计划才有意义 */
    val step: Double = 1.0,
    val category: String = ""
) {
    /** 生成具体计划，归属到当前板块 */
    fun toGoal(moduleKey: String): PlanGoal = PlanGoal(
        name = name,
        icon = icon,
        selfModule = moduleKey,
        category = category,
        trackType = trackType,
        unit = unit,
        targetValue = target,
        stepValue = if (trackType == TrackType.BOOLEAN) 1.0 else step,
        cycleType = CycleType.DAILY
    )

    /** 模板副标题：每天要达成什么、点一下记多少 */
    val subtitle: String
        get() = if (trackType == TrackType.BOOLEAN) "每天打卡"
        else if (step > 1.0) "每天 ${fmtNum(target)}${unit} · 每次 +${fmtNum(step)}"
        else "每天 ${fmtNum(target)}${unit}"
}

fun planTemplatesOf(moduleKey: String): List<PlanTemplate> = when (moduleKey) {
    "fitness" -> listOf(
        PlanTemplate("跑步 30 分钟", "🏃", TrackType.DURATION, "分钟", 30.0, 5.0),
        PlanTemplate("力量训练 30 分钟", "💪", TrackType.DURATION, "分钟", 30.0, 5.0),
        PlanTemplate("拉伸 10 分钟", "🧘", TrackType.DURATION, "分钟", 10.0, 5.0),
        PlanTemplate("步数 8000 步", "👟", TrackType.COUNT, "步", 8000.0, 1000.0)
    )
    "diet" -> listOf(
        PlanTemplate("喝水 8 杯", "💧", TrackType.COUNT, "杯", 8.0, 1.0),
        PlanTemplate("吃水果 2 份", "🍎", TrackType.COUNT, "份", 2.0, 1.0),
        PlanTemplate("按时吃早餐", "🍳", TrackType.BOOLEAN),
        PlanTemplate("不吃宵夜", "🌙", TrackType.BOOLEAN)
    )
    "dev" -> listOf(
        PlanTemplate("写代码 2 小时", "⌨️", TrackType.DURATION, "小时", 2.0, 0.5),
        PlanTemplate("修 bug 1 个", "🐞", TrackType.COUNT, "个", 1.0, 1.0),
        PlanTemplate("提交代码 1 次", "📦", TrackType.COUNT, "次", 1.0, 1.0),
        PlanTemplate("读文档 30 分钟", "📖", TrackType.DURATION, "分钟", 30.0, 10.0)
    )
    "media" -> listOf(
        PlanTemplate("发布 1 条内容", "🎬", TrackType.COUNT, "条", 1.0, 1.0),
        PlanTemplate("写脚本 1 篇", "✍️", TrackType.COUNT, "篇", 1.0, 1.0),
        PlanTemplate("剪辑 1 个", "✂️", TrackType.COUNT, "个", 1.0, 1.0),
        PlanTemplate("回复评论", "💬", TrackType.BOOLEAN)
    )
    "consult" -> listOf(
        PlanTemplate("跟进客户 3 个", "📞", TrackType.COUNT, "个", 3.0, 1.0),
        PlanTemplate("写方案 1 份", "📝", TrackType.COUNT, "份", 1.0, 1.0),
        PlanTemplate("客户回访", "🔁", TrackType.BOOLEAN),
        PlanTemplate("整理沟通记录", "🗂", TrackType.BOOLEAN)
    )
    "game" -> listOf(
        PlanTemplate("完成日常任务", "✅", TrackType.BOOLEAN),
        PlanTemplate("游玩 60 分钟", "🎮", TrackType.DURATION, "分钟", 60.0, 15.0),
        PlanTemplate("不熬夜打游戏", "🌙", TrackType.BOOLEAN)
    )
    else -> listOf(
        PlanTemplate("读书 30 分钟", "📚", TrackType.DURATION, "分钟", 30.0, 10.0),
        PlanTemplate("学习 1 小时", "🎓", TrackType.DURATION, "小时", 1.0, 0.5),
        PlanTemplate("早睡", "🌙", TrackType.BOOLEAN),
        PlanTemplate("记账", "💰", TrackType.BOOLEAN)
    )
}

/**
 * 各板块新建计划：先给常用模板，一点即建；需要更多选项再走「自定义」完整表单。
 */
@Composable
fun PlanTemplatePicker(
    moduleKey: String,
    moduleName: String,
    existingNames: Set<String>,
    onAdd: (PlanGoal) -> Unit,
    onCustom: () -> Unit,
    onDismiss: () -> Unit
) {
    val templates = remember(moduleKey) { planTemplatesOf(moduleKey) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加$moduleName 计划") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "点「添加」直接建好，之后可以再改目标值",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                templates.forEach { template ->
                    val added = template.name in existingNames
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(template.icon, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.size(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(template.name, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                template.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (added) {
                            Text(
                                "已添加",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            TextButton(onClick = { onAdd(template.toGoal(moduleKey)) }) {
                                Text("添加")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } },
        dismissButton = { TextButton(onClick = onCustom) { Text("自定义…") } }
    )
}

/** 保存计划后同步打卡提醒；首次开启时顺手申请通知权限 */
@Composable
fun rememberPlanReminderSync(): (PlanGoal) -> Unit {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    return remember(context) {
        { plan ->
            if (plan.reminderEnabled) {
                com.iguiyo.tujian.worker.ReminderScheduler.schedule(
                    com.iguiyo.tujian.AppGraph.appContext, plan
                )
                com.iguiyo.tujian.util.PermissionUtils.notifications()?.let { permission ->
                    if (!com.iguiyo.tujian.util.PermissionUtils.granted(context, permission)) {
                        permissionLauncher.launch(permission)
                    }
                }
            } else {
                com.iguiyo.tujian.worker.ReminderScheduler.cancel(
                    com.iguiyo.tujian.AppGraph.appContext, plan.id
                )
            }
        }
    }
}

/** 删除计划时取消它的提醒 */
fun cancelPlanReminder(planId: Long) {
    com.iguiyo.tujian.worker.ReminderScheduler.cancel(
        com.iguiyo.tujian.AppGraph.appContext, planId
    )
}

