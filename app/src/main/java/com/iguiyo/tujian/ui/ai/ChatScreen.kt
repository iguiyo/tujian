package com.iguiyo.tujian.ui.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.ai.ChatTurn
import com.iguiyo.tujian.ai.MessagePart
import com.iguiyo.tujian.ai.ModelCapabilities
import com.iguiyo.tujian.ai.RuntimeStatus
import com.iguiyo.tujian.data.db.entity.AiSession
import com.iguiyo.tujian.data.model.AiMode
import com.iguiyo.tujian.data.model.MessageRole
import com.iguiyo.tujian.ui.components.ModeBadgeLocal
import com.iguiyo.tujian.ui.components.toast
import com.iguiyo.tujian.util.GenStats
import com.iguiyo.tujian.util.ImageUtils
import com.iguiyo.tujian.util.RuntimeStats
import com.iguiyo.tujian.util.SystemStats
import com.iguiyo.tujian.util.ThinkSplitter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import androidx.compose.foundation.layout.ExperimentalLayoutApi

/** 消息里的图片标记（持久化格式） */
private val IMG_PATTERN = Regex("""\[IMG:(data:image/[a-zA-Z0-9+.-]+;base64,[A-Za-z0-9+/=]+)\]""")

/** 思考过程标记 */
private val THINK_PATTERN = Regex("""\[THINK:([\s\S]*?)\]""")
/** 生成统计标记 */
private val STATS_PATTERN = Regex("""\[STATS:([\s\S]*?)\]""")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    navController: NavHostController,
    sessionId: Long,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages by AppGraph.aiRepository.messages(sessionId).collectAsStateWithLifecycle(emptyList())
    var session by remember { mutableStateOf<AiSession?>(null) }
    var input by remember { mutableStateOf("") }
    var streaming by remember { mutableStateOf(false) }
    var thinking by remember { mutableStateOf(false) }
    var thinkingEnabled by remember { mutableStateOf(true) }
    var streamText by remember { mutableStateOf("") }
    var streamingStats by remember { mutableStateOf<GenStats?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var stopRequested by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    var addMenuOpen by remember { mutableStateOf(false) }

    // 已自动回答过的用户消息 id，避免重复触发 / 失败后死循环
    var autoHandledId by remember { mutableStateOf<Long?>(null) }
    val runtimeState by AppGraph.runtimeModelManager.state.collectAsStateWithLifecycle()

    // 系统状态（内存/温度），每 2s 刷新
    var sysStats by remember { mutableStateOf<SystemStats?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            sysStats = withContext(Dispatchers.IO) { RuntimeStats.snapshot(context) }
            delay(2000)
        }
    }

    // 本地暂存附件：base64 data URL 列表
    val pendingAttachments = remember { mutableStateListOf<String>() }
    // 全屏图片预览
    var previewImage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(sessionId) { session = AppGraph.aiRepository.session(sessionId) }

    // 本地模型能力（有 mmproj 才标记为多模态）
    var capabilities by remember { mutableStateOf(ModelCapabilities(false, false, false, false, 0)) }
    LaunchedEffect(session?.mode, sessionId) {
        val s = session ?: run {
            capabilities = ModelCapabilities(false, false, false, false, 0)
            return@LaunchedEffect
        }
        val loaded = AppGraph.runtimeModelManager.loadedModel
        val model = loaded ?: AppGraph.modelRepository.modelsSnapshot()
            .firstOrNull { it.displayName == s.modelName }
            ?: AppGraph.modelRepository.modelsSnapshot().firstOrNull()
        capabilities = if (model != null) {
            ModelCapabilities.forLocal(model)
        } else {
            ModelCapabilities(false, false, false, false, 0)
        }
    }

    // 本地模式自动加载模型（优先加载该会话记录的模型）。
    // key 带上运行状态：退到后台会被 releaseForBackground 释放，回前台需要重新加载。
    LaunchedEffect(session?.mode, sessionId, runtimeState.status) {
        if (runtimeState.status == RuntimeStatus.IDLE &&
            session?.mode == AiMode.LOCAL &&
            runtimeState.error == null &&
            !AppGraph.runtimeModelManager.isLoaded
        ) {
            val models = AppGraph.modelRepository.modelsSnapshot()
            val first = models.firstOrNull { it.displayName == session?.modelName }
                ?: models.firstOrNull()
            if (first != null) {
                val s = AppGraph.settingsRepository.current()
                AppGraph.runtimeModelManager.load(first.id, first.filePath, first.displayName, s)
            }
        }
    }

    LaunchedEffect(messages.size, streamText) {
        val count = messages.size + if (streamText.isNotEmpty()) 1 else 0
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    // 附件选择器：拍照/相册
    fun attachUri(uri: android.net.Uri?) {
        if (uri == null) return
        scope.launch {
            val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull() ?: "image/jpeg"
            // 目前只有视觉模型消费图片；其它类型既读不出内容，base64 还会污染对话上下文
            if (!mime.startsWith("image/")) {
                context.toast("暂只支持图片附件")
                return@launch
            }
            // 采样解码 + 压缩全部放到 IO 线程：之前是「整文件读入再判断 1MB」，
            // 手机相册里 8MB 以上的原图会被截断成坏文件，缩略图自然一片空白。
            val dataUrl = withContext(Dispatchers.IO) { buildImageDataUrl(context, uri) }
            if (dataUrl != null) pendingAttachments += dataUrl
            else context.toast("图片读取失败，请换一张试试")
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { attachUri(it) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { attachUri(it) }

    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { attachUri(it) }

    fun send() {
        val text = input.trim()
        if ((text.isEmpty() && pendingAttachments.isEmpty()) || streaming) return
        val currentSession = session ?: return
        input = ""

        val imgMarkers = pendingAttachments.joinToString(" ") { "[IMG:$it]" }
        val storedContent = if (text.isNotBlank()) "$text\n$imgMarkers".trim() else imgMarkers

        pendingAttachments.clear()

        scope.launch {
            AppGraph.aiRepository.addMessage(sessionId, MessageRole.USER, storedContent)
            if (currentSession.title == "新对话" || currentSession.title == "本地对话") {
                AppGraph.aiRepository.renameSession(currentSession, text.ifBlank { "图片分析" }.take(16))
            }
            // 写入用户消息后，由下方“最后一条是用户消息则自动回答”的副作用统一触发生成，
            // 保证手动发送和「让 AI 分析」走同一条生成链路。
        }
    }

    /**
     * 基于数据库中已有的最新消息历史发起一次生成本地回答。
     * 手动发送、以及「让 AI 分析」预写消息后进入对话，都复用这条链路。
     */
    fun runGeneration() {
        if (streaming) return
        if (session == null) return
        job = scope.launch {
            streaming = true
            thinking = true
            stopRequested = false
            streamText = ""
            val genStart = System.currentTimeMillis()
            var totalChars = 0
            streamingStats = null
            try {
                val history = AppGraph.aiRepository.history(sessionId)
                val turns = history
                    .filter { it.role != MessageRole.ERROR }
                    .map { m ->
                        val role = if (m.role == MessageRole.USER) "user" else "assistant"
                        val imgs = IMG_PATTERN.findAll(m.content).map { it.groupValues[1] }.toList()
                        // 去掉图片、思考过程、耗时统计等内部标记，避免污染模型上下文
                        var cleanText = IMG_PATTERN.replace(m.content, "")
                        cleanText = ThinkSplitter.split(cleanText).second
                        cleanText = THINK_PATTERN.replace(cleanText, "")
                        cleanText = STATS_PATTERN.replace(cleanText, "").trim()
                        val partsList = mutableListOf<MessagePart>()
                        if (cleanText.isNotBlank()) partsList += MessagePart.Text(cleanText)
                        imgs.forEach { partsList += MessagePart.VisionImage(it) }
                        ChatTurn(role = role, content = cleanText, parts = partsList)
                    }
                // 图片是否真正送进模型由 LocalModelManager 判断：
                // 视觉模型（mmproj 已加载）会把最新一轮的图片交给 native，
                // 纯文本模型则自动退化为「（用户发送了 N 张图片）」文字说明。
                val settings = AppGraph.settingsRepository.current()
                val flow = AppGraph.runtimeModelManager.generate(
                    turns = turns,
                    settings = settings,
                    enableThinking = thinkingEnabled
                )
                flow.collect { delta ->
                    if (thinking) thinking = false
                    streamText += delta
                    totalChars += delta.length
                    // 实时更新统计
                    val elapsed = System.currentTimeMillis() - genStart
                    streamingStats = GenStats(
                        outputChars = streamText.length,
                        elapsedMs = elapsed
                    )
                }
                // 生成完成：切分思考过程
                val finalElapsed = System.currentTimeMillis() - genStart
                val (think, answer) = ThinkSplitter.split(streamText)
                val stats = GenStats(
                    promptChars = history.sumOf { it.content.length },
                    outputChars = answer.length,
                    elapsedMs = finalElapsed,
                    thinkingMs = 0L
                )
                // 存库时用标记包裹
                val storedAnswer = buildString {
                    if (think.isNotBlank()) append("<think>", think, "</think>")
                    append(answer)
                    append("[STATS:", stats.formatForContent(), "]")
                }
                if (streamText.isNotBlank()) {
                    AppGraph.aiRepository.addMessage(sessionId, MessageRole.ASSISTANT, storedAnswer)
                }
            } catch (e: CancellationException) {
                val finalElapsed = System.currentTimeMillis() - genStart
                val (think, answer) = ThinkSplitter.split(streamText)
                val stats = GenStats(
                    outputChars = answer.length,
                    elapsedMs = finalElapsed
                )
                val storedAnswer = buildString {
                    if (think.isNotBlank()) append("<think>", think, "</think>")
                    append(answer)
                    append("[STATS:", stats.formatForContent(), "]")
                }
                if (stopRequested && streamText.isNotBlank()) {
                    // 只有用户主动点「停止」才保留半截回答；退出页面导致的取消直接丢弃，
                    // 这样重进对话会重新完整生成，而不是看到一段被截断的答复
                    withContext(NonCancellable) {
                        AppGraph.aiRepository.addMessage(sessionId, MessageRole.ASSISTANT, storedAnswer)
                    }
                }
                throw e
            } catch (e: Exception) {
                AppGraph.aiRepository.addMessage(
                    sessionId,
                    MessageRole.ERROR,
                    e.message ?: "请求失败，请检查网络或配置"
                )
            } finally {
                streaming = false
                thinking = false
                streamText = ""
                streamingStats = null
                withContext(NonCancellable) {
                    session = AppGraph.aiRepository.session(sessionId)
                }
            }
        }
    }

    // 「让 AI 分析」等入口会预先写入一条用户消息；进入对话后若最后一条是用户消息且
    // 尚无回答，则自动发起一次生成，避免“消息已发出但模型一直不回答”。
    LaunchedEffect(messages, streaming, session?.id, runtimeState.status) {
        val last = messages.lastOrNull()
        if (last != null &&
            last.role == MessageRole.USER &&
            !streaming &&
            // session 是异步查出来的：没就绪时不能先消费掉 autoHandledId，
            // 否则「让 AI 分析」写入的消息会永远等不到回答
            session != null &&
            autoHandledId != last.id &&
            AppGraph.runtimeModelManager.isLoaded
        ) {
            autoHandledId = last.id
            runGeneration()
        }
    }
    // 切换会话时重置自动回答标记，允许新会话首条用户消息再次触发
    LaunchedEffect(sessionId) { autoHandledId = null }

    // 离开对话页时中断生成。原生推理是阻塞调用，仅取消协程不会停止它，
    // 它会一直占着推理锁跑完（视觉模型要编码图片，可能几十秒），
    // 重新进入对话时新请求只能排队等待，于是表现为「卡死」。
    DisposableEffect(Unit) {
        onDispose {
            job?.cancel()
            AppGraph.runtimeModelManager.cancelGeneration()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(session?.title ?: "对话")
                            Spacer(Modifier.size(8.dp))
                            ModeBadgeLocal()
                        }
                        // 系统状态条
                        sysStats?.let { s ->
                            val loadingColor = if (s.memPct > 85) Color(0xFFB3261E)
                                else if (s.memPct > 70) Color(0xFFF57C00)
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            Text(
                                "💾 ${s.usedMemMB}MB/${s.totalMemMB}MB · 🌡️ ${s.temperatureC?.let { "%.0f°C".format(it) } ?: "--"} · 本地·${s.cpuCores}核",
                                style = MaterialTheme.typography.labelSmall,
                                color = loadingColor
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (capabilities.supportsVision) {
                        Text(
                            "Vision",
                            modifier = Modifier.padding(end = 8.dp),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    if (streamingStats != null) {
                        Text(
                            streamingStats!!.format(),
                            modifier = Modifier.padding(end = 12.dp),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth().imePadding()
                ) {
                    // 待发送附件缩略图行
                    if (pendingAttachments.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            pendingAttachments.forEach { dataUrl ->
                                Box {
                                    DataUrlImage(
                                        dataUrl = dataUrl,
                                        modifier = Modifier.size(56.dp),
                                        onClick = { previewImage = dataUrl }
                                    )
                                    IconButton(
                                        onClick = { pendingAttachments.remove(dataUrl) },
                                        modifier = Modifier.size(20.dp).align(Alignment.TopEnd)
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                    if (capabilities.supportsThinking) {
                        FilterChip(
                            selected = thinkingEnabled,
                            onClick = { thinkingEnabled = !thinkingEnabled },
                            enabled = !streaming,
                            label = { Text(if (thinkingEnabled) "思考模式" else "直接回答") },
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        // 加号：支持图片/文件附件
                        Box {
                            IconButton(
                                onClick = { addMenuOpen = true },
                                enabled = !streaming
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "添加")
                            }
                            DropdownMenu(
                                expanded = addMenuOpen,
                                onDismissRequest = { addMenuOpen = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("📷 拍照") },
                                    onClick = {
                                        addMenuOpen = false
                                        cameraLauncher.launch("image/*")
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("🖼️ 从相册选") },
                                    onClick = {
                                        addMenuOpen = false
                                        galleryLauncher.launch("image/*")
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("📄 选文件") },
                                    onClick = {
                                        addMenuOpen = false
                                        fileLauncher.launch("*/*")
                                    }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            modifier = Modifier.weight(1f),
                            maxLines = 4,
                            enabled = !streaming
                        )
                        Spacer(Modifier.size(8.dp))
                        if (streaming) {
                            TextButton(onClick = {
                                // 必须同时通知 native：只取消协程的话推理还在跑并占着锁，
                                // 之后的请求会一直排队，看起来像卡死
                                stopRequested = true
                                job?.cancel()
                                AppGraph.runtimeModelManager.cancelGeneration()
                                streaming = false
                            }) { Text("停止") }
                        } else {
                            IconButton(onClick = { send() }) {
                                Icon(Icons.Filled.Send, contentDescription = "发送")
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (messages.isEmpty() && streamText.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "本地离线模型对话",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        if (capabilities.supportsVision) "支持图片 + 文字输入" else "纯文本对话（离线，仅保存在本机）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages, key = { it.id }) { message ->
                    MessageBubble(
                        role = message.role,
                        content = message.content,
                        streaming = false,
                        onImageClick = { previewImage = it }
                    )
                }
                if (thinking) {
                    item(key = "thinking") {
                        ThinkingBubble()
                    }
                } else if (streamText.isNotEmpty()) {
                    item(key = "streaming") {
                        MessageBubble(
                            role = MessageRole.ASSISTANT,
                            content = streamText,
                            streaming = true,
                            onImageClick = { previewImage = it }
                        )
                    }
                }
            }
        }
    }

    previewImage?.let { dataUrl ->
        ImagePreviewDialog(dataUrl = dataUrl, onDismiss = { previewImage = null })
    }
}

/**
 * 把相册图片转成 base64 data URL：
 * 先按 1280px 采样解码（避免大图 OOM），再压到 700KB 内，
 * 这样相册里的原始大图也不会因为截断而变成坏图。
 */
private fun buildImageDataUrl(context: android.content.Context, uri: android.net.Uri): String? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > 2560 || bounds.outHeight / sample > 2560) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null

        // 相册竖拍照片带 EXIF 方向，重编码成 JPEG 前先摆正，否则预览和送模型都会侧倒
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                android.media.ExifInterface(stream).getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL
                )
            } ?: android.media.ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(android.media.ExifInterface.ORIENTATION_NORMAL)
        val upright = ImageUtils.applyExifOrientation(decoded, orientation)

        val maxDim = 1280
        val scale = maxDim.toFloat() / maxOf(upright.width, upright.height)
        val bitmap = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                upright,
                (upright.width * scale).toInt().coerceAtLeast(1),
                (upright.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            upright
        }

        val out = ByteArrayOutputStream()
        var quality = 88
        while (true) {
            out.reset()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (out.size() <= 700 * 1024 || quality <= 40) break
            quality -= 12
        }
        "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }.getOrNull()
}

/** 采样解码 data URL（缩略图/预览用），避免主线程解码整张原图 */
private fun decodeDataUrl(dataUrl: String, reqPx: Int = 320): Bitmap? {
    return runCatching {
        val base64 = dataUrl.substringAfter("base64,")
        val bytes = Base64.decode(base64, Base64.NO_WRAP)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > reqPx * 2 || bounds.outHeight / sample > reqPx * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }.getOrNull()
}

/** 消息/待发送附件里的图片缩略图，点击可全屏预览 */
@Composable
private fun DataUrlImage(dataUrl: String, modifier: Modifier, onClick: (() -> Unit)? = null) {
    val bmp by produceState<Bitmap?>(null, dataUrl) {
        value = withContext(Dispatchers.IO) { decodeDataUrl(dataUrl, 320) }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(
                if (onClick != null) Modifier.clickable { onClick() } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        val current = bmp
        if (current != null) {
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Text("…", style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** 全屏图片预览 */
@Composable
private fun ImagePreviewDialog(dataUrl: String, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable { onDismiss() }
        ) {
            val bmp by produceState<Bitmap?>(null, dataUrl) {
                value = withContext(Dispatchers.IO) { decodeDataUrl(dataUrl, 1600) }
            }
            bmp?.let { current ->
                Image(
                    bitmap = current.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            }
        }
    }
}

/** 把 GenStats 序列化为可嵌入 content 的短格式 */
private fun GenStats.formatForContent(): String =
    "${this.outputChars}|${this.elapsedMs}|${this.speedPerSec.toLong()}"

/** 从 content 解析 GenStats */
private fun parseGenStats(content: String): GenStats? {
    val m = STATS_PATTERN.find(content) ?: return null
    val parts = m.groupValues[1].split("|")
    return runCatching {
        GenStats(
            outputChars = parts.getOrNull(0)?.toIntOrNull() ?: 0,
            elapsedMs = parts.getOrNull(1)?.toLongOrNull() ?: 0L,
        )
    }.getOrNull()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageBubble(
    role: MessageRole,
    content: String,
    streaming: Boolean = false,
    onImageClick: (String) -> Unit = {}
) {
    val isUser = role == MessageRole.USER
    val container = when (role) {
        MessageRole.USER -> MaterialTheme.colorScheme.primary
        MessageRole.ASSISTANT -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
        MessageRole.ERROR -> MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = when (role) {
        MessageRole.USER -> MaterialTheme.colorScheme.onPrimary
        MessageRole.ASSISTANT -> MaterialTheme.colorScheme.onSurface
        MessageRole.ERROR -> MaterialTheme.colorScheme.onErrorContainer
    }

    // 先从 content 里剥离标记
    val splitContent = ThinkSplitter.split(content)
    val think = splitContent.first.ifBlank {
        THINK_PATTERN.find(content)?.groupValues?.get(1)?.trim().orEmpty()
    }
    val stats = parseGenStats(content)

    // 清除标记后的干净内容；原始 think 块只显示在折叠区，不在正文重复出现
    var cleanContent = if (splitContent.first.isNotBlank()) splitContent.second else content
    cleanContent = THINK_PATTERN.replace(cleanContent, "")
    cleanContent = STATS_PATTERN.replace(cleanContent, "").trim()

    // 解析图片
    val images = IMG_PATTERN.findAll(cleanContent).map { it.groupValues[1] }.toList()
    val cleanText = IMG_PATTERN.replace(cleanContent, "").trim()

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = container,
            shape = RoundedCornerShape(20.dp),
            shadowElevation = if (isUser) 2.dp else 0.dp,
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                // 思考过程折叠区（仅 assistant）
                if (!isUser && think.isNotBlank()) {
                    ThinkBlock(
                        think = think,
                        streaming = streaming && ThinkSplitter.hasThink(content) && splitContent.second.isBlank()
                    )
                    Spacer(Modifier.height(6.dp))
                }

                // 图片行
                if (images.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(bottom = if (cleanText.isNotBlank()) 6.dp else 0.dp)
                    ) {
                        images.forEach { dataUrl ->
                            DataUrlImage(
                                dataUrl = dataUrl,
                                modifier = Modifier.size(80.dp),
                                onClick = { onImageClick(dataUrl) }
                            )
                        }
                    }
                }
                // 文本
                if (cleanText.isNotBlank() || (streaming && cleanContent.isBlank() && think.isBlank())) {
                    Text(
                        text = if (role == MessageRole.ERROR) "⚠️ $content" else cleanText,
                        color = contentColor,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (streaming && cleanText.isEmpty() && think.isBlank()) {
                    Spacer(Modifier.height(4.dp))
                    StreamingDots(color = contentColor)
                }

                // 生成统计
                if (!isUser && stats != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stats.format(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

/** 可折叠的思考过程区块 */
@Composable
private fun ThinkBlock(think: String, streaming: Boolean) {
    var expanded by remember { mutableStateOf(streaming) }
    val icon = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.size(4.dp))
                Text(
                    if (streaming) "🤔 思考中…" else "🤔 思考过程",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (streaming) {
                    Spacer(Modifier.size(4.dp))
                    StreamingDots(color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (expanded) {
                Text(
                    think,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp)
                        .padding(bottom = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ThinkingBubble() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🤔", fontSize = MaterialTheme.typography.bodyMedium.fontSize)
                Spacer(Modifier.size(6.dp))
                Text(
                    "模型正在思考…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.size(6.dp))
                StreamingDots(color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun StreamingDots(color: Color) {
    val infiniteTransition = rememberInfiniteTransition(label = "streaming")
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(0, 150, 300).forEach { delayMs ->
            val alpha by infiniteTransition.animateFloat(
                initialValue = 0.2f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 600, easing = LinearEasing, delayMillis = delayMs),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dot_$delayMs"
            )
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(color.copy(alpha = alpha), CircleShape)
            )
        }
    }
}
