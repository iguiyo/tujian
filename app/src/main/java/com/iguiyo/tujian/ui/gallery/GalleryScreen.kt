package com.iguiyo.tujian.ui.gallery

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.data.db.entity.Category
import com.iguiyo.tujian.ui.Routes
import com.iguiyo.tujian.ui.navigateToTab
import com.iguiyo.tujian.ui.components.ConfirmDialog
import com.iguiyo.tujian.ui.components.EmptyState
import com.iguiyo.tujian.ui.components.LocalImage
import com.iguiyo.tujian.ui.components.toast
import com.iguiyo.tujian.ui.theme.ThemedCard
import com.iguiyo.tujian.ui.theme.styleTopBarColors
import com.iguiyo.tujian.util.FileUtils
import com.iguiyo.tujian.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(navController: NavHostController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val categories by AppGraph.galleryRepository.categories.collectAsStateWithLifecycle(emptyList())

    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Category?>(null) }
    var deleteTarget by remember { mutableStateOf<Category?>(null) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = { TopAppBar(title = { Text("图鉴") }, colors = styleTopBarColors()) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editing = null; showEditor = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("新建栏目") }
            )
        }
    ) { padding ->
        if (categories.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyState("还没有栏目\n点击右下角「新建栏目」开始记录")
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(categories, key = { it.id }) { category ->
                    var menuOpen by remember { mutableStateOf(false) }
                    ThemedCard(
                        onClick = { navController.navigate(Routes.galleryDetail(category.id)) },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Box {
                            LocalImage(
                                relativePath = category.coverPath,
                                modifier = Modifier.fillMaxWidth().aspectRatio(3f / 4f),
                                shape = RectangleShape,
                                placeholder = "📖",
                                placeholderStyle = MaterialTheme.typography.displaySmall
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))
                                        )
                                    )
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    category.name,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Box(Modifier.align(Alignment.TopEnd)) {
                                IconButton(
                                    onClick = { menuOpen = true },
                                    modifier = Modifier
                                        .padding(4.dp)
                                        .size(32.dp)
                                        .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(50))
                                ) {
                                    Icon(
                                        Icons.Filled.MoreVert,
                                        contentDescription = "更多",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text("编辑栏目") },
                                        onClick = { menuOpen = false; editing = category; showEditor = true }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("字段配置") },
                                        onClick = {
                                            menuOpen = false
                                            navController.navigate(Routes.galleryFields(category.id))
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("在 self 查看收集统计") },
                                        onClick = {
                                            menuOpen = false
                                            navController.navigateToTab(Routes.SELF)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("上移") },
                                        onClick = {
                                            menuOpen = false
                                            scope.launch { AppGraph.galleryRepository.moveCategory(category.id, true) }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("下移") },
                                        onClick = {
                                            menuOpen = false
                                            scope.launch { AppGraph.galleryRepository.moveCategory(category.id, false) }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                                        onClick = { menuOpen = false; deleteTarget = category }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        CategoryEditorDialog(
            existing = editing,
            onDismiss = { showEditor = false; editing = null },
            onSave = { name, cover ->
                scope.launch {
                    if (editing == null) {
                        AppGraph.galleryRepository.createCategory(name, cover)
                    } else {
                        AppGraph.galleryRepository.updateCategory(
                            editing!!.copy(name = name, coverPath = cover)
                        )
                    }
                    showEditor = false
                    editing = null
                }
            }
        )
    }

    deleteTarget?.let { target ->
        ConfirmDialog(
            title = "删除栏目",
            message = "「${target.name}」下的所有字段、记录和媒体文件都会被删除，且无法恢复。",
            confirmText = "删除",
            onConfirm = {
                scope.launch { AppGraph.galleryRepository.deleteCategory(target) }
            },
            onDismiss = { deleteTarget = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryEditorDialog(
    existing: Category?,
    onDismiss: () -> Unit,
    onSave: (name: String, cover: String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var cover by remember { mutableStateOf(existing?.coverPath) }

    val pickCover = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        ImageUtils.importImageOrThrow(context, uri, FileUtils.DIR_COVERS, "3:4", 1200, 85)
                    }
                }
                result.onSuccess { cover = it }
                    .onFailure { context.toast("封面导入失败：${it.message}") }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "新建栏目" else "编辑栏目") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("栏目名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (cover != null) {
                        LocalImage(
                            relativePath = cover,
                            modifier = Modifier.size(72.dp)
                        )
                    }
                    TextButton(onClick = {
                        pickCover.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }) { Text(if (cover == null) "选择封面" else "更换封面") }
                    if (cover != null) {
                        TextButton(onClick = { cover = null }) { Text("移除") }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = { onSave(name.trim(), cover) }
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
