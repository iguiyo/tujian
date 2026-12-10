package com.iguiyo.tujian.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.data.db.entity.AppSettings
import com.iguiyo.tujian.ui.components.SectionCard
import com.iguiyo.tujian.util.ImageUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MediaSettingsScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val settings by AppGraph.settingsRepository.settings
        .collectAsStateWithLifecycle(initialValue = AppSettings())

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("媒体设置") },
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
            SectionCard(title = "图片裁剪默认比例") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ImageUtils.ratios.forEach { ratio ->
                        FilterChip(
                            selected = settings.defaultCropRatio == ratio.label,
                            onClick = {
                                scope.launch {
                                    AppGraph.settingsRepository.update {
                                        it.copy(defaultCropRatio = ratio.label)
                                    }
                                }
                            },
                            label = { Text(ratio.label) }
                        )
                    }
                }
                Text(
                    "录入图片时会按该比例居中裁剪，再压缩保存到应用私有目录。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            SectionCard(title = "视频") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("视频默认静音")
                        Text(
                            "预览播放视频时默认关闭声音",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.videoMuteByDefault,
                        onCheckedChange = {
                            scope.launch {
                                AppGraph.settingsRepository.update { s ->
                                    s.copy(videoMuteByDefault = it)
                                }
                            }
                        }
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
