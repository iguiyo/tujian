package com.iguiyo.tujian.ui.plan

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.data.db.entity.PlanCheckIn
import com.iguiyo.tujian.data.db.entity.PlanGoal
import com.iguiyo.tujian.data.model.TrackType
import com.iguiyo.tujian.ui.components.DatePickerDialogCompat
import com.iguiyo.tujian.ui.components.LocalImage
import com.iguiyo.tujian.ui.components.toast
import com.iguiyo.tujian.util.DateUtils
import com.iguiyo.tujian.util.FileUtils
import com.iguiyo.tujian.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 打卡录入/补录弹窗：支持补录任意历史日期，同一天允许多条记录 */
@Composable
fun CheckInDialog(
    plan: PlanGoal,
    initialDate: Long,
    onDismiss: () -> Unit,
    onChanged: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var date by remember { mutableStateOf(DateUtils.startOfDay(initialDate)) }
    var existing by remember { mutableStateOf<List<PlanCheckIn>>(emptyList()) }
    var value by remember {
        mutableStateOf(
            if (plan.trackType == TrackType.BOOLEAN) "1"
            else plan.targetValue.let { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() }
        )
    }
    var note by remember { mutableStateOf("") }
    var imagePath by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    suspend fun reload() {
        existing = withContext(Dispatchers.IO) {
            AppGraph.planRepository.getCheckIn(plan.id, date)
        }
    }

    LaunchedEffect(plan.id, date) { reload() }

    val isToday = date == DateUtils.startOfToday()
    val alreadyCheckedToday = isToday && plan.trackType == TrackType.BOOLEAN && existing.isNotEmpty()

    val imageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                imagePath = withContext(Dispatchers.IO) {
                    ImageUtils.importImage(context, uri, FileUtils.DIR_IMAGES, "1:1", 1080, 85)
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("打卡 · ${plan.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(DateUtils.formatDate(date), modifier = Modifier.weight(1f))
                    TextButton(onClick = { showDatePicker = true }) { Text("选择日期") }
                }
                if (existing.isNotEmpty()) {
                    Text(
                        if (alreadyCheckedToday) "✓ 今日已打卡，无需重复打卡" else "当日已有记录",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (alreadyCheckedToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    existing.forEach { check ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${formatValue(check.value)} ${plan.unit}".trim() +
                                        if (check.note.isNotBlank()) " · ${check.note}" else "",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall
                            )
                            IconButton(onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { AppGraph.planRepository.deleteCheckIn(check) }
                                    reload()
                                    onChanged()
                                }
                            }) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "删除",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text(if (plan.trackType == TrackType.BOOLEAN) "打卡值（1=完成）" else "数值${plan.unit.ifBlank { "" }}") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (imagePath != null) {
                        LocalImage(relativePath = imagePath, modifier = Modifier.size(64.dp))
                        Spacer(Modifier.size(8.dp))
                    }
                    TextButton(onClick = {
                        imageLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }) { Text(if (imagePath == null) "添加配图" else "更换配图") }
                    if (imagePath != null) {
                        TextButton(onClick = {
                            FileUtils.delete(context, imagePath)
                            imagePath = null
                        }) { Text("移除") }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !alreadyCheckedToday,
                onClick = {
                val parsed = value.toDoubleOrNull() ?: 0.0
                scope.launch {
                    val checkIn = PlanCheckIn(
                        planId = plan.id,
                        checkDate = date,
                        value = if (plan.trackType == TrackType.BOOLEAN) 1.0 else parsed,
                        note = note.trim(),
                        imagePath = imagePath
                    )
                    val added = withContext(Dispatchers.IO) {
                        if (plan.trackType == TrackType.BOOLEAN && isToday) {
                            AppGraph.planRepository.addBooleanCheckInOnce(checkIn)
                        } else {
                            AppGraph.planRepository.addCheckIn(checkIn)
                            true
                        }
                    }
                    context.toast(
                        when {
                            !added || isToday -> "今日已打卡"
                            else -> "补录成功"
                        }
                    )
                    value = if (plan.trackType == TrackType.BOOLEAN) "1" else value
                    note = ""
                    imagePath = null
                    reload()
                    onChanged()
                }
                }
            ) { Text(if (alreadyCheckedToday) "今日已打卡" else "保存打卡") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("完成") } }
    )

    if (showDatePicker) {
        DatePickerDialogCompat(
            initialMillis = date,
            onSelect = { date = DateUtils.startOfDay(it); showDatePicker = false },
            onDismiss = { showDatePicker = false }
        )
    }
}

fun formatValue(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString()
    else String.format(java.util.Locale.getDefault(), "%.1f", value)
