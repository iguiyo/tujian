package com.iguiyo.tujian.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.ai.RuntimeStatus
import com.iguiyo.tujian.ui.components.ConfirmDialog
import com.iguiyo.tujian.ui.components.SectionCard
import com.iguiyo.tujian.ui.components.toast
import com.iguiyo.tujian.util.FileUtils
import com.iguiyo.tujian.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageCleanScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val runtime by AppGraph.runtimeModelManager.state.collectAsStateWithLifecycle()

    var cacheSize by remember { mutableStateOf(0L) }
    var refresh by remember { mutableIntStateOf(0) }
    var confirmCache by remember { mutableStateOf(false) }
    var confirmUnload by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }

    LaunchedEffect(refresh) {
        cacheSize = withContext(Dispatchers.IO) { FileUtils.dirSize(context.cacheDir) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("缓存与清理") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                    }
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
            SectionCard(title = "临时缓存") {
                Text("当前占用：${FileUtils.formatSize(cacheSize)}")
                Text(
                    "清理缩略图、相机临时文件等缓存。不会删除记录、原图、音视频、模型文件、密钥和设置。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { confirmCache = true }) { Text("清理临时缓存") }
            }

            SectionCard(title = "运行内存") {
                Text(
                    if (runtime.status == RuntimeStatus.LOADED) "已加载：${runtime.modelName}"
                    else "当前没有加载本地模型",
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "只释放推理运行内存与 KV Cache，模型文件仍然保留在磁盘。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { confirmUnload = true },
                    enabled = runtime.status == RuntimeStatus.LOADED
                ) { Text("释放当前加载的模型") }
            }

            SectionCard(title = "高级清理") {
                Text(
                    "危险操作，删除后无法恢复，请谨慎使用。",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { showAdvanced = true }) { Text("进入高级清理") }
            }
            Spacer(Modifier.height(20.dp))
        }
    }

    if (confirmCache) {
        ConfirmDialog(
            title = "清理临时缓存",
            message = "将删除缩略图与临时文件，不会影响你的记录和媒体原件。确定继续吗？",
            confirmText = "清理",
            onConfirm = {
                scope.launch {
                    withContext(Dispatchers.IO) {
                        ImageUtils.clearThumbnailCache(context)
                        context.cacheDir.listFiles()?.forEach { file ->
                            if (file.name != "thumbs") runCatching { file.deleteRecursively() }
                        }
                        runCatching { File(context.cacheDir, "thumbs").deleteRecursively() }
                    }
                    refresh++
                    context.toast("临时缓存已清理")
                }
            },
            onDismiss = { confirmCache = false }
        )
    }

    if (confirmUnload) {
        ConfirmDialog(
            title = "释放运行内存",
            message = "将卸载当前模型并释放推理内存、KV Cache，模型文件不会被删除。",
            confirmText = "释放",
            onConfirm = {
                scope.launch(Dispatchers.Default) {
                    AppGraph.runtimeModelManager.unload()
                    withContext(Dispatchers.Main) {
                        context.toast("已释放模型运行内存")
                    }
                }
            },
            onDismiss = { confirmUnload = false }
        )
    }

    if (showAdvanced) {
        AdvancedCleanDialog(
            onDismiss = { showAdvanced = false },
            onConfirm = { clearGallery, clearPlan, clearChat ->
                scope.launch {
                    withContext(Dispatchers.IO) {
                        if (clearGallery) AppGraph.galleryRepository.clearAllRecords()
                        if (clearPlan) AppGraph.planRepository.clearAllCheckIns()
                        if (clearChat) AppGraph.aiRepository.clearAllDialog()
                    }
                    showAdvanced = false
                    context.toast("已执行高级清理")
                }
            }
        )
    }
}

@Composable
private fun AdvancedCleanDialog(
    onDismiss: () -> Unit,
    onConfirm: (Boolean, Boolean, Boolean) -> Unit
) {
    var clearGallery by remember { mutableStateOf(false) }
    var clearPlan by remember { mutableStateOf(false) }
    var clearChat by remember { mutableStateOf(false) }
    var confirmText by remember { mutableStateOf("") }
    val canConfirm = (clearGallery || clearPlan || clearChat) && confirmText == "删除"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("高级清理") },
        text = {
            Column {
                Text("选择要清空的数据：", color = MaterialTheme.colorScheme.error)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = clearGallery, onCheckedChange = { clearGallery = it })
                    Text("清空图鉴记录（保留栏目与字段）")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = clearPlan, onCheckedChange = { clearPlan = it })
                    Text("清空计划打卡记录（保留计划）")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = clearChat, onCheckedChange = { clearChat = it })
                    Text("清空全部 AI 对话记录")
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text("请输入「删除」以确认：", style = MaterialTheme.typography.labelMedium)
                OutlinedTextField(
                    value = confirmText,
                    onValueChange = { confirmText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = canConfirm,
                onClick = { onConfirm(clearGallery, clearPlan, clearChat) }
            ) { Text("确认清理") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
