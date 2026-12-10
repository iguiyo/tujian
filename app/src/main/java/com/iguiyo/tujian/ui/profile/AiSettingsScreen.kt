package com.iguiyo.tujian.ui.profile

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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.ai.ModelSource
import com.iguiyo.tujian.ui.Routes
import com.iguiyo.tujian.ui.components.SectionCard
import com.iguiyo.tujian.ui.components.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSettingsScreen(navController: NavHostController, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var downloadSource by remember { mutableStateOf("modelscope") }
    var contextSize by remember { mutableStateOf("2048") }
    var temperature by remember { mutableStateOf("0.7") }
    var topP by remember { mutableStateOf("0.9") }
    var topK by remember { mutableStateOf("40") }
    var repeatPenalty by remember { mutableStateOf("1.1") }
    var maxTokens by remember { mutableStateOf("512") }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val s = withContext(Dispatchers.IO) { AppGraph.settingsRepository.current() }
        downloadSource = s.modelDownloadSource
        contextSize = s.localContextSize.toString()
        temperature = s.localTemperature.toString()
        topP = s.localTopP.toString()
        topK = s.localTopK.toString()
        repeatPenalty = s.localRepeatPenalty.toString()
        maxTokens = s.localMaxTokens.toString()
        loaded = true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AI 全局设置") },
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
            SectionCard(title = "云端 AI") {
                Text(
                    "接口地址、模型名、密钥与生成参数在「云端 AI 配置」中单独管理。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { navController.navigate(Routes.CLOUD_CONFIG) }) {
                    Text("打开发云端 AI 配置")
                }
            }

            SectionCard(title = "模型下载源") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModelSource.entries.forEach { item ->
                        FilterChip(
                            selected = downloadSource == item.id,
                            onClick = { downloadSource = item.id },
                            label = { Text(item.label) }
                        )
                    }
                }
            }

            SectionCard(title = "本地推理默认参数") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = contextSize,
                        onValueChange = { contextSize = it },
                        label = { Text("上下文窗口") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maxTokens,
                        onValueChange = { maxTokens = it },
                        label = { Text("最大输出") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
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
                        value = topK,
                        onValueChange = { topK = it },
                        label = { Text("top_k") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = repeatPenalty,
                        onValueChange = { repeatPenalty = it },
                        label = { Text("重复惩罚") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    "低配设备建议上下文 1024~2048，避免内存溢出。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            Button(
                enabled = loaded,
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            AppGraph.settingsRepository.update {
                                it.copy(
                                    modelDownloadSource = downloadSource,
                                    localContextSize = (contextSize.toIntOrNull() ?: 2048).coerceIn(512, 8192),
                                    localTemperature = temperature.toFloatOrNull() ?: 0.7f,
                                    localTopP = topP.toFloatOrNull() ?: 0.9f,
                                    localTopK = (topK.toIntOrNull() ?: 40).coerceIn(1, 200),
                                    localRepeatPenalty = repeatPenalty.toFloatOrNull() ?: 1.1f,
                                    localMaxTokens = (maxTokens.toIntOrNull() ?: 512).coerceIn(64, 4096)
                                )
                            }
                        }
                        context.toast("AI 设置已保存")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("保存设置") }
            Spacer(Modifier.height(20.dp))
        }
    }
}
