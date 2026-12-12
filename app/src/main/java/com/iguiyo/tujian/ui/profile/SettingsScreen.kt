package com.iguiyo.tujian.ui.profile

import com.iguiyo.tujian.BuildConfig
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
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
import com.iguiyo.tujian.ui.Routes
import com.iguiyo.tujian.ui.theme.ThemedCard
import com.iguiyo.tujian.ui.theme.styleTokens
import com.iguiyo.tujian.ui.theme.styleTopBarColors
import com.iguiyo.tujian.ui.theme.themeSpec
import com.iguiyo.tujian.util.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(navController: NavHostController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by AppGraph.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = com.iguiyo.tujian.data.db.entity.AppSettings())
    // 目录遍历放到 IO 线程，避免在重组时扫描全目录导致卡顿
    val storageInfo by produceState(initialValue = 0L, ctx) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val dirs = listOfNotNull(ctx.filesDir, ctx.cacheDir, ctx.getExternalFilesDir(null))
                dirs.filter { it.exists() }
                    .sumOf { dir -> dir.walkTopDown().filter { f -> f.isFile }.sumOf { f -> f.length() } } / (1024 * 1024)
            }.getOrDefault(0L)
        }
    }

    val tokens = styleTokens()

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = { TopAppBar(title = { Text("设置") }, colors = styleTopBarColors()) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // ===== 数据管理 =====
            item {
                ThemedCard(section = true, contentPadding = PaddingValues(0.dp)) {
                    Column {
                        Text(
                            "数据管理",
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.title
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
                ThemedCard(section = true, contentPadding = PaddingValues(0.dp)) {
                    Column {
                        Text(
                            "存储",
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.title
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
                ThemedCard(section = true, contentPadding = PaddingValues(0.dp)) {
                    Column {
                        Text(
                            "AI 设置",
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.title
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
                ThemedCard(section = true, contentPadding = PaddingValues(0.dp)) {
                    Column {
                        Text(
                            "外观",
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.title
                        )
                        SettingsRow(
                            icon = "🎨",
                            title = "主题",
                            subtitle = themeSpec(settings.themeId).label,
                            onClick = { navController.navigate(Routes.THEME) }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("⚡", style = androidx.compose.material3.MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("性能模式", fontWeight = FontWeight.Medium, color = tokens.title)
                                Text(
                                    "关闭纹理、模糊与卡片装饰，提升低配设备流畅度",
                                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                                    color = tokens.body
                                )
                            }
                            Switch(
                                checked = settings.performanceMode,
                                onCheckedChange = { enabled ->
                                    scope.launch { AppGraph.themeManager.setPerformanceMode(enabled) }
                                }
                            )
                        }
                    }
                }
            }

            // ===== 关于 =====
            item {
                ThemedCard(section = true, contentPadding = PaddingValues(0.dp)) {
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

            item { Spacer(Modifier.height(80.dp)) }
        }
    }
}

@Composable
private fun SettingsRow(icon: String, title: String, subtitle: String, onClick: () -> Unit) {
    val t = styleTokens()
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
            Text(title, fontWeight = FontWeight.Medium, color = t.title)
            Text(subtitle, style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = t.body)
        }
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = t.body.copy(alpha = 0.6f)
        )
    }
}
