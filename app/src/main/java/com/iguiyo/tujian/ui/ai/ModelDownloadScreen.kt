package com.iguiyo.tujian.ui.ai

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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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

    // 搜索相关状态
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<HfModelPreview>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var expandedRepo by remember { mutableStateOf<String?>(null) }
    var files by remember { mutableStateOf<List<HfGgufFile>>(emptyList()) }
    var filesLoading by remember { mutableStateOf(false) }

    val doSearch: (String) -> Unit = { q ->
        scope.launch {
            loading = true
            error = null
            expandedRepo = null
            try {
                results = HfModelApi.search(q, source = source)
            } catch (e: Exception) {
                error = e.message ?: "网络错误"
                results = emptyList()
            } finally {
                loading = false
            }
        }
    }

    // 初始自动搜一下"qwen"
    LaunchedEffect(Unit, source) { doSearch("qwen") }

    val expandRepo: (String) -> Unit = { repoId ->
        if (expandedRepo == repoId) { expandedRepo = null }
        else {
            expandedRepo = repoId
            scope.launch {
                filesLoading = true
                try { files = HfModelApi.listGgufFiles(repoId, source = source) }
                catch (_: Exception) { files = emptyList() }
                finally { filesLoading = false }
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
        context.toast("已加入下载队列：${gguf.fileName}")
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
            // ===== 顶部：搜索框 + 下载源切换 =====
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { nv -> query = nv },
                        modifier = Modifier.weight(1f),
                        label = { Text("搜索 GGUF 模型") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) }
                    )
                    Button(
                        enabled = !loading && query.isNotBlank(),
                        onClick = { doSearch(query) }
                    ) {
                        Text("搜索")
                    }
                }
                Spacer(Modifier.height(6.dp))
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

            // ===== 中部：搜索结果或加载态 =====
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    loading -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    error != null -> {
                        EmptyState("搜索失败：$error\n请检查网络连接")
                    }
                    results.isEmpty() -> {
                        EmptyState("没搜到相关模型\n试试 qwen / llama / deepseek / phi")
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(results, key = { it.repoId }) { preview ->
                                ModelPreviewCard(
                                    preview = preview,
                                    isExpanded = expandedRepo == preview.repoId,
                                    files = if (expandedRepo == preview.repoId) files else emptyList(),
                                    filesLoading = filesLoading && expandedRepo == preview.repoId,
                                    onToggle = { expandRepo(preview.repoId) },
                                    onDownload = { f -> startDownload(preview, f) }
                                )
                            }
                        }
                    }
                }
            }

            // ===== 底部：已有下载任务 =====
            if (states.isNotEmpty()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                ) {
                    Text("下载任务", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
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
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }
    }
}

/** 搜索结果里的单个模型预览卡片 */
@Composable
private fun ModelPreviewCard(
    preview: HfModelPreview,
    isExpanded: Boolean,
    files: List<HfGgufFile>,
    filesLoading: Boolean,
    onToggle: () -> Unit,
    onDownload: (HfGgufFile) -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onToggle() },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            preview.modelId.substringAfter('/'),
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        preview.author?.takeIf { preview.author != preview.modelId.substringAfter('/') }?.let {
                            Text(
                                " · by $it",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        preview.repoId,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (preview.downloads > 0) {
                            Text(
                                "${preview.downloads.formatCount()} 下载",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (preview.likes > 0) {
                            Text(
                                "⭐ ${preview.likes}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    // 标签
                    if (preview.tags.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            preview.tags.take(5).forEach { tag ->
                                Text(
                                    "#$tag",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                TextButton(onClick = { onToggle() }) {
                    Text(if (isExpanded) "收起" else "选择文件 →")
                }
            }

            // 展开：GGUF 文件列表
            if (isExpanded) {
                Spacer(Modifier.height(8.dp))
                if (filesLoading) {
                    Box(Modifier.fillMaxWidth().height(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(20.dp))
                    }
                } else if (files.isEmpty()) {
                    Text(
                        "这个仓库里没有找到 .gguf 文件",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    files.forEach { f ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(f.fileName, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    HfModelApi.formatSize(f.sizeBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { onDownload(f) }) {
                                Text("下载")
                            }
                        }
                    }
                }
            }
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
        shape = RoundedCornerShape(14.dp),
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

private fun Long.formatCount(): String = when {
    this >= 1_000_000 -> "%.1fM".format(this / 1_000_000.0)
    this >= 1_000 -> "%.1fK".format(this / 1_000.0)
    else -> toString()
}

private fun guessQuantization(fileName: String): String {
    val m = Regex("""(Q\d+_[A-Z0-9]+)""").find(fileName)
    return m?.value ?: ""
}

private fun guessParamSize(modelId: String, fileName: String): String {
    val src = "$modelId $fileName"
    val m = Regex("""(\d+(?:\.\d+)?[Bb])""").find(src)
    return m?.value ?: ""
}
