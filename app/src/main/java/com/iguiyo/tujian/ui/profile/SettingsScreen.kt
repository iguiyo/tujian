package com.iguiyo.tujian.ui.profile

import com.iguiyo.tujian.BuildConfig
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.ui.Routes
import com.iguiyo.tujian.util.FileUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(navController: NavHostController) {
    val ctx = LocalContext.current
    val settings by AppGraph.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = com.iguiyo.tujian.data.db.entity.AppSettings())
    val storageInfo = runCatching {
        val dirs = listOfNotNull(
            ctx.filesDir,
            ctx.cacheDir,
            ctx.getExternalFilesDir(null)
        )
        dirs.filter { it.exists() }.sumOf { dir -> dir.walkTopDown().filter { f -> f.isFile }.sumOf { f -> f.length() } } / (1024 * 1024)
    }.getOrDefault(0L)

    Scaffold(
        topBar = { TopAppBar(title = { Text("设置") }) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // ===== 数据管理 =====
            item {
                Card(shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant)) {
                    Column {
                        Text(
                            "数据管理",
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        SettingsRow(
                            icon = "💾",
                            title = "备份数据",
                            subtitle = "导出全部图鉴 + self 数据 + AI 对话",
                            onClick = { navController.navigate(Routes.BACKUP) }
                        )
                        SettingsRow(
                            icon = "📤",
                            title = "导入备份",
                            subtitle = "从 zip 文件恢复数据",
                            onClick = { navController.navigate(Routes.BACKUP) }
                        )
                    }
                }
            }

            // ===== 存储 =====
            item {
                Card(shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant)) {
                    Column {
                        Text(
                            "存储",
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        SettingsRow(
                            icon = "🧹",
                            title = "缓存清理",
                            subtitle = "App 占用约 $storageInfo MB",
                            onClick = { navController.navigate(Routes.STORAGE_CLEAN) }
                        )
                        SettingsRow(
                            icon = "📁",
                            title = "导出文件管理",
                            subtitle = "Word/PDF 导出位置",
                            onClick = { navController.navigate(Routes.EXPORT_FILES) }
                        )
                    }
                }
            }

            // ===== AI 设置 =====
            item {
                Card(shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant)) {
                    Column {
                        Text(
                            "AI 设置",
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        SettingsRow(
                            icon = "🤖",
                            title = "AI 参数配置",
                            subtitle = "温度/最大 token/top_p",
                            onClick = { navController.navigate(Routes.AI_SETTINGS) }
                        )
                        SettingsRow(
                            icon = "🎨",
                            title = "图片/视频设置",
                            subtitle = "默认裁剪比例/静音",
                            onClick = { navController.navigate(Routes.MEDIA_SETTINGS) }
                        )
                    }
                }
            }

            // ===== 外观 =====
            item {
                Card(shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant)) {
                    Column {
                        Text(
                            "外观",
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        SettingsRow(
                            icon = "🎨",
                            title = "主题",
                            subtitle = settings.themeId,
                            onClick = { navController.navigate(Routes.THEME) }
                        )
                    }
                }
            }

            // ===== 关于 =====
            item {
                Card(shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant)) {
                    Column {
                        SettingsRow(
                            icon = "ℹ️",
                            title = "关于 图鉴",
                            subtitle = "v${BuildConfig.VERSION_NAME}(${BuildConfig.VERSION_CODE}) · 个人数据记录",
                            onClick = { navController.navigate(Routes.ABOUT) }
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(40.dp)) }
        }
    }
}

@Composable
private fun SettingsRow(icon: String, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(icon, style = androidx.compose.material3.MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(subtitle, style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        )
    }
}
