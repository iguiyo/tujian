package com.iguiyo.tujian.ui.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import com.iguiyo.tujian.ai.HardwareDetector
import com.iguiyo.tujian.ai.ModelDownloadManager
import com.iguiyo.tujian.ai.ModelSource
import com.iguiyo.tujian.ui.components.SectionCard
import com.iguiyo.tujian.ui.components.toast
import com.iguiyo.tujian.util.FileUtils
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                Spacer(Modifier.height(12.dp))
                // ★ 丰富的模型推荐区
                ModelRecommendationPanel(
                    context = context,
                    source = source,
                    onPick = { pick ->
                        repo = pick.repo
                        fileName = pick.file
                        displayName = pick.displayName
                        paramSize = pick.paramSize
                        quantization = pick.quant
                        sha256 = ""
                    }
                )
                Spacer(Modifier.height(12.dp))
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

// ========== 模型推荐面板 ==========

private data class ModelPick(
    val repo: String,
    val file: String,
    val displayName: String,
    val paramSize: String,
    val quant: String
)

private val RECOMMENDED_MODELS = listOf(
    // Qwen2.5 系列（中文好）
    ModelPick("Qwen/Qwen2.5-0.5B-Instruct-GGUF", "qwen2.5-0.5b-instruct-q4_k_m.gguf", "Qwen2.5 0.5B (中文)", "0.5B", "Q4_K_M"),
    ModelPick("Qwen/Qwen2.5-0.5B-Instruct-GGUF", "qwen2.5-0.5b-instruct-q5_k_m.gguf", "Qwen2.5 0.5B Q5", "0.5B", "Q5_K_M"),
    ModelPick("Qwen/Qwen2.5-1.5B-Instruct-GGUF", "qwen2.5-1.5b-instruct-q4_k_m.gguf", "Qwen2.5 1.5B (中文推荐)", "1.5B", "Q4_K_M"),
    ModelPick("Qwen/Qwen2.5-1.5B-Instruct-GGUF", "qwen2.5-1.5b-instruct-q5_k_m.gguf", "Qwen2.5 1.5B Q5", "1.5B", "Q5_K_M"),
    ModelPick("Qwen/Qwen2.5-3B-Instruct-GGUF", "qwen2.5-3b-instruct-q4_k_m.gguf", "Qwen2.5 3B (稍大)", "3B", "Q4_K_M"),
    ModelPick("Qwen/Qwen2.5-3B-Instruct-GGUF", "qwen2.5-3b-instruct-q5_k_m.gguf", "Qwen2.5 3B Q5", "3B", "Q5_K_M"),
    // Llama 3.2 系列（英文强）
    ModelPick("bartowski/Llama-3.2-1B-Instruct-GGUF", "llama-3.2-1b-instruct-Q4_K_M.gguf", "Llama 3.2 1B Q4", "1B", "Q4_K_M"),
    ModelPick("bartowski/Llama-3.2-3B-Instruct-GGUF", "llama-3.2-3b-instruct-Q4_K_M.gguf", "Llama 3.2 3B Q4", "3B", "Q4_K_M"),
    // Phi 系列（微软，小而精）
    ModelPick("microsoft/phi-2-GGUF", "phi-2-Q4_K_M.gguf", "Phi-2 Q4 (小而精)", "2.7B", "Q4_K_M"),
    ModelPick("microsoft/Phi-3-mini-4k-instruct-GGUF", "phi-3-mini-4k-instruct-Q4_K_M.gguf", "Phi-3 Mini Q4", "3.8B", "Q4_K_M"),
    // Mistral 系列
    ModelPick("Mistralai/Mistral-7B-Instruct-v0.3-GGUF", "mistral-7b-instruct-v0.3.Q4_K_M.gguf", "Mistral 7B Q4 (大)", "7B", "Q4_K_M"),
    // Qwen3 混合推理系列（可在对话栏切换思考 / 直接回答）
    ModelPick("Qwen/Qwen3-0.6B-GGUF", "Qwen3-0.6B-Q4_K_M.gguf", "Qwen3 0.6B (轻量思考)", "0.6B", "Q4_K_M"),
    ModelPick("Qwen/Qwen3-1.7B-GGUF", "Qwen3-1.7B-Q4_K_M.gguf", "Qwen3 1.7B (思考推荐)", "1.7B", "Q4_K_M"),
    ModelPick("Qwen/Qwen3-4B-GGUF", "Qwen3-4B-Q4_K_M.gguf", "Qwen3 4B (高质量思考)", "4B", "Q4_K_M"),
    // 编程与更大参数模型
    ModelPick("Qwen/Qwen2.5-Coder-1.5B-Instruct-GGUF", "qwen2.5-coder-1.5b-instruct-q4_k_m.gguf", "Qwen2.5 Coder 1.5B (编程)", "1.5B", "Q4_K_M"),
    ModelPick("Qwen/Qwen2.5-7B-Instruct-GGUF", "qwen2.5-7b-instruct-q4_k_m.gguf", "Qwen2.5 7B Q4 (大)", "7B", "Q4_K_M"),
    // DeepSeek R1 推理系列（中文推理）
    ModelPick("unsloth/DeepSeek-R1-Distill-Qwen-1.5B-GGUF", "DeepSeek-R1-Distill-Qwen-1.5B-Q4_K_M.gguf", "DeepSeek R1 1.5B (思考)", "1.5B", "Q4_K_M"),
    ModelPick("unsloth/DeepSeek-R1-Distill-Qwen-7B-GGUF", "DeepSeek-R1-Distill-Qwen-7B-Q4_K_M.gguf", "DeepSeek R1 7B (思考·大)", "7B", "Q4_K_M"),
)

@Composable
private fun ModelRecommendationPanel(
    context: android.content.Context,
    source: ModelSource,
    onPick: (ModelPick) -> Unit
) {
    // 检测手机 RAM，推荐最合适的参数规模
    val report = remember { HardwareDetector.report(context) }
    val recommendedSize = remember { HardwareDetector.recommendedParamSize(report.availRamMb) }

    Column {
        // 🔍 RAM 检测
        Card(colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        )) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text("🔍 设备检测", fontWeight = FontWeight.Bold, fontSize = MaterialTheme.typography.titleSmall.fontSize)
                Spacer(Modifier.height(4.dp))
                Text("总 RAM: ${report.totalRamMb}MB · 可用: ${report.availRamMb}MB", style = MaterialTheme.typography.labelSmall)
                Text("推荐参数规模: **$recommendedSize**（约 ${paramSizeToEstMb(recommendedSize)}MB 运行时）", style = MaterialTheme.typography.bodyMedium)
                Text("下载源: ${source.label}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(8.dp))

        Text("快速选择（点一下填入）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))

        // 按 RAM 推荐优先显示
        val sorted = RECOMMENDED_MODELS.sortedByDescending { it.paramSize == recommendedSize }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            sorted.forEach { pick ->
                val isRecommended = pick.paramSize == recommendedSize
                Card(
                    onClick = { onPick(pick) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isRecommended) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f) else MaterialTheme.colorScheme.surface
                    )
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(pick.displayName, fontWeight = FontWeight.Medium)
                            Text("${pick.repo.substringAfterLast('/')} · ${pick.quant} · 约 ${estimateSizeMb(pick)}MB",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (isRecommended) {
                            Text("⭐ 推荐", color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                        } else {
                            Text("填入", color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

private fun paramSizeToEstMb(size: String): Long = when(size) {
    "0.5B" -> 500; "0.6B" -> 600; "1B" -> 900; "1.5B" -> 1300; "1.7B" -> 1500
    "2.7B" -> 2200; "3B" -> 2600; "3.8B" -> 3300; "4B" -> 3500; "7B" -> 6000
    else -> 2000
}

private fun estimateSizeMb(pick: ModelPick): Long {
    val base = paramSizeToEstMb(pick.paramSize)
    return (base * 1.25).toLong()  // Q4 实际约为参数规模的 1.25 倍
}
