package com.iguiyo.tujian.ui.ai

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
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.ai.ChatTurn
import com.iguiyo.tujian.ai.CloudAiClient
import com.iguiyo.tujian.ai.MessagePart
import com.iguiyo.tujian.ai.ModelCapabilities
import com.iguiyo.tujian.data.db.entity.AiSession
import com.iguiyo.tujian.data.model.AiMode
import com.iguiyo.tujian.data.model.MessageRole
import com.iguiyo.tujian.ui.components.ModeBadgeCloud
import com.iguiyo.tujian.ui.components.ModeBadgeLocal
import com.iguiyo.tujian.ui.components.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import androidx.compose.foundation.layout.ExperimentalLayoutApi

/** 消息里的图片标记（持久化格式） */
private val IMG_PATTERN = Regex("""\[IMG:(data:image/[a-zA-Z0-9+.-]+;base64,[A-Za-z0-9+/=]+)\]""")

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
    var streamText by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    val listState = rememberLazyListState()

    // 本地暂存附件：base64 data URL 列表
    val pendingAttachments = remember { mutableStateListOf<String>() }

    LaunchedEffect(sessionId) { session = AppGraph.aiRepository.session(sessionId) }

    // 计算能力（云端按模型名，本地按 mmproj）—— suspend 调用放到 LaunchedEffect 缓存
    var capabilities by remember { mutableStateOf(ModelCapabilities(false, false, false, false, 0)) }
    LaunchedEffect(session?.mode, sessionId) {
        val s = session ?: run {
            capabilities = ModelCapabilities(false, false, false, false, 0)
            return@LaunchedEffect
        }
        capabilities = when (s.mode) {
            AiMode.CLOUD -> {
                val cfg = AppGraph.settingsRepository.currentCloud()
                ModelCapabilities.forCloud(cfg.model)
            }
            AiMode.LOCAL -> {
                val loaded = AppGraph.runtimeModelManager.loadedModel
                if (loaded != null) ModelCapabilities.forLocal(loaded)
                else {
                    val first = AppGraph.modelRepository.modelsSnapshot().firstOrNull()
                    if (first != null) ModelCapabilities.forLocal(first)
                    else ModelCapabilities(false, false, false, false, 0)
                }
            }
        }
    }

    // 本地模式自动加载模型
    LaunchedEffect(session?.mode, sessionId) {
        if (session?.mode == AiMode.LOCAL && !AppGraph.runtimeModelManager.isLoaded) {
            val models = AppGraph.modelRepository.modelsSnapshot()
            val first = models.firstOrNull()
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

    // 图片选择器
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val dataUrl = runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@runCatching null
                // 压缩：超过 1MB 就缩
                val compressed = compressIfNeeded(bytes)
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                val b64 = Base64.encodeToString(compressed, Base64.NO_WRAP)
                "data:$mime;base64,$b64"
            }.getOrNull()
            if (dataUrl != null) pendingAttachments += dataUrl
            else context.toast("图片读取失败")
        }
    }

    fun send() {
        val text = input.trim()
        if (text.isEmpty() && pendingAttachments.isEmpty() || streaming) return
        val currentSession = session ?: return
        input = ""

        // 把附件拼成消息内容和 ChatTurn.parts
        val imgMarkers = pendingAttachments.joinToString(" ") { "[IMG:$it]" }
        val storedContent = if (text.isNotBlank()) "$text\n$imgMarkers".trim() else imgMarkers

        // 构建 parts
        val parts = mutableListOf<MessagePart>()
        if (text.isNotBlank()) parts += MessagePart.Text(text)
        pendingAttachments.forEach { parts += MessagePart.VisionImage(it) }
        pendingAttachments.clear()

        job = scope.launch {
            streaming = true
            streamText = ""
            try {
                AppGraph.aiRepository.addMessage(sessionId, MessageRole.USER, storedContent)
                if (currentSession.title == "新对话" || currentSession.title == "云端对话" || currentSession.title == "本地对话") {
                    AppGraph.aiRepository.renameSession(currentSession, text.ifBlank { "图片分析" }.take(16))
                }
                val history = AppGraph.aiRepository.history(sessionId)
                val turns = history
                    .filter { it.role != MessageRole.ERROR }
                    .map { m ->
                        val role = if (m.role == MessageRole.USER) "user" else "assistant"
                        val imgs = IMG_PATTERN.findAll(m.content).map { it.groupValues[1] }.toList()
                        val cleanText = IMG_PATTERN.replace(m.content, "").trim()
                        val partsList = mutableListOf<MessagePart>()
                        if (cleanText.isNotBlank()) partsList += MessagePart.Text(cleanText)
                        imgs.forEach { partsList += MessagePart.VisionImage(it) }
                        ChatTurn(role = role, content = cleanText, parts = partsList)
                    }
                val flow = if (currentSession.mode == AiMode.CLOUD) {
                    val config = AppGraph.settingsRepository.currentCloud()
                    val key = AppGraph.settingsRepository.apiKeyOf(config)
                    CloudAiClient.streamChat(config, key, turns)
                } else {
                    // 本地模型：图片信息用文本描述降级（"用户发了 N 张图片"）
                    val localTurns = turns.map { t ->
                        if (t.hasImages) {
                            val imgText = "（用户发送了 ${t.parts.filterIsInstance<MessagePart.VisionImage>().size} 张图片）"
                            ChatTurn(role = t.role, content = (t.pureText + " " + imgText).trim())
                        } else t
                    }
                    val settings = AppGraph.settingsRepository.current()
                    AppGraph.runtimeModelManager.generate(localTurns, settings)
                }
                flow.collect { delta -> streamText += delta }
                if (streamText.isNotBlank()) {
                    AppGraph.aiRepository.addMessage(sessionId, MessageRole.ASSISTANT, streamText)
                }
            } catch (e: CancellationException) {
                if (streamText.isNotBlank()) {
                    AppGraph.aiRepository.addMessage(sessionId, MessageRole.ASSISTANT, streamText)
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
                streamText = ""
                session = AppGraph.aiRepository.session(sessionId)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(session?.title ?: "对话")
                        Spacer(Modifier.size(8.dp))
                        if (session?.mode == AiMode.LOCAL) ModeBadgeLocal() else ModeBadgeCloud()
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    // 能力标签
                    if (capabilities.supportsVision) {
                        Text(
                            "Vision",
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
                            pendingAttachments.forEachIndexed { idx, dataUrl ->
                                Box {
                                    val bmp = remember(dataUrl) { decodeDataUrl(dataUrl) }
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = null,
                                            modifier = Modifier.size(56.dp).aspectRatio(1f),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                    IconButton(
                                        onClick = { pendingAttachments.removeAt(idx) },
                                        modifier = Modifier.size(20.dp).align(Alignment.TopEnd)
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        // 加号：只有云端 vision 或本地 mmproj 存在时才显示
                        if (capabilities.canAttachAnything) {
                            IconButton(
                                onClick = { imagePicker.launch("image/*") },
                                enabled = !streaming
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "添加图片")
                            }
                        }
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            modifier = Modifier.weight(1f),
                            placeholder = {
                                val hint = if (capabilities.supportsVision) "输入消息…（可加图片）"
                                else if (session?.mode == AiMode.LOCAL) "本地模型不支持图片输入"
                                else "输入消息…"
                                Text(hint)
                            },
                            maxLines = 4,
                            enabled = !streaming
                        )
                        Spacer(Modifier.size(8.dp))
                        if (streaming) {
                            TextButton(onClick = {
                                job?.cancel()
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
                        if (session?.mode == AiMode.LOCAL) "本地离线模型对话" else "云端 AI 对话",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        when {
                            capabilities.supportsVision -> "支持图片输入"
                            session?.mode == AiMode.LOCAL -> "纯文本对话"
                            else -> "所有对话记录仅保存在本机"
                        },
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
                    MessageBubble(message.role, message.content)
                }
                if (streamText.isNotEmpty()) {
                    item(key = "streaming") {
                        MessageBubble(MessageRole.ASSISTANT, streamText, streaming = true)
                    }
                }
            }
        }
    }
}

/** 压缩图片到 1MB 内（jpeg 质量递减） */
private suspend fun compressIfNeeded(bytes: ByteArray): ByteArray = withContext(Dispatchers.Default) {
    if (bytes.size <= 1024 * 1024) return@withContext bytes
    val out = ByteArrayOutputStream()
    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext bytes
    var quality = 85
    while (quality >= 30) {
        out.reset()
        bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, out)
        if (out.size() <= 1024 * 1024) break
        quality -= 15
    }
    out.toByteArray()
}

private fun decodeDataUrl(dataUrl: String): android.graphics.Bitmap? {
    val base64 = dataUrl.substringAfter("base64,")
    val bytes = Base64.decode(base64, Base64.NO_WRAP)
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageBubble(role: MessageRole, content: String, streaming: Boolean = false) {
    val isUser = role == MessageRole.USER
    val container = when (role) {
        MessageRole.USER -> MaterialTheme.colorScheme.primary
        MessageRole.ASSISTANT -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
        MessageRole.ERROR -> Color(0xFFFFE5E5)
    }
    val contentColor = when (role) {
        MessageRole.USER -> MaterialTheme.colorScheme.onPrimary
        MessageRole.ASSISTANT -> MaterialTheme.colorScheme.onSurface
        MessageRole.ERROR -> Color(0xFFB3261E)
    }
    // 解析出图片标记
    val images = IMG_PATTERN.findAll(content).map { it.groupValues[1] }.toList()
    val cleanText = IMG_PATTERN.replace(content, "").trim()

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = container,
            shape = RoundedCornerShape(20.dp),
            shadowElevation = if (isUser) 2.dp else 0.dp,
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                // 图片行
                if (images.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(bottom = if (cleanText.isNotBlank()) 6.dp else 0.dp)
                    ) {
                        images.forEach { dataUrl ->
                            val bmp = remember(dataUrl) { decodeDataUrl(dataUrl) }
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = null,
                                    modifier = Modifier.size(80.dp).aspectRatio(1f),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }
                    }
                }
                // 文本
                if (cleanText.isNotBlank() || (streaming && content.isBlank())) {
                    Text(
                        text = if (role == MessageRole.ERROR) "⚠️ $content" else cleanText,
                        color = contentColor,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (streaming && cleanText.isEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    StreamingDots(color = contentColor)
                }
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
