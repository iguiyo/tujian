package com.iguiyo.tujian.ui.components

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.iguiyo.tujian.util.FileUtils
import com.iguiyo.tujian.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val VIDEO_EXTS = setOf("mp4", "mov", "3gp", "mkv", "avi", "flv", "webm", "m4v")

private fun isVideoPath(path: String): Boolean =
    path.substringAfterLast('.', "").lowercase() in VIDEO_EXTS

/** 导入前预留空间：空间不足时直接给出明确提示，而不是写到一半才失败 */
private fun requireFreeSpace(context: Context, needBytes: Long) {
    val free = FileUtils.availableBytes(context)
    if (free in 1 until needBytes) {
        throw IllegalStateException("存储空间不足：仅剩 ${FileUtils.formatSize(free)}，请清理后再试")
    }
}

/** 按 MIME 类型兜底推导视频扩展名 */
private fun videoExtFromMime(context: Context, uri: android.net.Uri, fallback: String): String {    val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull() ?: return fallback
    return when {
        mime.contains("mp4") -> "mp4"
        mime.contains("quicktime") -> "mov"
        mime.contains("x-matroska") -> "mkv"
        mime.contains("webm") -> "webm"
        mime.contains("3gpp") -> "3gp"
        mime.contains("x-flv") -> "flv"
        mime.contains("x-m4v") -> "m4v"
        else -> fallback
    }
}

/** 删除记录时顺手清理附件文件，避免私有目录无限增长 */
fun deleteAttachments(context: Context, imagePath: String?, videoPath: String?) {
    FileUtils.delete(context, imagePath)
    FileUtils.delete(context, videoPath)
}

/** 视频是否自带音轨：无声视频被误认为「播放器没声音」是最常见的误解 */
fun videoHasAudio(file: java.io.File): Boolean = runCatching {
    val retriever = android.media.MediaMetadataRetriever()
    try {
        retriever.setDataSource(file.absolutePath)
        retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
    } finally {
        retriever.release()
    }
}.getOrDefault(true)

/**
 * 统一视频播放配置。
 * 显式声明音频用途为「媒体/电影」，并把音量拉满：
 * 部分 ROM 对没有声明 AudioAttributes 的播放器会走错音频路由，表现为有画面没声音。
 */
fun android.widget.VideoView.bindVideo(
    context: Context,
    file: java.io.File,
    autoStart: Boolean = true,
    onPrepared: ((android.media.MediaPlayer) -> Unit)? = null
) {
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        setVideoURI(uri)
    }
    setOnPreparedListener { mp ->
        runCatching {
            mp.setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build()
            )
            mp.setVolume(1f, 1f)
        }
        onPrepared?.invoke(mp)
        if (autoStart) start()
    }
    setOnErrorListener { _, what, extra ->
        context.toast("视频播放失败（$what/$extra）")
        true
    }
}

/** 打开视频时提示「文件本身没有音轨」，避免被误认为播放器坏了 */
@Composable
fun VideoAudioHint(path: String, file: java.io.File) {
    val context = LocalContext.current
    LaunchedEffect(path) {
        val hasAudio = withContext(Dispatchers.IO) { videoHasAudio(file) }
        if (!hasAudio) context.toast("该视频本身没有音轨，属于无声视频")
    }
}

/**
 * 编辑弹窗里的媒体附件行：图片 / 视频各一个。
 * 图片会压缩后存到私有目录；视频直接拷贝。点缩略图可预览/播放。
 */
@Composable
fun MediaAttachField(
    imagePath: String?,
    videoPath: String?,
    onImageChange: (String?) -> Unit,
    onVideoChange: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var preview by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    requireFreeSpace(context, 32L * 1024 * 1024)
                    ImageUtils.importImageOrThrow(context, uri, FileUtils.DIR_IMAGES, "原图", 1600, 88)
                }
            }
            result.onSuccess { path ->
                // 旧图不能在弹窗里直接删：用户点「取消」时数据库仍指向旧路径。
                // 这里只替换路径，旧文件留给记录删除时统一清理。
                onImageChange(path)
            }.onFailure { e ->
                android.util.Log.e("MediaAttachField", "图片导入失败", e)
                context.toast("图片导入失败：${e.message}")
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    requireFreeSpace(context, 32L * 1024 * 1024)
                    val name = FileUtils.displayName(context, uri)
                    val ext = name.substringAfterLast('.', "").lowercase()
                        .takeIf { it in VIDEO_EXTS }
                        ?: videoExtFromMime(context, uri, "mp4")
                    FileUtils.copyUriOrThrow(context, uri, FileUtils.DIR_VIDEO, ext)
                }
            }
            result.onSuccess { path ->
                onVideoChange(path)
            }.onFailure { e ->
                android.util.Log.e("MediaAttachField", "视频导入失败", e)
                context.toast("视频导入失败：${e.message}")
            }
        }
    }

    // 图片、视频各占一行：全部塞进同一个 Row 时，窄屏上「移除」会被压成竖排甚至挤出可见区域
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (imagePath.isNullOrBlank()) {
                TextButton(onClick = {
                    imagePicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }) { Text("＋ 图片") }
            } else {
                MediaThumb(path = imagePath, size = 52.dp) { preview = imagePath }
                TextButton(onClick = { onImageChange(null) }) { Text("移除图片") }
            }
        }
        Row(
            modifier = Modifier.padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (videoPath.isNullOrBlank()) {
                TextButton(onClick = {
                    videoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                    )
                }) { Text("＋ 视频") }
            } else {
                MediaThumb(path = videoPath, size = 52.dp, isVideo = true) { preview = videoPath }
                TextButton(onClick = { onVideoChange(null) }) { Text("移除视频") }
            }
        }
    }

    preview?.let { path ->
        MediaPreviewDialog(path = path, onDismiss = { preview = null })
    }
}

/** 列表卡片里的媒体缩略图行（有图才显示），点击预览/播放 */
@Composable
fun MediaThumbRow(
    imagePath: String?,
    videoPath: String?,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp
) {
    if (imagePath.isNullOrBlank() && videoPath.isNullOrBlank()) return
    var preview by remember { mutableStateOf<String?>(null) }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        imagePath?.takeIf { it.isNotBlank() }?.let { path ->
            MediaThumb(path = path, size = size) { preview = path }
        }
        videoPath?.takeIf { it.isNotBlank() }?.let { path ->
            MediaThumb(path = path, size = size, isVideo = true) { preview = path }
        }
    }
    preview?.let { path ->
        MediaPreviewDialog(path = path, onDismiss = { preview = null })
    }
}

@Composable
private fun MediaThumb(path: String, size: Dp, isVideo: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        LocalImage(relativePath = path, modifier = Modifier.fillMaxSize())
        if (isVideo) {
            Surface(
                color = Color(0x80000000),
                shape = CircleShape,
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(
                    "▶",
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

/** 全屏图片预览 / 视频播放（黑色背景，右上角关闭） */
@Composable
fun MediaPreviewDialog(path: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val video = isVideoPath(path)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (video) {
                val file = remember(path) { FileUtils.resolve(context, path) }
                VideoAudioHint(path, file)
                AndroidView(
                    factory = { ctx ->
                        android.widget.VideoView(ctx).also { vv ->
                            val controller = android.widget.MediaController(ctx, false)
                            controller.setAnchorView(vv)
                            controller.setMediaPlayer(vv)
                            vv.setMediaController(controller)
                            vv.bindVideo(ctx, file)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    onRelease = { it.stopPlayback() }
                )
            } else {
                val bitmap by produceState<android.graphics.Bitmap?>(null, path) {
                    value = withContext(Dispatchers.IO) {
                        ImageUtils.decodeSampled(FileUtils.resolve(context, path), 1600)
                    }
                }
                bitmap?.let { bmp ->
                    AndroidView(
                        factory = { ctx ->
                            android.widget.ImageView(ctx).apply {
                                setImageBitmap(bmp)
                                scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .background(Color(0x80000000), CircleShape)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "关闭",
                    tint = Color.White
                )
            }
        }
    }
}
