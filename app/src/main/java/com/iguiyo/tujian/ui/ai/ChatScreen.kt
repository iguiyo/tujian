package com.iguiyo.tujian.ui.ai

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.ArrowBack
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.ai.ChatTurn
import com.iguiyo.tujian.ai.CloudAiClient
import com.iguiyo.tujian.data.db.entity.AiMessage
import com.iguiyo.tujian.data.db.entity.AiSession
import com.iguiyo.tujian.data.model.AiMode
import com.iguiyo.tujian.data.model.MessageRole
import com.iguiyo.tujian.ui.components.ModeBadgeCloud
import com.iguiyo.tujian.ui.components.ModeBadgeLocal
import com.iguiyo.tujian.ui.components.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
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

    LaunchedEffect(sessionId) { session = AppGraph.aiRepository.session(sessionId) }

    LaunchedEffect(messages.size, streamText) {
        val count = messages.size + if (streamText.isNotEmpty()) 1 else 0
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || streaming) return
        val currentSession = session ?: return
        input = ""
        job = scope.launch {
            streaming = true
            streamText = ""
            try {
                AppGraph.aiRepository.addMessage(sessionId, MessageRole.USER, text)
                if (currentSession.title == "新对话" || currentSession.title == "云端对话" || currentSession.title == "本地对话") {
                    AppGraph.aiRepository.renameSession(currentSession, text.take(16))
                }
                val history = AppGraph.aiRepository.history(sessionId)
                val turns = history
                    .filter { it.role != MessageRole.ERROR }
                    .map {
                        ChatTurn(
                            role = if (it.role == MessageRole.USER) "user" else "assistant",
                            content = it.content
                        )
                    }
                val flow = if (currentSession.mode == AiMode.CLOUD) {
                    val config = AppGraph.settingsRepository.currentCloud()
                    val key = AppGraph.settingsRepository.apiKeyOf(config)
                    CloudAiClient.streamChat(config, key, turns)
                } else {
                    val settings = AppGraph.settingsRepository.current()
                    AppGraph.runtimeModelManager.generate(turns, settings)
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
                        Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .padding(8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("输入消息…") },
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
                        "所有对话记录仅保存在本机",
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
                Text(
                    text = if (role == MessageRole.ERROR) "⚠️ $content" else content,
                    color = contentColor,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (streaming && content.isEmpty()) {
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
