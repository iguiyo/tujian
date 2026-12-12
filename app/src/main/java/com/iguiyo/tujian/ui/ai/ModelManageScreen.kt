package com.iguiyo.tujian.ui.ai

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.ai.HardwareDetector
import com.iguiyo.tujian.ai.HardwareReport
import com.iguiyo.tujian.ai.LoadLevel
import com.iguiyo.tujian.ai.RuntimeStatus
import com.iguiyo.tujian.data.db.entity.LocalModelInfo
import com.iguiyo.tujian.ui.Routes
import com.iguiyo.tujian.ui.components.ConfirmDialog
import com.iguiyo.tujian.ui.components.EmptyState
import com.iguiyo.tujian.ui.components.InfoRow
import com.iguiyo.tujian.ui.components.SectionCard
import com.iguiyo.tujian.ui.components.toast
import com.iguiyo.tujian.ui.theme.ThemedCard
import com.iguiyo.tujian.ui.theme.styleTokens
import com.iguiyo.tujian.util.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelManageScreen(navController: NavHostController, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val models by AppGraph.modelRepository.models.collectAsStateWithLifecycle(emptyList())
    val runtime by AppGraph.runtimeModelManager.state.collectAsStateWithLifecycle()
    val hardware = remember { HardwareDetector.report(context) }

    var deleteTarget by remember { mutableStateOf<LocalModelInfo?>(null) }
    var loadTarget by remember { mutableStateOf<LocalModelInfo?>(null) }
    var loadReport by remember { mutableStateOf<HardwareReport?>(null) }
    var hashResult by remember { mutableStateOf<String?>(null) }
    var mmprojTarget by remember { mutableStateOf<LocalModelInfo?>(null) }

    fun performLoad(model: LocalModelInfo) {
        scope.launch {
            val settings = withContext(Dispatchers.IO) { AppGraph.settingsRepository.current() }
            val ok = AppGraph.runtimeModelManager.load(
                modelId = model.id,
                modelPath = model.filePath,
                modelName = model.displayName,
                settings = settings
            )
            if (ok) context.toast("模型已加载") else {
                context.toast(AppGraph.runtimeModelManager.state.value.error ?: "加载失败")
            }
        }
    }

    fun requestLoad(model: LocalModelInfo) {
        val report = HardwareDetector.report(context, model.sizeBytes)
        if (report.level == LoadLevel.RECOMMENDED) {
            performLoad(model)
        } else {
            loadReport = report
            loadTarget = model
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val displayName = FileUtils.displayName(context, uri)
            val safeName = displayName.replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .ifBlank { "imported_${System.currentTimeMillis()}.gguf" }
            withContext(Dispatchers.IO) {
                val target = File(FileUtils.dir(context, FileUtils.DIR_MODELS), safeName)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(target).use { output -> input.copyTo(output) }
                }
                if (target.exists() && target.length() > 0) {
                    AppGraph.modelRepository.add(
                        LocalModelInfo(
                            displayName = safeName.removeSuffix(".gguf"),
                            fileName = safeName,
                            filePath = target.absolutePath,
                            sizeBytes = target.length(),
                            sourceUrl = "本地导入"
                        )
                    )
                }
            }
            context.toast("模型导入完成")
        }
    }

    // 为视觉模型手动指定 mmproj 投影器（下载链路之外的兜底入口）
    val mmprojLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val target = mmprojTarget
        mmprojTarget = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val displayName = FileUtils.displayName(context, uri)
                    val safeName = displayName.replace(Regex("[\\\\/:*?\"<>|]"), "_")
                        .ifBlank { "mmproj_${System.currentTimeMillis()}.gguf" }
                    val file = File(FileUtils.dir(context, FileUtils.DIR_MODELS), safeName)
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(file).use { output -> input.copyTo(output) }
                    }
                    if (!file.exists() || file.length() == 0L) return@runCatching false
                    AppGraph.modelRepository.setMmproj(target.id, file.absolutePath)
                    true
                }.getOrDefault(false)
            }
            context.toast(
                if (ok) "已绑定 mmproj，重新加载该模型后即可看图" else "mmproj 绑定失败"
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("本地模型管理") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!AppGraph.runtimeModelManager.nativeAvailable) {
                item {
                    ThemedCard(
                        tint = MaterialTheme.colorScheme.error,
                        contentPadding = PaddingValues(0.dp),
                        radius = 12.dp
                    ) {
                        Text(
                            "当前安装包未内置 llama.cpp 原生库（libllama_jni.so），本地推理暂不可用。\n" +
                                    "请安装包含原生库的完整安装包；模型下载与导入功能不受影响。",
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            item {
                SectionCard(title = "设备硬件") {
                    InfoRow("运行内存", "${hardware.availRamMb} MB 可用 / ${hardware.totalRamMb} MB")
                    InfoRow("可用存储", "${hardware.freeStorageMb} MB")
                    InfoRow("CPU 架构", "${hardware.abi} · ${hardware.cpuCores} 核")
                    InfoRow("Vulkan", if (hardware.supportsVulkan) "支持" else "不支持")
                    InfoRow("加载建议", hardware.level.label)
                    Text(
                        hardware.suggestion,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                SectionCard(title = "运行状态") {
                    when (runtime.status) {
                        RuntimeStatus.LOADED -> {
                            Text("已加载：${runtime.modelName}", fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(onClick = { AppGraph.runtimeModelManager.unload() }) {
                                Text("卸载模型（仅释放运行内存）")
                            }
                        }
                        RuntimeStatus.LOADING -> Text("正在加载…")
                        RuntimeStatus.IDLE -> Text("当前没有加载模型")
                    }
                    if (runtime.error != null) {
                        Text(
                            runtime.error ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { navController.navigate(Routes.MODEL_DOWNLOAD) },
                        modifier = Modifier.weight(1f)
                    ) { Text("下载模型") }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.weight(1f)
                    ) { Text("本地导入 GGUF") }
                }
            }

            item {
                Text("已下载的模型", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }

            if (models.isEmpty()) {
                item { EmptyState("还没有本地模型") }
            } else {
                items(models, key = { it.id }) { model ->
                    var menuOpen by remember { mutableStateOf(false) }
                    val isLoaded = runtime.status == RuntimeStatus.LOADED && runtime.modelId == model.id
                    ThemedCard(
                        contentPadding = PaddingValues(0.dp),
                        radius = 14.dp
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(model.displayName, fontWeight = FontWeight.SemiBold, color = styleTokens().title)
                                        if (isLoaded) {
                                            Spacer(Modifier.size(6.dp))
                                            Text(
                                                "运行中",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Text(
                                        listOfNotNull(
                                            FileUtils.formatSize(model.sizeBytes),
                                            model.paramSize.takeIf { it.isNotBlank() },
                                            model.quantization.takeIf { it.isNotBlank() },
                                            if (model.verified) "已校验" else "未校验"
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = styleTokens().body
                                    )
                                }
                                Box {
                                    IconButton(onClick = { menuOpen = true }) {
                                        Icon(Icons.Filled.MoreVert, contentDescription = "更多")
                                    }
                                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                        if (isLoaded) {
                                            DropdownMenuItem(
                                                text = { Text("卸载（释放内存）") },
                                                onClick = {
                                                    menuOpen = false
                                                    AppGraph.runtimeModelManager.unload()
                                                }
                                            )
                                        } else {
                                            DropdownMenuItem(
                                                text = { Text("加载模型") },
                                                onClick = { menuOpen = false; requestLoad(model) }
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    if (model.mmprojPath.isNullOrBlank()) "指定 mmproj（视觉）"
                                                    else "更换 mmproj 投影器"
                                                )
                                            },
                                            onClick = {
                                                menuOpen = false
                                                mmprojTarget = model
                                                mmprojLauncher.launch(arrayOf("*/*"))
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("校验 SHA-256") },
                                            onClick = {
                                                menuOpen = false
                                                scope.launch {
                                                    val hash = withContext(Dispatchers.IO) {
                                                        AppGraph.modelRepository.sha256(File(model.filePath))
                                                    }
                                                    hashResult = when {
                                                        hash == null -> "无法读取模型文件"
                                                        model.sha256.isNullOrBlank() -> "实际 SHA-256：\n$hash\n\n（当前记录没有预期哈希）"
                                                        hash.equals(model.sha256, true) -> "校验通过 ✅"
                                                        else -> "校验失败 ❌\n实际：$hash\n预期：${model.sha256}"
                                                    }
                                                    if (hash != null && hash.equals(model.sha256, true)) {
                                                        AppGraph.modelRepository.setVerified(model.id, true)
                                                    }
                                                }
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("删除模型文件", color = MaterialTheme.colorScheme.error) },
                                            onClick = { menuOpen = false; deleteTarget = model }
                                        )
                                    }
                                }
                            }

                            // 视觉（mmproj）开关：关闭只记状态、保留已下载的投影器路径，
                            // 再次打开直接恢复，不用去文件选择器里找私有目录（那里也看不到）
                            val hasMmproj = !model.mmprojPath.isNullOrBlank()
                            val visionOn = hasMmproj && model.visionEnabled
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "视觉（mmproj）",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = styleTokens().title
                                    )
                                    Text(
                                        when {
                                            visionOn -> "已启用 · " + File(model.mmprojPath.orEmpty()).name
                                            hasMmproj -> "已关闭 · 投影器已就绪，打开即可恢复"
                                            else -> "未启用：仅文本对话，无法看图"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (visionOn) MaterialTheme.colorScheme.tertiary else styleTokens().body
                                    )
                                }
                                Switch(
                                    checked = visionOn,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            if (hasMmproj) {
                                                // 已下载过投影器：直接恢复，不再弹文件选择器
                                                scope.launch {
                                                    withContext(Dispatchers.IO) {
                                                        AppGraph.modelRepository.setVisionEnabled(model.id, true)
                                                    }
                                                    context.toast(
                                                        if (isLoaded) "已开启视觉，重新加载模型后生效"
                                                        else "已开启视觉"
                                                    )
                                                }
                                            } else {
                                                mmprojTarget = model
                                                mmprojLauncher.launch(arrayOf("*/*"))
                                            }
                                        } else {
                                            scope.launch {
                                                withContext(Dispatchers.IO) {
                                                    AppGraph.modelRepository.setVisionEnabled(model.id, false)
                                                }
                                                context.toast(
                                                    if (isLoaded) "已关闭视觉，重新加载模型后生效"
                                                    else "已关闭视觉"
                                                )
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(40.dp)) }
        }
    }

    loadTarget?.let { model ->
        val report = loadReport
        AlertDialog(
            onDismissRequest = { loadTarget = null; loadReport = null },
            title = { Text("内存提示") },
            text = {
                Text(
                    if (report != null) {
                        "预估需要 ${report.estimatedNeedMb} MB 内存，当前可用 ${report.availRamMb} MB。\n" +
                                "评估：${report.level.label}\n${report.suggestion}\n\n仍要加载吗？"
                    } else "仍要加载吗？"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    loadTarget = null
                    loadReport = null
                    performLoad(model)
                }) { Text("仍然加载") }
            },
            dismissButton = { TextButton(onClick = { loadTarget = null; loadReport = null }) { Text("取消") } }
        )
    }

    deleteTarget?.let { model ->
        ConfirmDialog(
            title = "删除模型文件",
            message = "将从磁盘删除「${model.displayName}」，不可恢复。若模型正在运行，请先卸载。",
            confirmText = "删除",
            onConfirm = {
                scope.launch {
                    if (runtime.status == RuntimeStatus.LOADED && runtime.modelId == model.id) {
                        AppGraph.runtimeModelManager.unload()
                    }
                    withContext(Dispatchers.IO) { AppGraph.modelRepository.remove(model) }
                }
            },
            onDismiss = { deleteTarget = null }
        )
    }

    hashResult?.let { result ->
        AlertDialog(
            onDismissRequest = { hashResult = null },
            title = { Text("哈希校验") },
            text = { Text(result) },
            confirmButton = { TextButton(onClick = { hashResult = null }) { Text("关闭") } }
        )
    }
}
