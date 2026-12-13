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
                    "本地优先的私人记录、目标追踪与 AI 助手",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SectionCard(title = "版本信息") {
                InfoRow("应用名称", "图鉴")
                InfoRow("版本", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                InfoRow("包名", BuildConfig.APPLICATION_ID)
            }

            SectionCard(title = "这是什么？") {
                Text(
                    "图鉴是一款纯本地优先的安卓应用。图鉴记录、今日计划（健身、饮食、开发、自媒体、咨询、游戏、通用七个板块）" +
                            "以及 AI 对话与模型清单全部保存在本机私有目录，不会主动上传任何用户数据。" +
                            "联网仅发生在手动触发本地模型文件下载时。",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            SectionCard(title = "本地 AI") {
                Text(
                    "支持通过 llama.cpp 在本机加载 GGUF 格式模型，进行文本对话、思考模型、代码辅助与视觉问答。" +
                            "模型文件需自行下载，断点续传、后台 Worker、多下载源（魔搭 / HuggingFace / HF Mirror）可选。" +
                            "所有推理都在本地完成，不会把聊天内容发到云端。",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            SectionCard(title = "隐私说明") {
                Text(
                    "不存在账号体系，不收集设备标识，不做埋点统计。媒体、备份、模型文件均存储在应用专属目录，" +
                            "卸载应用即删除全部本地数据（导出/备份文件请提前另存）。",
                    style = MaterialTheme.typography.bodySmall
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

            SectionCard(title = "使用提示") {
                Text(
                    "· 若模型下载失败，可在下载页切换「魔搭 / HF Mirror」等数据源，或用「从仓库获取文件列表」核对文件名。\n" +
                            "· 图鉴记录与打卡支持配图/视频，媒体导入失败时会在界面给出具体原因，常见原因是系统相册权限未授权或所选文件过大。\n" +
                            "· 首次使用本地模型建议在设置中开启「允许后台运行」，避免大模型加载后被系统回收。",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
