package com.iguiyo.tujian.ui.ai

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.iguiyo.tujian.ai.RuntimeStatus
import com.iguiyo.tujian.data.db.entity.AiSession
import com.iguiyo.tujian.data.model.AiMode
import com.iguiyo.tujian.ui.Routes
import com.iguiyo.tujian.ui.components.ConfirmDialog
import com.iguiyo.tujian.ui.components.EmptyState
import com.iguiyo.tujian.ui.components.ModeBadgeCloud
import com.iguiyo.tujian.ui.components.ModeBadgeLocal
import com.iguiyo.tujian.ui.components.toast
import com.iguiyo.tujian.util.DateUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiHomeScreen(navController: NavHostController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sessions by AppGraph.aiRepository.sessions.collectAsStateWithLifecycle(emptyList())
    val runtime by AppGraph.runtimeModelManager.state.collectAsStateWithLifecycle()

    var renameTarget by remember { mutableStateOf<AiSession?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<AiSession?>(null) }
    var showNewDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AI") },
                actions = {
                    IconButton(onClick = { navController.navigate(Routes.CLOUD_CONFIG) }) {
                        Icon(Icons.Filled.Settings, contentDescription = "云端配置")
                    }
                    IconButton(onClick = { navController.navigate(Routes.MODEL_MANAGE) }) {
                        Icon(Icons.Filled.List, contentDescription = "本地模型")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showNewDialog = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("新建对话") }
            )
        }
    ) { padding ->
        if (sessions.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyState("还没有对话\n支持云端大模型和本地 GGUF 离线模型")
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(sessions, key = { it.id }) { session ->
                var menuOpen by remember { mutableStateOf(false) }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth().clickable {
                        navController.navigate(Routes.aiChat(session.id))
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(session.title, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.size(8.dp))
                                if (session.mode == AiMode.CLOUD) ModeBadgeCloud() else ModeBadgeLocal()
                            }
                            Text(
                                listOfNotNull(
                                    session.modelName.takeIf { it.isNotBlank() },
                                    DateUtils.formatDateTime(session.updatedAt)
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "更多")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("重命名") },
                                    onClick = {
                                        menuOpen = false
                                        renameTarget = session
                                        renameText = session.title
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                                    onClick = { menuOpen = false; deleteTarget = session }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewDialog) {
        AlertDialog(
            onDismissRequest = { showNewDialog = false },
            title = { Text("新建对话") },
            text = {
                Column {
                    Text("选择对话模式：")
                    Spacer(Modifier.size(10.dp))
                    TextButton(onClick = {
                        scope.launch {
                            val id = AppGraph.aiRepository.createSession("云端对话", AiMode.CLOUD, "云端模型")
                            showNewDialog = false
                            navController.navigate(Routes.aiChat(id))
                        }
                    }) { Text("☁️ 云端对话") }
                    TextButton(onClick = {
                        if (runtime.status != RuntimeStatus.LOADED) {
                            context.toast("请先在「本地模型管理」加载模型")
                        }
                        scope.launch {
                            val id = AppGraph.aiRepository.createSession(
                                "本地对话", AiMode.LOCAL, runtime.modelName.ifBlank { "本地模型" }
                            )
                            showNewDialog = false
                            navController.navigate(Routes.aiChat(id))
                        }
                    }) { Text("📱 本地模型对话") }
                }
            },
            confirmButton = { TextButton(onClick = { showNewDialog = false }) { Text("取消") } }
        )
    }

    renameTarget?.let { session ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("重命名对话") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("名称") }
                )
            },
            confirmButton = {
                TextButton(
                    enabled = renameText.isNotBlank(),
                    onClick = {
                        scope.launch {
                            AppGraph.aiRepository.renameSession(session, renameText.trim())
                            renameTarget = null
                        }
                    }
                ) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("取消") } }
        )
    }

    deleteTarget?.let { session ->
        ConfirmDialog(
            title = "删除对话",
            message = "「${session.title}」及其全部消息将被删除。",
            confirmText = "删除",
            onConfirm = {
                scope.launch { AppGraph.aiRepository.deleteSession(session.id) }
            },
            onDismiss = { deleteTarget = null }
        )
    }
}
