package com.iguiyo.tujian.ui.gallery

import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.data.db.entity.AppSettings
import com.iguiyo.tujian.data.db.entity.CategoryRecord
import com.iguiyo.tujian.data.db.entity.TemplateField
import com.iguiyo.tujian.data.model.FieldType
import com.iguiyo.tujian.data.model.FieldValue
import com.iguiyo.tujian.data.model.FieldValues
import com.iguiyo.tujian.ui.components.ColorTag
import com.iguiyo.tujian.ui.components.DatePickerDialogCompat
import com.iguiyo.tujian.ui.components.LocalImage
import com.iguiyo.tujian.ui.components.SectionCard
import com.iguiyo.tujian.ui.theme.ThemedCard
import com.iguiyo.tujian.ui.theme.styleTokens
import com.iguiyo.tujian.ui.components.toast
import com.iguiyo.tujian.util.AudioRecorder
import com.iguiyo.tujian.util.DateUtils
import com.iguiyo.tujian.util.FileUtils
import com.iguiyo.tujian.util.ImageUtils
import com.iguiyo.tujian.util.PermissionUtils
import com.iguiyo.tujian.util.VideoThumbExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordEditScreen(
    navController: NavHostController,
    categoryId: Long,
    recordId: Long,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by AppGraph.settingsRepository.settings
        .collectAsStateWithLifecycle(initialValue = AppSettings())
    val fields by AppGraph.galleryRepository.fields(categoryId)
        .collectAsStateWithLifecycle(emptyList())

    var recordDate by remember { mutableStateOf(DateUtils.startOfToday()) }
    var note by remember { mutableStateOf("") }
    var values by remember { mutableStateOf<Map<Long, FieldValue>>(emptyMap()) }
    var createdAt by remember { mutableStateOf(0L) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showImageSource by remember { mutableStateOf(false) }
    var pendingImageFieldId by remember { mutableStateOf<Long?>(null) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    var recordingFieldId by remember { mutableStateOf<Long?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    val recorder = remember { AudioRecorder(context) }

    fun updateValue(fieldId: Long, transform: (FieldValue) -> FieldValue) {
        val current = values[fieldId] ?: FieldValue(fieldId = fieldId)
        values = values + (fieldId to transform(current))
    }

    LaunchedEffect(recordId) {
        if (recordId > 0) {
            withContext(Dispatchers.IO) { AppGraph.galleryRepository.getRecord(recordId) }?.let { record ->
                recordDate = DateUtils.startOfDay(record.recordDate)
                note = record.note
                createdAt = record.createdAt
                values = record.values.list.associateBy { it.fieldId }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (recorder.isRecording) recorder.cancel()
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(9)
    ) { uris ->
        val fieldId = pendingImageFieldId ?: return@rememberLauncherForActivityResult
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val results = withContext(Dispatchers.IO) {
                uris.map { uri ->
                    runCatching {
                        ImageUtils.importImageOrThrow(
                            context, uri, FileUtils.DIR_IMAGES,
                            settings.defaultCropRatio, maxDim = 1600, quality = 88
                        )
                    }
                }
            }
            val paths = results.mapNotNull { it.getOrNull() }
            if (paths.isNotEmpty()) updateValue(fieldId) { it.copy(mediaPaths = it.mediaPaths + paths) }
            val failed = results.count { it.isFailure }
            if (failed > 0) {
                val reason = results.firstNotNullOfOrNull { it.exceptionOrNull()?.message }
                context.toast("$failed 张图片导入失败：$reason")
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = cameraUri
        val fieldId = pendingImageFieldId
        if (success && uri != null && fieldId != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        ImageUtils.importImageOrThrow(
                            context, uri, FileUtils.DIR_IMAGES,
                            settings.defaultCropRatio, maxDim = 1600, quality = 88
                        )
                    }
                }
                result.onSuccess { path -> updateValue(fieldId) { it.copy(mediaPaths = it.mediaPaths + path) } }
                    .onFailure { context.toast("照片导入失败：${it.message}") }
            }
        }
    }

    fun launchCamera() {
        val fieldId = pendingImageFieldId ?: return
        val file = File(context.cacheDir, "camera_${System.currentTimeMillis()}.jpg")
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            cameraUri = uri
            pendingImageFieldId = fieldId
            cameraLauncher.launch(uri)
        }.onFailure { context.toast("无法启动相机：${it.message}") }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCamera() else context.toast("未授予相机权限")
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && recordingFieldId != null) {
            if (recorder.start()) isRecording = true else context.toast("录音启动失败")
        } else if (!granted) {
            context.toast("未授予录音权限")
        }
    }

    val audioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        val fieldId = recordingFieldId ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { FileUtils.copyUriOrThrow(context, uri, FileUtils.DIR_AUDIO, "m4a") }
            }
            result.onSuccess { path -> updateValue(fieldId) { it.copy(mediaPaths = it.mediaPaths + path) } }
                .onFailure { context.toast("录音导入失败：${it.message}") }
        }
    }

    val videoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        val fieldId = recordingFieldId ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { FileUtils.copyUriOrThrow(context, uri, FileUtils.DIR_VIDEO, "mp4") }
            }
            result.onSuccess { path ->
                // 抽视频首帧做封面（存同路径 xxx.jpg）
                scope.launch(Dispatchers.IO) { VideoThumbExtractor.extract(context, path) }
                updateValue(fieldId) { it.copy(mediaPaths = it.mediaPaths + path) }
            }.onFailure { e ->
                context.toast("视频导入失败：${e.message}")
            }
        }
    }

    fun save() {
        scope.launch {
            val record = CategoryRecord(
                id = if (recordId > 0) recordId else 0,
                categoryId = categoryId,
                recordDate = recordDate,
                note = note.trim(),
                values = FieldValues(values.values.toList()),
                createdAt = if (createdAt > 0) createdAt else System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            withContext(Dispatchers.IO) { AppGraph.galleryRepository.saveRecord(record) }
            onBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (recordId > 0) "编辑记录" else "新增记录") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = { save() }) { Text("保存", fontWeight = FontWeight.SemiBold) }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard(title = "日期") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        DateUtils.formatDate(recordDate) + " " + DateUtils.weekdayName(recordDate),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showDatePicker = true }) { Text("选择日期") }
                }
                Text(
                    "支持回溯补录任意历史日期",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (fields.isEmpty()) {
                SectionCard {
                    Text("该栏目还没有字段，请先到「字段配置」添加。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            fields.forEach { field ->
                SectionCard(title = field.name + if (field.unit != null) "（${field.unit}）" else "") {
                    FieldInput(
                        field = field,
                        value = values[field.id] ?: FieldValue(fieldId = field.id),
                        onValueChange = { updateValue(field.id) { _ -> it } },
                        onAddImage = { pendingImageFieldId = field.id; showImageSource = true },
                        onPickAudio = { recordingFieldId = field.id; audioLauncher.launch("audio/*") },
                        onPickVideo = { recordingFieldId = field.id; videoLauncher.launch("video/*") },
                        isRecording = isRecording && recordingFieldId == field.id,
                        onToggleRecord = {
                            if (recorder.isRecording) {
                                val path = recorder.stop()
                                isRecording = false
                                if (path != null) updateValue(field.id) { it.copy(mediaPaths = it.mediaPaths + path) }
                            } else {
                                recordingFieldId = field.id
                                if (PermissionUtils.granted(context, PermissionUtils.recordAudio())) {
                                    if (recorder.start()) isRecording = true
                                } else {
                                    micPermissionLauncher.launch(PermissionUtils.recordAudio())
                                }
                            }
                        }
                    )
                }
            }

            SectionCard(title = "备注") {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth().height(110.dp),
                    placeholder = { Text("补充说明（可选）") }
                )
            }
            Spacer(Modifier.height(30.dp))
        }
    }

    if (showDatePicker) {
        DatePickerDialogCompat(
            initialMillis = recordDate,
            onSelect = { recordDate = it; showDatePicker = false },
            onDismiss = { showDatePicker = false }
        )
    }

    if (showImageSource) {
        AlertDialog(
            onDismissRequest = { showImageSource = false },
            title = { Text("添加图片") },
            text = { Text("选择图片来源，图片会按「${settings.defaultCropRatio}」比例裁剪后保存到私有目录。") },
            confirmButton = {
                TextButton(onClick = {
                    showImageSource = false
                    galleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }) { Text("从相册选择") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showImageSource = false
                    if (PermissionUtils.granted(context, PermissionUtils.camera())) {
                        launchCamera()
                    } else {
                        cameraPermissionLauncher.launch(PermissionUtils.camera())
                    }
                }) { Text("拍照") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldInput(
    field: TemplateField,
    value: FieldValue,
    onValueChange: (FieldValue) -> Unit,
    onAddImage: () -> Unit,
    onPickAudio: () -> Unit,
    onPickVideo: () -> Unit,
    isRecording: Boolean,
    onToggleRecord: () -> Unit
) {
    val context = LocalContext.current
    when (field.fieldType) {
        FieldType.TEXT -> OutlinedTextField(
            value = value.text ?: "",
            onValueChange = { onValueChange(value.copy(text = it)) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("请输入${field.name}") }
        )

        FieldType.NUMBER -> OutlinedTextField(
            value = value.number?.let {
                if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString()
            } ?: "",
            onValueChange = { text ->
                onValueChange(value.copy(number = text.toDoubleOrNull()))
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("请输入数值${field.unit?.let { "（$it）" } ?: ""}") }
        )

        FieldType.QUALITY -> {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                field.qualityOptions.list.forEach { option ->
                    ColorTag(
                        text = option.label,
                        color = option.color,
                        selected = value.qualityLabel == option.label,
                        onClick = {
                            if (value.qualityLabel == option.label) {
                                onValueChange(value.copy(qualityLabel = null, qualityColor = null))
                            } else {
                                onValueChange(value.copy(qualityLabel = option.label, qualityColor = option.color))
                            }
                        }
                    )
                }
            }
            if (field.qualityOptions.list.isEmpty()) {
                Text("未配置标签选项", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        FieldType.IMAGE -> {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                value.mediaPaths.forEach { path ->
                    Box {
                        LocalImage(relativePath = path, modifier = Modifier.size(84.dp))
                        IconButton(
                            onClick = {
                                onValueChange(value.copy(mediaPaths = value.mediaPaths - path))
                                FileUtils.delete(context, path)
                            },
                            modifier = Modifier.align(Alignment.TopEnd).size(24.dp)
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "删除",
                                tint = Color.White
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                        .clickable { onAddImage() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "添加图片")
                }
            }
        }

        FieldType.AUDIO -> {
            Column {
                value.mediaPaths.forEach { path ->
                    MediaRow(path = path, isAudio = true) {
                        onValueChange(value.copy(mediaPaths = value.mediaPaths - path))
                        FileUtils.delete(context, path)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onToggleRecord) {
                        Text(if (isRecording) "停止录音" else "录音")
                    }
                    TextButton(onClick = onPickAudio) { Text("选择音频文件") }
                }
            }
        }

        FieldType.VIDEO -> {
            Column {
                value.mediaPaths.forEach { path ->
                    MediaRow(path = path, isAudio = false) {
                        onValueChange(value.copy(mediaPaths = value.mediaPaths - path))
                        FileUtils.delete(context, path)
                    }
                }
                TextButton(onClick = onPickVideo) { Text("选择视频文件") }
            }
        }
    }
}

@Composable
private fun MediaRow(path: String, isAudio: Boolean, onDelete: () -> Unit) {
    val context = LocalContext.current
    val tokens = styleTokens()
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { player?.release() }
            player = null
        }
    }
    ThemedCard(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        contentPadding = PaddingValues(0.dp)
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isAudio) {
                IconButton(onClick = {
                    runCatching {
                        player?.release()
                        val file = FileUtils.resolve(context, path)
                        player = MediaPlayer().apply {
                            setDataSource(file.absolutePath)
                            prepare()
                            start()
                        }
                    }
                }) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "试听")
                }
            }
            Text(
                File(path).name,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.title
            )
            IconButton(onClick = {
                runCatching { player?.release() }
                player = null
                onDelete()
            }) {
                Icon(Icons.Filled.Delete, contentDescription = "删除", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}
