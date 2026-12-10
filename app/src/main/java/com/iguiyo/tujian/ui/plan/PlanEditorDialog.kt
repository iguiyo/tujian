package com.iguiyo.tujian.ui.plan

import android.app.TimePickerDialog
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
    var note by remember { mutableStateOf(existing?.note ?: "") }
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
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注") },
                    modifier = Modifier.fillMaxWidth()
                )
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
                    val parsedTarget = if (trackType == TrackType.BOOLEAN) 1.0 else (target.toDoubleOrNull() ?: 1.0)
                    val base = existing ?: PlanGoal(
                        name = name,
                        createdAt = System.currentTimeMillis()
                    )
                    onSave(
                        base.copy(
                            name = name.trim(),
                            icon = icon,
                            color = color,
                            category = category.trim(),
                            trackType = trackType,
                            unit = unit.trim(),
                            cycleType = cycleType,
                            weekDays = weekDays.ifBlank { "1,2,3,4,5,6,7" },
                            targetValue = parsedTarget,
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
