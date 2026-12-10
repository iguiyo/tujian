package com.iguiyo.tujian.ui.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.ai.DownloadState
import com.iguiyo.tujian.ai.DownloadStatus
import com.iguiyo.tujian.ai.ModelDownloadManager
import com.iguiyo.tujian.ai.ModelSource
import com.iguiyo.tujian.ui.components.SectionCard
import com.iguiyo.tujian.ui.components.toast
import com.iguiyo.tujian.util.FileUtils
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelDownloadScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val states by ModelDownloadManager.states.collectAsStateWithLifecycle()
    val settings by AppGraph.settingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = com.iguiyo.tujian.data.db.entity.AppSettings()
    )

    var source by remember(settings.modelDownloadSource) {
        mutableStateOf(ModelSource.fromId(settings.modelDownloadSource))
    }
    var repo by remember { mutableStateOf("") }
    var fileName by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var sha256 by remember { mutableStateOf("") }
    var quantization by remember { mutableStateOf("Q4_K_M") }
    var paramSize by remember { mutableStateOf("0.5B") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("下载模型") },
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
            SectionCard(title = "下载源") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModelSource.entries.forEach { item ->
                        FilterChip(
                            selected = source == item,
                            onClick = {
                                source = item
                                scope.launch {
                                    AppGraph.settingsRepository.update { it.copy(modelDownloadSource = item.id) }
                                }
                            },
                            label = { Text(item.label) }
                        )
                    }
                }
            }

            SectionCard(title = "模型信息") {
                OutlinedTextField(
                    value = repo,
                    onValueChange = { repo = it },
                    label = { Text("仓库 ID 或完整直链") },
                    placeholder = { Text("Qwen/Qwen2.5-0.5B-Instruct-GGUF 或 https://...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("GGUF 文件名") },
                    placeholder = { Text("qwen2.5-0.5b-instruct-q4_k_m.gguf") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("显示名称（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = paramSize,
                        onValueChange = { paramSize = it },
                        label = { Text("参数量") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = quantization,
                        onValueChange = { quantization = it },
                        label = { Text("量化") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = sha256,
                    onValueChange = { sha256 = it },
                    label = { Text("SHA-256（可选，留空跳过校验）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii)
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    // 小模型（推荐手机用）
                    TextButton(onClick = {
                        repo = "Qwen/Qwen2.5-0.5B-Instruct-GGUF"
                        fileName = "qwen2.5-0.5b-instruct-q4_k_m.gguf"
                        displayName = "Qwen2.5 0.5B Instruct"
                        paramSize = "0.5B"
                        quantization = "Q4_K_M"
                        sha256 = ""
                    }) { Text("🐤 小模型 0.5B") }
                    // 中等模型
                    TextButton(onClick = {
                        repo = "Qwen/Qwen2.5-1.5B-Instruct-GGUF"
                        fileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf"
                        displayName = "Qwen2.5 1.5B Instruct"
                        paramSize = "1.5B"
                        quantization = "Q4_K_M"
                        sha256 = ""
                    }) { Text("🐣 中模型 1.5B") }
                    // 稍大模型
                    TextButton(onClick = {
                        repo = "Qwen/Qwen2.5-3B-Instruct-GGUF"
                        fileName = "qwen2.5-3b-instruct-q4_k_m.gguf"
                        displayName = "Qwen2.5 3B Instruct"
                        paramSize = "3B"
                        quantization = "Q4_K_M"
                        sha256 = ""
                    }) { Text("🐥 大模型 3B") }
                }
                Spacer(Modifier.height(4.dp))
                Button(
                    enabled = repo.isNotBlank() && fileName.isNotBlank(),
                    onClick = {
                        ModelDownloadManager.start(
                            context = context,
                            source = source,
                            repoOrUrl = repo.trim(),
                            fileName = fileName.trim(),
                            displayName = displayName.trim().ifBlank { fileName.trim() },
                            sha256 = sha256.trim().takeIf { it.isNotBlank() },
                            quantization = quantization.trim(),
                            paramSize = paramSize.trim()
                        )
                        context.toast("已加入下载队列，可在通知栏查看进度")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("开始下载") }
                Text(
                    "任务在后台通过 WorkManager 执行，支持暂停后继续（断点续传）。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            Text(
                "下载任务",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (states.isEmpty()) {
                Text(
                    "暂无下载任务",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                states.values.forEach { state ->
                    DownloadItem(
                        state = state,
                        onPause = { ModelDownloadManager.pause(context, state.workName) },
                        onResume = {
                            ModelDownloadManager.enqueue(
                                context = context,
                                url = state.url,
                                fileName = state.fileName,
                                displayName = state.displayName,
                                sha256 = null,
                                quantization = "",
                                paramSize = ""
                            )
                        },
                        onCancel = {
                            val part = File(
                                FileUtils.dir(context, FileUtils.DIR_MODELS),
                                "${state.fileName}.part"
                            )
                            ModelDownloadManager.cancel(context, state.workName, part)
                        }
                    )
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
private fun DownloadItem(
    state: DownloadState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(state.displayName, fontWeight = FontWeight.SemiBold)
            val statusText = when (state.status) {
                DownloadStatus.QUEUED -> "排队中"
                DownloadStatus.RUNNING -> "下载中 ${(state.progress * 100).toInt()}%"
                DownloadStatus.PAUSED -> "已暂停"
                DownloadStatus.COMPLETED -> "已完成"
                DownloadStatus.FAILED -> "失败：${state.error ?: "未知错误"}"
            }
            Text(
                statusText + " · " + FileUtils.formatSize(state.bytesDownloaded) +
                        if (state.totalBytes > 0) " / ${FileUtils.formatSize(state.totalBytes)}" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { state.progress },
                modifier = Modifier.fillMaxWidth().height(6.dp)
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                when (state.status) {
                    DownloadStatus.RUNNING, DownloadStatus.QUEUED -> TextButton(onClick = onPause) { Text("暂停") }
                    DownloadStatus.PAUSED, DownloadStatus.FAILED -> TextButton(onClick = onResume) { Text("继续") }
                    else -> {}
                }
                TextButton(onClick = onCancel) { Text("取消", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}
