package com.iguiyo.tujian.ui.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import com.iguiyo.tujian.ui.theme.ThemedCard
import com.iguiyo.tujian.ui.theme.styleTokens
import com.iguiyo.tujian.util.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ModelDownloadScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val states by ModelDownloadManager.states.collectAsStateWithLifecycle()

    // 完成后短暂展示「已完成」再自动移除，避免主模型和 mmproj 都下完了顶部还一直挂着任务卡
    LaunchedEffect(states) {
        val done = states.values
            .filter { it.status == DownloadStatus.COMPLETED && it.error.isNullOrBlank() }
            .map { it.workName }
        if (done.isEmpty()) return@LaunchedEffect
        kotlinx.coroutines.delay(2500)
        done.forEach { ModelDownloadManager.remove(it) }
    }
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
    var mmprojFile by remember { mutableStateOf("") }
    var filesLoading by remember { mutableStateOf(false) }
    var repoFiles by remember { mutableStateOf<List<String>?>(null) }

    /** 从仓库拉取 .gguf 列表：避免手写文件名与仓库实际文件不匹配导致 404 */
    fun fetchRepoFiles() {
        if (filesLoading) return
        filesLoading = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { ModelRepoBrowser.listGguf(repo, source) }
            }
            filesLoading = false
            result.onSuccess { list ->
                if (list.isEmpty()) context.toast("该仓库里没有 .gguf 文件")
                else repoFiles = list
            }.onFailure {
                context.toast(it.message ?: "获取文件列表失败")
            }
        }
    }

    fun startDownload() {
        ModelDownloadManager.start(
            context = context,
            source = source,
            repoOrUrl = repo.trim(),
            fileName = fileName.trim(),
            displayName = displayName.trim().ifBlank { fileName.trim() },
            sha256 = sha256.trim().takeIf { it.isNotBlank() },
            quantization = quantization.trim(),
            paramSize = paramSize.trim(),
            mmprojFile = mmprojFile.trim()
        )
        context.toast("已加入下载队列，可在通知栏查看进度")
    }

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
        },
        // 固定底部按钮：选完推荐模型直接点这里，不用再滑到页面底部
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(
                        if (repo.isBlank()) "先填仓库或选一个推荐模型"
                        else "$repo${if (mmprojFile.isNotBlank()) " ＋ mmproj" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        enabled = repo.isNotBlank() && fileName.isNotBlank(),
                        onClick = { startDownload() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("开始下载") }
                }
            }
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
            // 下载任务放最上面：一进页面就能看到进度/失败原因，不用往下翻
            if (states.isNotEmpty()) {
                Text(
                    "下载任务",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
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
                                sha256 = state.sha256,
                                quantization = state.quantization,
                                paramSize = state.paramSize,
                                mmprojUrl = state.mmprojUrl,
                                mmprojFile = state.mmprojFile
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
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = mmprojFile,
                    onValueChange = { mmprojFile = it },
                    label = { Text("mmproj 文件名（视觉模型可选，留空跳过）") },
                    placeholder = { Text("mmproj-xxx-f16.gguf") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { fetchRepoFiles() }, enabled = !filesLoading) {
                        if (filesLoading) {
                            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.size(6.dp))
                        }
                        Text("从仓库获取文件列表")
                    }
                    Text(
                        "文件名对不上会 404",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(8.dp))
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
                        mmprojFile = pick.mmprojFile ?: ""
                        sha256 = ""
                        // 只在 HuggingFace 上有的仓库，自动切源，避免直接 404
                        pick.preferredSource?.let { target ->
                            if (source != target) {
                                source = target
                                scope.launch {
                                    AppGraph.settingsRepository.update {
                                        it.copy(modelDownloadSource = target.id)
                                    }
                                }
                                context.toast("已切换到 ${target.label}（该仓库只在 HuggingFace 上）")
                            }
                        }
                    }
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "任务在后台通过 WorkManager 执行，支持暂停后继续（断点续传）。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(30.dp))
        }
    }

    // 仓库文件选择：点「主模型」或「mmproj」各自回填，避免手输文件名出错
    repoFiles?.let { files ->
        AlertDialog(
            onDismissRequest = { repoFiles = null },
            title = { Text("仓库文件（${files.size} 个 .gguf）") },
            text = {
                Column(
                    Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    files.forEach { f ->
                        val isProj = f.contains("mmproj", ignoreCase = true)
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                f,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.labelSmall
                            )
                            TextButton(onClick = {
                                if (isProj) {
                                    mmprojFile = f
                                } else {
                                    fileName = f
                                    if (displayName.isBlank()) displayName = f.removeSuffix(".gguf")
                                }
                            }) { Text(if (isProj) "mmproj" else "主模型") }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { repoFiles = null }) { Text("完成") }
            }
        )
    }
}

@Composable
private fun DownloadItem(
    state: DownloadState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
) {
    ThemedCard(
        contentPadding = PaddingValues(0.dp),
        radius = 12.dp
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(state.displayName, fontWeight = FontWeight.SemiBold, color = styleTokens().title)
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
                color = styleTokens().body
            )
            // 主模型已完成但 mmproj 失败时，状态仍是 COMPLETED，错误必须单独显示出来
            if (state.status == DownloadStatus.COMPLETED && !state.error.isNullOrBlank()) {
                Text(
                    state.error ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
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

/** 推荐列表默认展示的条数，其余折叠，避免页面过长 */
private const val COMPACT_MODEL_COUNT = 4

private data class ModelPick(
    val repo: String,
    val file: String,
    val displayName: String,
    val paramSize: String,
    val quant: String,
    /** 视觉模型的多模态投影器文件名，下载时会一并拉取并绑定 mmprojPath */
    val mmprojFile: String? = null,
    /**
     * 该仓库只在某个源上存在（如 ggml-org / bartowski / openbmb 只在 HuggingFace，
     * 魔搭上没有同名仓库），选中时自动切源，避免一上来就 404。
     */
    val preferredSource: ModelSource? = null
)

private val RECOMMENDED_MODELS = listOf(
    // Qwen2.5 系列（中文好）
    ModelPick("Qwen/Qwen2.5-0.5B-Instruct-GGUF", "qwen2.5-0.5b-instruct-q4_k_m.gguf", "Qwen2.5 0.5B (中文)", "0.5B", "Q4_K_M"),
    ModelPick("Qwen/Qwen2.5-0.5B-Instruct-GGUF", "qwen2.5-0.5b-instruct-q5_k_m.gguf", "Qwen2.5 0.5B Q5", "0.5B", "Q5_K_M"),
    ModelPick("Qwen/Qwen2.5-1.5B-Instruct-GGUF", "qwen2.5-1.5b-instruct-q4_k_m.gguf", "Qwen2.5 1.5B (中文推荐)", "1.5B", "Q4_K_M"),
    ModelPick("Qwen/Qwen2.5-1.5B-Instruct-GGUF", "qwen2.5-1.5b-instruct-q5_k_m.gguf", "Qwen2.5 1.5B Q5", "1.5B", "Q5_K_M"),
    ModelPick("Qwen/Qwen2.5-3B-Instruct-GGUF", "qwen2.5-3b-instruct-q4_k_m.gguf", "Qwen2.5 3B (稍大)", "3B", "Q4_K_M"),
    ModelPick("Qwen/Qwen2.5-3B-Instruct-GGUF", "qwen2.5-3b-instruct-q5_k_m.gguf", "Qwen2.5 3B Q5", "3B", "Q5_K_M"),
    // Llama 3.2 系列（英文强；魔搭无同名仓库，自动切到 HF_MIRROR）
    ModelPick("bartowski/Llama-3.2-1B-Instruct-GGUF", "llama-3.2-1b-instruct-Q4_K_M.gguf", "Llama 3.2 1B Q4", "1B", "Q4_K_M", preferredSource = ModelSource.HF_MIRROR),
    ModelPick("bartowski/Llama-3.2-3B-Instruct-GGUF", "llama-3.2-3b-instruct-Q4_K_M.gguf", "Llama 3.2 3B Q4", "3B", "Q4_K_M", preferredSource = ModelSource.HF_MIRROR),
    // Phi 系列（微软，小而精；魔搭无同名仓库）
    ModelPick("microsoft/phi-2-GGUF", "phi-2-Q4_K_M.gguf", "Phi-2 Q4 (小而精)", "2.7B", "Q4_K_M", preferredSource = ModelSource.HF_MIRROR),
    ModelPick("microsoft/Phi-3-mini-4k-instruct-GGUF", "phi-3-mini-4k-instruct-Q4_K_M.gguf", "Phi-3 Mini Q4", "3.8B", "Q4_K_M", preferredSource = ModelSource.HF_MIRROR),
    // Mistral 系列（魔搭无同名仓库）
    ModelPick("Mistralai/Mistral-7B-Instruct-v0.3-GGUF", "mistral-7b-instruct-v0.3.Q4_K_M.gguf", "Mistral 7B Q4 (大)", "7B", "Q4_K_M", preferredSource = ModelSource.HF_MIRROR),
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

// 视觉 / 多模态模型：主模型 + mmproj 伴随文件会一并下载并绑定，
// 下载完成后模型会被标记为 Vision（支持图片输入）。
// 注：文件名随上游仓库可能微调，若提示 404 请用上方「从仓库获取文件列表」核对，
//     或切换下载源；mmproj 拉取失败不影响主模型使用。
private val RECOMMENDED_VISION_MODELS = listOf(
    // Qwen2-VL 2B：魔搭有完整仓库（主模型 Q5_K_M + mmproj），国内网络最稳
    ModelPick("radxa/Qwen2-VL-2B-Instruct-NOE", "Qwen2-VL-2B-Instruct-Q5_K_M.gguf", "Qwen2-VL 2B (视觉·轻量)", "2B", "Q5_K_M", "mmproj-Qwen2-VL-2b-Instruct-F16.gguf", ModelSource.MODEL_SCOPE),
    // Qwen2.5-VL 7B：魔搭 unsloth 完整同步，含 mmproj-F16.gguf
    ModelPick("unsloth/Qwen2.5-VL-7B-Instruct-GGUF", "Qwen2.5-VL-7B-Instruct-Q4_K_M.gguf", "Qwen2.5-VL 7B (视觉·高质量)", "7B", "Q4_K_M", "mmproj-F16.gguf", ModelSource.MODEL_SCOPE),
    // MiniCPM-V 2.6：轻量视觉、中文友好，魔搭有完整仓库
    ModelPick("openbmb/MiniCPM-V-2_6-gguf", "ggml-model-Q4_K_M.gguf", "MiniCPM-V 2.6 (视觉·中文)", "8B", "Q4_K_M", "mmproj-model-f16.gguf", ModelSource.MODEL_SCOPE),
    // Qwen2.5-VL 3B：魔搭仓库缺 mmproj，只能在 HuggingFace 系列源上下载
    ModelPick("bartowski/Qwen2.5-VL-3B-Instruct-GGUF", "Qwen2.5-VL-3B-Instruct-Q4_K_M.gguf", "Qwen2.5-VL 3B (视觉推荐)", "3B", "Q4_K_M", "mmproj-Qwen2.5-VL-3B-Instruct-f16.gguf", ModelSource.HF_MIRROR),
    // SmolVLM 500M：最小可用的视觉模型，主模型 + mmproj 约 0.6GB，老手机也能跑
    ModelPick("ggml-org/SmolVLM-500M-Instruct-GGUF", "SmolVLM-500M-Instruct-Q8_0.gguf", "SmolVLM 500M (视觉·超轻)", "0.5B", "Q8_0", "mmproj-SmolVLM-500M-Instruct-f16.gguf", ModelSource.HF_MIRROR),
    // SmolVLM2 2.2B：轻量多模态，看图描述、短视频理解都够用
    ModelPick("ggml-org/SmolVLM2-2.2B-Instruct-GGUF", "SmolVLM2-2.2B-Instruct-Q4_K_M.gguf", "SmolVLM2 2.2B (视觉·轻量)", "2.2B", "Q4_K_M", "mmproj-SmolVLM2-2.2B-Instruct-f16.gguf", ModelSource.HF_MIRROR),
    // InternVL3 2B：中文与文档/表格截图识别稳定，Q4 主模型约 1.1GB
    ModelPick("ggml-org/InternVL3-2B-Instruct-GGUF", "InternVL3-2B-Instruct-Q4_K_M.gguf", "InternVL3 2B (视觉·中文)", "2B", "Q4_K_M", "mmproj-InternVL3-2B-Instruct-f16.gguf", ModelSource.HF_MIRROR),
    // MiniCPM-V 4.0：4B 中文 OCR 强，比 2.6 更小，适合拍书/拍单据
    ModelPick("openbmb/MiniCPM-V-4-gguf", "ggml-model-Q4_K_M.gguf", "MiniCPM-V 4.0 (视觉·中文OCR)", "4B", "Q4_K_M", "mmproj-model-f16.gguf", ModelSource.HF_MIRROR),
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
        ThemedCard(
            tint = MaterialTheme.colorScheme.primary,
            contentPadding = PaddingValues(0.dp),
            radius = 12.dp
        ) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text("🔍 设备检测", fontWeight = FontWeight.Bold, fontSize = MaterialTheme.typography.titleSmall.fontSize, color = styleTokens().title)
                Spacer(Modifier.height(4.dp))
                Text("总 RAM: ${report.totalRamMb}MB · 可用: ${report.availRamMb}MB", style = MaterialTheme.typography.labelSmall)
                Text("推荐参数规模: **$recommendedSize**（约 ${paramSizeToEstMb(recommendedSize)}MB 运行时）", style = MaterialTheme.typography.bodyMedium)
                Text("下载源: ${source.label}", style = MaterialTheme.typography.labelSmall, color = styleTokens().body)
            }
        }
        Spacer(Modifier.height(8.dp))

        Text("快速选择（点一下填入）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))

        // 按 RAM 推荐优先显示；默认只列前几项，避免页面过长要一直下滑
        val sorted = RECOMMENDED_MODELS.sortedByDescending { it.paramSize == recommendedSize }
        var showAllText by remember { mutableStateOf(false) }
        val visible = if (showAllText) sorted else sorted.take(COMPACT_MODEL_COUNT)

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            visible.forEach { pick ->
                RecommendationRow(pick, recommended = pick.paramSize == recommendedSize) { onPick(pick) }
            }
        }
        if (sorted.size > COMPACT_MODEL_COUNT) {
            TextButton(onClick = { showAllText = !showAllText }) {
                Text(if (showAllText) "收起" else "展开全部 ${sorted.size} 个文本模型")
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            "🖼️ 视觉模型（多模态，可看图）",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            "视觉模型由「主模型 + mmproj 投影器」组成，会一并下载并自动绑定；下载完成后模型会显示 Vision 标签，对话中可发送图片。若提示 404，请用上方「从仓库获取文件列表」核对文件名，或切换下载源。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        var showAllVision by remember { mutableStateOf(false) }
        val visibleVision = if (showAllVision) RECOMMENDED_VISION_MODELS
        else RECOMMENDED_VISION_MODELS.take(COMPACT_MODEL_COUNT)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            visibleVision.forEach { pick ->
                RecommendationRow(pick, recommended = false, vision = true) { onPick(pick) }
            }
        }
        if (RECOMMENDED_VISION_MODELS.size > COMPACT_MODEL_COUNT) {
            TextButton(onClick = { showAllVision = !showAllVision }) {
                Text(
                    if (showAllVision) "收起视觉模型"
                    else "展开全部 ${RECOMMENDED_VISION_MODELS.size} 个视觉模型"
                )
            }
        }
    }
}

@Composable
private fun RecommendationRow(
    pick: ModelPick,
    recommended: Boolean,
    vision: Boolean = false,
    onClick: () -> Unit
) {
    ThemedCard(
        modifier = Modifier.fillMaxWidth(),
        tint = when {
            vision -> MaterialTheme.colorScheme.tertiary
            recommended -> MaterialTheme.colorScheme.secondary
            else -> null
        },
        onClick = onClick,
        contentPadding = PaddingValues(0.dp),
        radius = 12.dp
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(pick.displayName, fontWeight = FontWeight.Medium, color = styleTokens().title)
                val sub = buildString {
                    append(pick.repo.substringAfterLast('/'))
                    append(" · ")
                    append(pick.quant)
                    append(" · 约 ")
                    append(estimateSizeMb(pick))
                    append("MB")
                    if (vision) append(" · 含 mmproj")
                }
                Text(sub, style = MaterialTheme.typography.labelSmall, color = styleTokens().body)
            }
            val (label, color, bold) = when {
                vision -> Triple("🖼️ 视觉", MaterialTheme.colorScheme.tertiary, true)
                recommended -> Triple("⭐ 推荐", MaterialTheme.colorScheme.primary, true)
                else -> Triple("填入", styleTokens().body, false)
            }
            Text(
                label,
                color = color,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

private fun paramSizeToEstMb(size: String): Long = when(size) {
    "0.5B" -> 500; "0.6B" -> 600; "1B" -> 900; "1.5B" -> 1300; "1.7B" -> 1500
    "2B" -> 1900; "2.2B" -> 2200; "2.7B" -> 2200; "3B" -> 2600; "3.8B" -> 3300; "4B" -> 3500
    "7B" -> 6000; "8B" -> 7000
    else -> 2000
}

private fun estimateSizeMb(pick: ModelPick): Long {
    val base = paramSizeToEstMb(pick.paramSize)
    return (base * 1.25).toLong()  // Q4 实际约为参数规模的 1.25 倍
}
