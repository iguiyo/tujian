package com.iguiyo.tujian.ui.profile

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.ui.components.SectionCard
import com.iguiyo.tujian.ui.components.toast
import com.iguiyo.tujian.util.BackupManager
import com.iguiyo.tujian.util.DateUtils
import com.iguiyo.tujian.util.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var backups by remember { mutableStateOf<List<File>>(emptyList()) }
    var refresh by remember { mutableIntStateOf(0) }
    var working by remember { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }
    var encrypt by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var pendingRestore by remember { mutableStateOf<File?>(null) }
    var restorePassword by remember { mutableStateOf("") }
    var resultMessage by remember { mutableStateOf<String?>(null) }
    var restartRequired by remember { mutableStateOf(false) }

    LaunchedEffect(refresh) {
        backups = withContext(Dispatchers.IO) { BackupManager.listBackups(context) }
    }

    fun shareFile(file: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "导出备份文件"))
        }.onFailure { context.toast("导出失败：${it.message}") }
    }

    fun doRestore(file: File, pwd: String?) {
        scope.launch {
            working = true
            val result = withContext(Dispatchers.IO) {
                BackupManager.restore(context, file, pwd)
            }
            working = false
            result.fold(
                onSuccess = {
                    restartRequired = true
                    resultMessage = "恢复完成。为确保数据库正确加载，需要重启应用。"
                },
                onFailure = {
                    restartRequired = false
                    resultMessage = "恢复失败：${it.message}"
                }
            )
        }
    }

    val pickBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val temp = withContext(Dispatchers.IO) {
                val f = File(context.cacheDir, "picked_backup_${System.currentTimeMillis()}")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    f.outputStream().use { output -> input.copyTo(output) }
                }
                f
            }
            if (!temp.exists() || temp.length() == 0L) {
                context.toast("无法读取所选文件")
                temp.delete()
                return@launch
            }
            if (BackupManager.isEncrypted(temp)) {
                pendingRestore = temp
            } else {
                doRestore(temp, null)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("数据备份与恢复") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard(title = "备份说明") {
                    Text(
                        "备份包含图鉴、计划、AI 对话记录及全部媒体文件；本地模型文件体积较大，不纳入备份。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "开启加密后需要口令才能恢复，请妥善保管。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !working,
                            onClick = { showCreate = true },
                            modifier = Modifier.weight(1f)
                        ) { Text(if (working) "处理中…" else "创建备份") }
                        OutlinedButton(
                            enabled = !working,
                            onClick = { pickBackup.launch(arrayOf("*/*")) },
                            modifier = Modifier.weight(1f)
                        ) { Text("从文件恢复") }
                    }
                }
            }

            item {
                Text("本机备份", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            if (backups.isEmpty()) {
                item { Text("还没有备份文件", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(backups, key = { it.absolutePath }) { file ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(file.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    DateUtils.formatDateTime(file.lastModified()) + " · " +
                                            FileUtils.formatSize(file.length()) +
                                            if (BackupManager.isEncrypted(file)) " · 已加密" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { shareFile(file) }) { Text("导出") }
                            TextButton(onClick = {
                                if (BackupManager.isEncrypted(file)) {
                                    pendingRestore = file
                                } else {
                                    doRestore(file, null)
                                }
                            }) { Text("恢复") }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("创建备份") },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("加密备份", modifier = Modifier.weight(1f))
                        Switch(checked = encrypt, onCheckedChange = { encrypt = it })
                    }
                    if (encrypt) {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("备份口令（至少 6 位）") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !encrypt || password.length >= 6,
                    onClick = {
                        showCreate = false
                        scope.launch {
                            working = true
                            val result = withContext(Dispatchers.IO) {
                                runCatching {
                                    AppGraph.database.openHelper.writableDatabase
                                        .query("PRAGMA wal_checkpoint(FULL)")
                                        .use { it.moveToFirst() }
                                    BackupManager.createBackup(context, encrypt, password)
                                }
                            }
                            working = false
                            result.fold(
                                onSuccess = {
                                    AppGraph.settingsRepository.update { s ->
                                        s.copy(lastBackupAt = System.currentTimeMillis())
                                    }
                                    refresh++
                                    password = ""
                                    encrypt = false
                                    resultMessage = "备份已创建：${it.file.name}"
                                },
                                onFailure = { resultMessage = "备份失败：${it.message}" }
                            )
                        }
                    }
                ) { Text("开始备份") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("取消") } }
        )
    }

    pendingRestore?.let { file ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null; restorePassword = "" },
            title = { Text("输入备份口令") },
            text = {
                OutlinedTextField(
                    value = restorePassword,
                    onValueChange = { restorePassword = it },
                    label = { Text("备份口令") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val pwd = restorePassword
                    pendingRestore = null
                    restorePassword = ""
                    doRestore(file, pwd)
                }) { Text("恢复") }
            },
            dismissButton = { TextButton(onClick = { pendingRestore = null; restorePassword = "" }) { Text("取消") } }
        )
    }

    resultMessage?.let { message ->
        AlertDialog(
            onDismissRequest = {
                if (!restartRequired) resultMessage = null
            },
            title = { Text("提示") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = {
                    val needRestart = restartRequired
                    resultMessage = null
                    restartRequired = false
                    if (needRestart) restartApp(context)
                }) { Text(if (restartRequired) "立即重启" else "知道了") }
            }
        )
    }
}

private fun restartApp(context: android.content.Context) {
    val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
    intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    if (intent != null) context.startActivity(intent)
    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
        android.os.Process.killProcess(android.os.Process.myPid())
    }, 600)
}
