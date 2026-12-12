package com.iguiyo.tujian.ui.ai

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.Color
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
import com.iguiyo.tujian.ui.components.ModeBadgeLocal
import com.iguiyo.tujian.ui.components.toast
import com.iguiyo.tujian.ui.theme.ThemedCard
import com.iguiyo.tujian.ui.theme.styleTopBarColors
import com.iguiyo.tujian.ui.theme.styleTokens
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

    fun newChat() {
        if (runtime.status != RuntimeStatus.LOADED) {
            context.toast("请先在「本地模型管理」中加载模型")
            navController.navigate(Routes.MODEL_MANAGE)
            return
        }
        scope.launch {
            val id = AppGraph.aiRepository.createSession(
                "本地对话", AiMode.LOCAL, runtime.modelName.ifBlank { "本地模型" }
            )
            navController.navigate(Routes.aiChat(id))
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = styleTopBarColors(),
                title = { Text("AI") },
                actions = {
                    IconButton(onClick = { navController.navigate(Routes.MODEL_MANAGE) }) {
                        Icon(Icons.Filled.List, contentDescription = "本地模型")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { newChat() },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("新建对话") }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (runtime.status != RuntimeStatus.LOADED) {
                item { ModelHintBanner(onOpen = { navController.navigate(Routes.MODEL_MANAGE) }) }
            }
            if (sessions.isEmpty()) {
                item {
                    Box(
                        Modifier.fillMaxWidth().padding(top = 72.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyState("还没有对话\n仅支持本地 GGUF 模型离线对话")
                    }
                }
            } else {
                items(sessions, key = { it.id }) { session ->
                var menuOpen by remember { mutableStateOf(false) }
                ThemedCard(
                    onClick = { navController.navigate(Routes.aiChat(session.id)) },
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(session.title, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.size(8.dp))
                                ModeBadgeLocal()
                            }
                            Text(
                                listOfNotNull(
                                    session.modelName.takeIf { it.isNotBlank() },
                                    DateUtils.formatDateTime(session.updatedAt)
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = styleTokens().body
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

/** 未加载本地模型时的顶部提示：说明新建对话为何不可用，并给出直达入口 */
@Composable
private fun ModelHintBanner(onOpen: () -> Unit) {
    ThemedCard(section = true, contentPadding = PaddingValues(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("⚠️", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.size(8.dp))
            Column(Modifier.weight(1f)) {
                Text("还没有加载本地模型", fontWeight = FontWeight.SemiBold)
                Text(
                    "图鉴只用本机 GGUF 模型离线对话，需要先导入或下载",
                    style = MaterialTheme.typography.labelSmall,
                    color = styleTokens().body
                )
            }
            TextButton(onClick = onOpen) { Text("去加载") }
        }
    }
}
