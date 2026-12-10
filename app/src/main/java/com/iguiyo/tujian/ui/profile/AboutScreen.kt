package com.iguiyo.tujian.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iguiyo.tujian.BuildConfig
import com.iguiyo.tujian.ui.components.InfoRow
import com.iguiyo.tujian.ui.components.SectionCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("关于图鉴") },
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
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("图鉴", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    "本地优先的私人记录与目标追踪工具",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SectionCard(title = "版本信息") {
                InfoRow("应用名称", "图鉴")
                InfoRow("版本", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                InfoRow("包名", BuildConfig.APPLICATION_ID)
            }

            SectionCard(title = "项目说明") {
                Text(
                    "图鉴是一款纯本地优先的安卓应用：图鉴记录、计划打卡、AI 对话与模型清单全部保存在本机私有目录，" +
                            "不会主动上传任何用户数据。联网仅发生在云端 AI 请求与模型文件下载。",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            SectionCard(title = "开源声明") {
                Text(
                    "本应用基于以下开源项目构建：\n" +
                            "· Jetpack Compose / AndroidX\n" +
                            "· Room 持久化库\n" +
                            "· WorkManager 后台任务\n" +
                            "· llama.cpp（本地 GGUF 推理，可选接入）\n\n" +
                            "上述项目遵循各自的开源许可证。",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            SectionCard(title = "隐私") {
                Text(
                    "不存在账号体系，不收集设备标识，不做埋点统计。删除应用即删除全部本地数据（备份文件请提前导出）。",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
