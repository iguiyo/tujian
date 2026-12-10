package com.iguiyo.tujian.ui.ai

import android.app.ActivityManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.ai.DownloadState
import com.iguiyo.tujian.ai.DownloadStatus
import com.iguiyo.tujian.ai.HfGgufFile
import com.iguiyo.tujian.ai.HfModelApi
import com.iguiyo.tujian.ai.HfModelPreview
import com.iguiyo.tujian.ai.ModelDownloadManager
import com.iguiyo.tujian.ai.ModelSource
import com.iguiyo.tujian.ui.components.EmptyState
import com.iguiyo.tujian.ui.components.toast
import com.iguiyo.tujian.util.FileUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<HfModelPreview>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // repoId -> files
    val filesMap = remember { mutableStateMapOf<String, List<HfGgufFile>>() }
    val filesLoadingMap = remember { mutableStateMapOf<String, Boolean>() }

    // RAM 推荐
    val ramGb = remember { deviceRamGb(context) }
    val ramRec = remember(ramGb) { recommendQuantization(ramGb) }

    val doSearch: (String) -> Unit = { q ->
        scope.launch {
            loading = true
            error = null
            filesMap.clear()
            try {
                results = HfModelApi.search(q, source = source)
                // 预拉取每个仓库的 GGUF 文件列表（并发，失败静默）
                results.forEach { preview ->
                    scope.launch {
                        filesLoadingMap[preview.repoId] = true
                        val files = runCatching {
                            HfModelApi.listGgufFiles(preview.repoId, source = source)
                        }.getOrDefault(emptyList())
                        filesMap[preview.repoId] = files
                        filesLoadingMap.remove(preview.repoId)
                    }
                }
            } catch (e: Exception) {
                error = e.message ?: "网络错误"
                results = emptyList()
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit, source) { doSearch("qwen") }

    // 所有 GGUF 文件列表都拉完后，按 RAM 推荐等级重新排序（有匹配推荐量化等级的仓库排最前）
    LaunchedEffect(filesMap.size, results.size, ramRec.tag) {
        if (results.isEmpty()) return@LaunchedEffect
        // 检查是否所有仓库都已拉完文件
        if (results.all { !filesLoadingMap.containsKey(it.repoId) }) {
            results = results.sortedByDescending { preview ->
                val files = filesMap[preview.repoId] ?: return@sortedByDescending 0
                if (files.isEmpty()) return@sortedByDescending 0
                val hasRec = files.any { it.fileName.contains(ramRec.tag, ignoreCase = true) }
                val hasAnyQ = files.any { it.fileName.contains("Q", ignoreCase = true) }
                when {
                    hasRec -> 3
                    hasAnyQ -> 2
                    else -> 1
                }
            }
        }
    }

    fun startDownload(preview: HfModelPreview, gguf: HfGgufFile) {
        val finalUrl = source.resolveUrl(preview.repoId, gguf.fileName)
        ModelDownloadManager.start(
            context = context,
            source = source,
            repoOrUrl = finalUrl,
            fileName = gguf.fileName,
            displayName = preview.modelId + " · " + guessQuantization(gguf.fileName),
            sha256 = null,
            quantization = guessQuantization(gguf.fileName),
            paramSize = guessParamSize(preview.modelId, gguf.fileName)
        )
        context.toast("已加入下载：${gguf.fileName}")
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
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // RAM 推荐条
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "💾 本机 ${ramGb}GB RAM · 建议 ${ramRec.label}（${ramRec.desc}）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 搜索框 + 下载源
            Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.weight(1f),
                        label = { Text("搜索 GGUF 模型") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) }
                    )
                    Button(
                        enabled = !loading && query.isNotBlank(),
                        onClick = { doSearch(query) }
                    ) { Text("搜索") }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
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

            // 结果列表
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    loading -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    error != null -> EmptyState("搜索失败：$error")
                    results.isEmpty() -> EmptyState("没搜到模型\n试试 qwen / llama / deepseek")
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(results, key = { it.repoId }) { preview ->
                                val files = filesMap[preview.repoId]
                                val loadingFiles = filesLoadingMap[preview.repoId] == true
                                ModelRow(
                                    preview = preview,
                                    files = files,
                                    loadingFiles = loadingFiles,
                                    onDownload = { f -> startDownload(preview, f) }
                                )
                            }
                        }
                    }
                }
            }

            // 底部下载任务
            if (states.isNotEmpty()) {
                Column(
                    Modifier.fillMaxWidth().padding(12.dp)
                ) {
                    Text("下载中", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    states.values.forEach { state ->
                        DownloadItem(
                            state = state,
                            onPause = { ModelDownloadManager.pause(context, state.workName) },
                            onResume = {
                                ModelDownloadManager.enqueue(
                                    context = context, url = state.url, fileName = state.fileName,
                                    displayName = state.displayName, sha256 = null, quantization = "", paramSize = ""
                                )
                            },
                            onCancel = {
                                val part = java.io.File(
                                    FileUtils.dir(context, FileUtils.DIR_MODELS), "${state.fileName}.part"
                                )
                                ModelDownloadManager.cancel(context, state.workName, part)
                            }
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }
    }
}

/** 精简的一行模型条目：模型名 / GGUF 大小 / 功能标签 / 下载按钮 */
@Composable
private fun ModelRow(
    preview: HfModelPreview,
    files: List<HfGgufFile>?,
    loadingFiles: Boolean,
    onDownload: (HfGgufFile) -> Unit
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 模型名
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            preview.modelId.substringAfter('/'),
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        // 功能标签
                        extractCapabilities(preview).forEach { cap ->
                            Text(
                                " $cap ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                        }
                    }
                    Text(
                        preview.repoId,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // 状态 + 下载按钮
                when {
                    loadingFiles -> {
                        CircularProgressIndicator(Modifier.size(20.dp))
                    }
                    files.isNullOrEmpty() -> {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("无 GGUF", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                    }
                    else -> {
                        // 选推荐的文件下载（优先匹配 RAM 推荐等级）
                        val rec = files.firstOrNull { it.fileName.contains(recommendQuantization(deviceRamGb(LocalContext.current)).tag, ignoreCase = true) }
                            ?: files.first()
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                HfModelApi.formatSize(rec.sizeBytes),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                guessQuantization(rec.fileName),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { onDownload(rec) }) {
                            Text("下载")
                        }
                    }
                }
            }

            // 如果有多个 GGUF 文件，显示一行小按钮可切
            if (!files.isNullOrEmpty() && files.size > 1) {
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    files.take(4).forEach { f ->
                        val q = guessQuantization(f.fileName)
                        val sz = HfModelApi.formatSize(f.sizeBytes)
                        FilterChip(
                            selected = false,
                            onClick = { onDownload(f) },
                            label = { Text("$q · $sz", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                    if (files.size > 4) {
                        Text(
                            "+${files.size - 4} 更多",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

/** 从 tags + pipeline_tag 提取功能标签（Vision / Code / TTS / Multimodal） */
private fun extractCapabilities(p: HfModelPreview): List<String> {
    val caps = mutableListOf<String>()
    val text = (p.tags + p.pipelineTag).joinToString(" ").lowercase()
    if ("image" in text || "vision" in text || "vl" in text || "multimodal" in text) caps += "Vision"
    if ("code" in text) caps += "Code"
    if ("tts" in text || "text-to-speech" in text || "speech" in text) caps += "TTS"
    if ("audio" in text) caps += "Audio"
    return caps
}

@Composable
private fun DownloadItem(
    state: DownloadState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
) {
    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(state.displayName, fontWeight = FontWeight.SemiBold)
            val statusText = when (state.status) {
                DownloadStatus.QUEUED -> "排队中"
                DownloadStatus.RUNNING -> "下载中 ${(state.progress * 100).toInt()}%"
                DownloadStatus.PAUSED -> "已暂停"
                DownloadStatus.COMPLETED -> "已完成"
                DownloadStatus.FAILED -> "失败：${state.error ?: ""}"
            }
            Text(
                statusText + " · " + FileUtils.formatSize(state.bytesDownloaded) +
                        if (state.totalBytes > 0) " / ${FileUtils.formatSize(state.totalBytes)}" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth().height(6.dp))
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

/** 读取设备总 RAM (GB) */
private fun deviceRamGb(context: Context): Int {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mi = ActivityManager.MemoryInfo()
    am.getMemoryInfo(mi)
    val totalGb = mi.totalMem / (1024.0 * 1024 * 1024)
    return totalGb.toInt().coerceAtLeast(2)
}

data class RamRec(val tag: String, val label: String, val desc: String)

/** 按 RAM 推荐 GGUF 量化等级 */
private fun recommendQuantization(ramGb: Int): RamRec = when {
    ramGb <= 4 -> RamRec("Q4_K_M", "Q4", "4bit 量化，最低显存")
    ramGb <= 6 -> RamRec("Q4_K_M", "Q4", "4bit 推荐，6GB 内存起步")
    ramGb <= 8 -> RamRec("Q5_K_M", "Q5", "5bit 平衡，8GB 内存")
    ramGb <= 12 -> RamRec("Q6_K", "Q6", "6bit 高质量，12GB 内存")
    else -> RamRec("Q8_0", "Q8", "8bit 原始精度，16GB+ 内存")
}

private fun guessQuantization(fileName: String): String {
    val m = Regex("""(Q\d+_[A-Z0-9]+|Q\d)""").find(fileName)
    return m?.value ?: ""
}

private fun guessParamSize(modelId: String, fileName: String): String {
    val src = "$modelId $fileName"
    val m = Regex("""(\d+(?:\.\d+)?[Bb])""").find(src)
    return m?.value ?: ""
}
