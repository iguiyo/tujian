package com.iguiyo.tujian.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iguiyo.tujian.ui.theme.ThemedCard
import com.iguiyo.tujian.ui.theme.styleTokens
import com.iguiyo.tujian.util.DateUtils
import com.iguiyo.tujian.util.FileUtils
import com.iguiyo.tujian.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth().padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = styleTokens().body,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
fun SectionCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    ThemedCard(modifier = modifier, section = true) {
        if (title != null) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
        }
        content()
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String = "确定",
    dismissText: String = "取消",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) {
                Text(confirmText, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(dismissText) }
        }
    )
}

/** 删除类操作的统一二次确认：pending 非空时弹出，确认后执行并自动关闭 */
@Composable
fun PendingDeleteDialog(
    pending: (() -> Unit)?,
    onDismiss: () -> Unit,
    message: String = "删除后无法恢复，确定要删除吗？"
) {
    if (pending == null) return
    ConfirmDialog(
        title = "删除",
        message = message,
        confirmText = "删除",
        onConfirm = pending,
        onDismiss = onDismiss
    )
}

/** 私有目录图片展示（子线程解码 + 采样，避免主线程卡顿） */
@Composable
fun LocalImage(
    relativePath: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Crop,
    shape: Shape = RoundedCornerShape(12.dp),
    placeholder: String = "无图",
    placeholderStyle: TextStyle = MaterialTheme.typography.labelSmall
) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = relativePath) {
        value = if (relativePath.isNullOrBlank()) null else withContext(Dispatchers.IO) {
            ImageUtils.thumbnail(context, relativePath)
        }
    }
    val current = bitmap
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (current != null) {
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = contentDescription,
                modifier = Modifier.matchParentSize(),
                contentScale = contentScale
            )
        } else {
            Text(placeholder, style = placeholderStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** 轻量色块标签 */
@Composable
fun ColorTag(
    text: String,
    color: Long,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val bg = if (selected) Color(color) else Color(color).copy(alpha = 0.16f)
    val fg = if (selected) Color.White else Color(color)
    Surface(
        modifier = modifier.then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        color = bg,
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text,
            color = fg,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 原生日期选择器（支持任意历史日期） */
@Composable
fun DatePickerDialogCompat(
    initialMillis: Long,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val picked = remember { booleanArrayOf(false) }
    val dialog = remember(initialMillis) {
        val date = DateUtils.toLocalDate(initialMillis)
        android.app.DatePickerDialog(
            context,
            { _, year, month, day ->
                picked[0] = true
                onSelect(DateUtils.fromLocalDate(LocalDate.of(year, month + 1, day)))
            },
            date.year,
            date.monthValue - 1,
            date.dayOfMonth
        )
    }
    DisposableEffect(dialog) {
        dialog.setOnDismissListener { if (!picked[0]) onDismiss() }
        dialog.show()
        onDispose { dialog.dismiss() }
    }
}

fun Context.toast(message: String) {
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}

@Composable
fun InfoRow(label: String, value: String) {
    val tokens = styleTokens()
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = tokens.body, style = MaterialTheme.typography.bodyMedium)
        Text(value, color = tokens.title, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun ModeBadgeLocal(text: String = "本地") = Badge(text, MaterialTheme.colorScheme.tertiary)

@Composable
private fun Badge(text: String, color: Color) {
    Surface(color = color.copy(alpha = 0.15f), shape = RoundedCornerShape(50)) {
        Text(
            text,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun IconSizeBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier = modifier.size(40.dp), contentAlignment = Alignment.Center) { content() }
}

/** 读取文件大小时用于展示的辅助 */
fun fileSizeLabel(context: Context, relativePath: String?): String {
    if (relativePath.isNullOrBlank()) return "-"
    val file = FileUtils.resolve(context, relativePath)
    return if (file.exists()) FileUtils.formatSize(file.length()) else "已丢失"
}
