package com.iguiyo.tujian.ui.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.ui.components.SectionCard
import com.iguiyo.tujian.ui.components.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudConfigScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var loaded by remember { mutableStateOf(false) }
    var baseUrl by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var temperature by remember { mutableStateOf("0.7") }
    var maxTokens by remember { mutableStateOf("1024") }
    var topP by remember { mutableStateOf("1.0") }
    var systemPrompt by remember { mutableStateOf("") }
    var timeout by remember { mutableStateOf("60") }
    var retries by remember { mutableStateOf("2") }

    LaunchedEffect(Unit) {
        val config = withContext(Dispatchers.IO) { AppGraph.settingsRepository.currentCloud() }
        baseUrl = config.baseUrl
        model = config.model
        apiKey = AppGraph.settingsRepository.apiKeyOf(config)
        temperature = config.temperature.toString()
        maxTokens = config.maxTokens.toString()
        topP = config.topP.toString()
        systemPrompt = config.systemPrompt
        timeout = config.timeoutSeconds.toString()
        retries = config.maxRetries.toString()
        loaded = true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("云端 AI 配置") },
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
            if (!loaded) {
                Text("加载中…", modifier = Modifier.padding(16.dp))
                return@Column
            }
            SectionCard(title = "接口") {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("OpenAI 兼容地址（Base URL）") },
                    placeholder = { Text("https://api.openai.com/v1") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("模型名") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "密钥使用 Android Keystore AES-GCM 加密后保存，数据库中不存明文。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            SectionCard(title = "生成参数") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = temperature,
                        onValueChange = { temperature = it },
                        label = { Text("temperature") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = topP,
                        onValueChange = { topP = it },
                        label = { Text("top_p") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = maxTokens,
                        onValueChange = { maxTokens = it },
                        label = { Text("max_tokens") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = timeout,
                        onValueChange = { timeout = it },
                        label = { Text("超时（秒）") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = retries,
                    onValueChange = { retries = it },
                    label = { Text("失败重试次数") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = systemPrompt,
                    onValueChange = { systemPrompt = it },
                    label = { Text("系统提示词") },
                    placeholder = { Text("例如：你是一个简洁的中文助手") },
                    modifier = Modifier.fillMaxWidth().height(110.dp)
                )
            }

            Button(
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            AppGraph.settingsRepository.updateCloud {
                                it.copy(
                                    baseUrl = baseUrl.trim(),
                                    model = model.trim(),
                                    temperature = temperature.toFloatOrNull() ?: 0.7f,
                                    maxTokens = maxTokens.toIntOrNull() ?: 1024,
                                    topP = topP.toFloatOrNull() ?: 1f,
                                    systemPrompt = systemPrompt,
                                    timeoutSeconds = (timeout.toIntOrNull() ?: 60).coerceIn(5, 300),
                                    maxRetries = (retries.toIntOrNull() ?: 2).coerceIn(0, 5)
                                )
                            }
                            AppGraph.settingsRepository.saveApiKey(apiKey.trim())
                        }
                        context.toast("云端配置已保存")
                        onBack()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("保存配置") }
            Spacer(Modifier.height(30.dp))
        }
    }
}
