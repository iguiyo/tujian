package com.iguiyo.tujian.ui.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.data.db.entity.AppSettings
import com.iguiyo.tujian.ui.Routes
import com.iguiyo.tujian.ui.theme.themeSpec

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(navController: NavHostController) {
    val settings by AppGraph.settingsRepository.settings
        .collectAsStateWithLifecycle(initialValue = AppSettings())

    Scaffold(
        topBar = { TopAppBar(title = { Text("我的") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Text("图鉴", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "纯本地优先 · 数据只保存在本机",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            SettingGroup(title = "个性化") {
                SettingRow("主题设置", "当前：${themeSpec(settings.themeId).label}") {
                    navController.navigate(Routes.THEME)
                }
                SettingRow("媒体设置", "裁剪比例、视频静音") {
                    navController.navigate(Routes.MEDIA_SETTINGS)
                }
            }

            SettingGroup(title = "AI") {
                SettingRow("AI 全局设置", "云端默认参数、下载源、本地推理参数") {
                    navController.navigate(Routes.AI_SETTINGS)
                }
                SettingRow("本地模型管理", "加载、卸载、校验、删除") {
                    navController.navigate(Routes.MODEL_MANAGE)
                }
            }

            SettingGroup(title = "存储与数据") {
                SettingRow("缓存与清理", "临时缓存、运行内存、高级清理") {
                    navController.navigate(Routes.STORAGE_CLEAN)
                }
                SettingRow("数据备份与恢复", "打包图鉴 / 计划 / AI 记录") {
                    navController.navigate(Routes.BACKUP)
                }
            }

            SettingGroup(title = "其他") {
                SettingRow("关于图鉴", "版本信息与开源声明") {
                    navController.navigate(Routes.ABOUT)
                }
            }

            Spacer(Modifier.size(20.dp))
        }
    }
}

@Composable
private fun SettingGroup(title: String, content: @Composable () -> Unit) {
    Column {
        Text(
            title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
        )
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column {
                content()
            }
        }
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Icon(Icons.Filled.KeyboardArrowRight, contentDescription = null)
    }
    HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp)
}
