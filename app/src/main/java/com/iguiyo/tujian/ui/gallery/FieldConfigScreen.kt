package com.iguiyo.tujian.ui.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import com.iguiyo.tujian.data.db.entity.TemplateField
import com.iguiyo.tujian.data.model.FieldType
import com.iguiyo.tujian.data.model.QualityOption
import com.iguiyo.tujian.data.model.QualityOptions
import com.iguiyo.tujian.ui.components.ColorTag
import com.iguiyo.tujian.ui.components.ConfirmDialog
import com.iguiyo.tujian.ui.components.EmptyState
import kotlinx.coroutines.launch

private val palette = listOf(
    0xFF2F5D50, 0xFFC9A227, 0xFFB3261E, 0xFF1F6FEB,
    0xFF7B3FA0, 0xFF2E8B57, 0xFFE07A1F, 0xFF6B7280
)

private fun typeLabel(type: FieldType): String = when (type) {
    FieldType.TEXT -> "文本"
    FieldType.NUMBER -> "数值"
    FieldType.IMAGE -> "图片"
    FieldType.AUDIO -> "音频"
    FieldType.VIDEO -> "视频"
    FieldType.QUALITY -> "品质标签"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FieldConfigScreen(
    navController: NavHostController,
    categoryId: Long,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val fields by AppGraph.galleryRepository.fields(categoryId)
        .collectAsStateWithLifecycle(emptyList())
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TemplateField?>(null) }
    var deleteTarget by remember { mutableStateOf<TemplateField?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("字段配置") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editing = null; showEditor = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("添加字段") }
            )
        }
    ) { padding ->
        if (fields.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyState("还没有字段\n先添加文本、数值、图片等字段")
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(fields, key = { it.id }) { field ->
                    var menuOpen by remember { mutableStateOf(false) }
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(field.name, fontWeight = FontWeight.SemiBold)
                                    Spacer(Modifier.size(8.dp))
                                    Text(
                                        typeLabel(field.fieldType),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (field.unit != null || field.durationField) {
                                    Text(
                                        listOfNotNull(
                                            field.unit?.let { "单位：$it" },
                                            if (field.durationField) "参与时长统计" else null
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (field.fieldType == FieldType.QUALITY && field.qualityOptions.list.isNotEmpty()) {
                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        field.qualityOptions.list.forEach {
                                            ColorTag(it.label, it.color)
                                        }
                                    }
                                }
                            }
                            Box {
                                IconButton(onClick = { menuOpen = true }) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = "更多")
                                }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text("编辑") },
                                        onClick = { menuOpen = false; editing = field; showEditor = true }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("上移") },
                                        onClick = {
                                            menuOpen = false
                                            scope.launch { AppGraph.galleryRepository.moveField(field, true) }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("下移") },
                                        onClick = {
                                            menuOpen = false
                                            scope.launch { AppGraph.galleryRepository.moveField(field, false) }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                                        onClick = { menuOpen = false; deleteTarget = field }
                                    )
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(70.dp)) }
            }
        }
    }

    if (showEditor) {
        FieldEditorDialog(
            existing = editing,
            onDismiss = { showEditor = false; editing = null },
            onSave = { name, type, unit, duration, options ->
                scope.launch {
                    if (editing == null) {
                        AppGraph.galleryRepository.addField(
                            categoryId = categoryId,
                            name = name,
                            type = type,
                            unit = unit,
                            durationField = duration,
                            qualityOptions = options
                        )
                    } else {
                        AppGraph.galleryRepository.updateField(
                            editing!!.copy(
                                name = name,
                                fieldType = type,
                                unit = unit,
                                durationField = duration,
                                qualityOptions = options
                            )
                        )
                    }
                    showEditor = false
                    editing = null
                }
            }
        )
    }

    deleteTarget?.let { field ->
        ConfirmDialog(
            title = "删除字段",
            message = "删除「${field.name}」后，已有记录中该字段的内容也会被移除。",
            confirmText = "删除",
            onConfirm = {
                scope.launch { AppGraph.galleryRepository.deleteField(field) }
            },
            onDismiss = { deleteTarget = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldEditorDialog(
    existing: TemplateField?,
    onDismiss: () -> Unit,
    onSave: (name: String, type: FieldType, unit: String?, duration: Boolean, options: QualityOptions) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var type by remember { mutableStateOf(existing?.fieldType ?: FieldType.TEXT) }
    var unit by remember { mutableStateOf(existing?.unit ?: "") }
    var duration by remember { mutableStateOf(existing?.durationField ?: false) }
    var options by remember {
        mutableStateOf(existing?.qualityOptions?.list ?: listOf(QualityOption("优秀", palette[0])))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "添加字段" else "编辑字段") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("字段名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Text("字段类型", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FieldType.entries.forEach { item ->
                        FilterChip(
                            selected = type == item,
                            onClick = { type = item },
                            label = { Text(typeLabel(item)) }
                        )
                    }
                }
                if (type == FieldType.NUMBER) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("单位（如 分钟、次）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("参与按日期时长统计", modifier = Modifier.weight(1f))
                        Switch(checked = duration, onCheckedChange = { duration = it })
                    }
                }
                if (type == FieldType.QUALITY) {
                    Spacer(Modifier.height(8.dp))
                    Text("品质标签", style = MaterialTheme.typography.labelMedium)
                    options.forEachIndexed { index, option ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = option.label,
                                onValueChange = { newLabel ->
                                    options = options.toMutableList().also {
                                        it[index] = option.copy(label = newLabel)
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = {
                                options = options.toMutableList().also { it.removeAt(index) }
                            }) {
                                Icon(Icons.Filled.Delete, contentDescription = "删除标签")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            palette.forEach { color ->
                                Box(
                                    Modifier
                                        .size(22.dp)
                                        .background(Color(color), CircleShape)
                                        .clickable {
                                            options = options.toMutableList().also {
                                                it[index] = option.copy(color = color)
                                            }
                                        }
                                ) {
                                    if (option.color == color) {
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
                        Spacer(Modifier.height(6.dp))
                    }
                    TextButton(onClick = {
                        options = options + QualityOption("新标签", palette[options.size % palette.size])
                    }) { Text("+ 添加标签") }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && (type != FieldType.QUALITY || options.isNotEmpty()),
                onClick = {
                    onSave(
                        name.trim(),
                        type,
                        unit.trim().takeIf { type == FieldType.NUMBER && it.isNotEmpty() },
                        type == FieldType.NUMBER && duration,
                        if (type == FieldType.QUALITY) QualityOptions(options) else QualityOptions()
                    )
                }
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
