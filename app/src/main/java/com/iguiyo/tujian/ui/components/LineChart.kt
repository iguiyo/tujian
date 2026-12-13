package com.iguiyo.tujian.ui.components

import android.app.Activity
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.iguiyo.tujian.util.DateUtils
import com.iguiyo.tujian.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 折线图数据点 */
data class ChartPoint(
    val date: Long,
    val value: Float,
    val title: String = DateUtils.format(date, "MM-dd"),
    val detail: String = ""
)

/**
 * 极简无坐标轴折线图：只有点位 + 折线，点击任意数据点弹出详情浮层。
 * 图鉴、计划、以及各二级模块的统计页共用这一个组件。
 *
 * 交互说明：
 * - 画布不绘制 X/Y 轴，只保留首尾日期（画布下方）
 * - 点击按「最近点」命中，热区至少 22dp 半径，低分辨率/密点时也能点中
 */
@Composable
fun MiniLineChart(
    points: List<ChartPoint>,
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 190.dp,
    lineColor: Color = MaterialTheme.colorScheme.primary,
    fillColor: Color = lineColor.copy(alpha = 0.18f),
    exportName: String? = null
) {
    if (points.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(height),
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) {
            Text("暂无数据", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    var selected by remember { mutableStateOf<ChartPoint?>(null) }
    val graphicsLayer = rememberGraphicsLayer()
    val currentPoints by rememberUpdatedState(points)
    val view = LocalView.current
    var exportBounds by remember { mutableStateOf<Rect?>(null) }

    val maxValue = points.maxOf { it.value }
    val minValue = points.minOf { it.value }
    val range = maxValue - minValue
    val flat = range < 0.0001f

    Column(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { exportBounds = it.boundsInWindow() }
                .drawWithContent {
                    graphicsLayer.record { this@drawWithContent.drawContent() }
                    drawLayer(graphicsLayer)
                }
        ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val pts = currentPoints
                        if (pts.isEmpty()) return@detectTapGestures
                        val padPx = 14.dp.toPx()
                        val chartWidth = (size.width - padPx * 2).coerceAtLeast(1f)
                        fun xOf(index: Int): Float =
                            if (pts.size == 1) size.width / 2f
                            else padPx + chartWidth * index / (pts.size - 1).toFloat()

                        // 点击总是命中横向最近的数据点，不再因为阈值过小而丢失点击
                        var bestIndex = 0
                        var bestDistance = Float.MAX_VALUE
                        pts.indices.forEach { index ->
                            val distance = abs(offset.x - xOf(index))
                            if (distance < bestDistance) {
                                bestDistance = distance
                                bestIndex = index
                            }
                        }
                        selected = pts[bestIndex]
                    }
                }
        ) {
            val padX = 14.dp.toPx()
            val padY = 16.dp.toPx()
            val chartWidth = (size.width - padX * 2).coerceAtLeast(1f)
            val chartHeight = (size.height - padY * 2).coerceAtLeast(1f)

            fun xOf(index: Int): Float =
                if (points.size == 1) size.width / 2f
                else padX + chartWidth * index / (points.size - 1).toFloat()

            fun yOf(value: Float): Float =
                if (flat) padY + chartHeight / 2f
                else padY + chartHeight * (1f - (value - minValue) / range)

            val linePath = Path()
            points.forEachIndexed { index, point ->
                val x = xOf(index)
                val y = yOf(point.value)
                if (index == 0) linePath.moveTo(x, y) else linePath.lineTo(x, y)
            }

            val bottom = if (flat) yOf(points.first().value) else size.height - padY
            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(xOf(points.lastIndex), bottom)
                lineTo(xOf(0), bottom)
                close()
            }
            drawPath(fillPath, Brush.verticalGradient(listOf(fillColor, Color.Transparent)))
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // 密点时自动隐藏小圆点，避免糊成一团；选中点始终可见
            val spacingPx = if (points.size > 1) chartWidth / (points.size - 1) else chartWidth
            val showDots = spacingPx >= 6.dp.toPx()

            val selectedIndex = selected?.let { chosen -> points.indexOf(chosen) } ?: -1
            if (selectedIndex >= 0) {
                val x = xOf(selectedIndex)
                drawLine(
                    color = lineColor.copy(alpha = 0.45f),
                    start = Offset(x, padY * 0.4f),
                    end = Offset(x, size.height - padY * 0.4f),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
                )
            }

            points.forEachIndexed { index, point ->
                val isSelected = index == selectedIndex
                if (showDots || isSelected) {
                    val center = Offset(xOf(index), yOf(point.value))
                    if (isSelected) {
                        drawCircle(
                            color = lineColor.copy(alpha = 0.22f),
                            radius = 11.dp.toPx(),
                            center = center
                        )
                    }
                    drawCircle(
                        color = Color.White,
                        radius = (if (isSelected) 5.5f else 3.2f).dp.toPx(),
                        center = center
                    )
                    drawCircle(
                        color = lineColor,
                        radius = (if (isSelected) 4f else 2.2f).dp.toPx(),
                        center = center
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                DateUtils.format(points.first().date, "MM-dd"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                DateUtils.format(points.last().date, "MM-dd"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(4.dp))
        }
        if (exportName != null) {
            ChartExportRow(
                name = exportName,
                layer = graphicsLayer,
                view = view,
                bounds = exportBounds,
                modifier = Modifier.align(androidx.compose.ui.Alignment.End)
            )
        }
    }

    selected?.let { point ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(point.title) },
            text = {
                Text(
                    point.detail.ifBlank { "数值：${formatValue(point.value)}" },
                    textAlign = TextAlign.Start
                )
            },
            confirmButton = {
                TextButton(onClick = { selected = null }) { Text("关闭") }
            }
        )
    }
}

private fun formatValue(value: Float): String {
    return if (abs(value - value.roundToInt()) < 0.01f) value.roundToInt().toString()
    else String.format("%.1f", value)
}

// ========== 多折线（同一张图里画多条序列） ==========

/** 多折线图的配色：红 / 蓝 / 绿 / 橙 / 紫 / 青，明暗主题下都清晰 */
val ChartColors: List<Color> = listOf(
    Color(0xFFE53935),
    Color(0xFF1E88E5),
    Color(0xFF43A047),
    Color(0xFFFB8C00),
    Color(0xFF8E24AA),
    Color(0xFF00897B)
)

/** 一条折线：values 与传入的 dates 一一对应；details 为每个日期可选的补充说明 */
data class ChartSeries(
    val name: String,
    val values: List<Float>,
    val color: Color,
    val details: List<String> = emptyList()
)

/** 聚合输入：某一天、某个分组（项目/游戏/客户…）、一个数值，可选一段补充说明 */
data class SeriesRow(
    val date: Long,
    val group: String,
    val value: Float,
    val detail: String = ""
)

/**
 * 把明细聚合成多折线：按分组求和，只保留总量最高的 [maxGroups] 组，
 * 缺失日期补 0，保证每条线的 values 与 [dates] 等长。
 */
fun aggregateSeries(
    dates: List<Long>,
    rows: List<SeriesRow>,
    maxGroups: Int = 6
): List<ChartSeries> {
    if (dates.isEmpty() || rows.isEmpty()) return emptyList()
    val totals = rows.groupBy { it.group }.mapValues { entry -> entry.value.sumOf { it.value.toDouble() } }
    val picked = totals.entries.sortedByDescending { it.value }.take(maxGroups).map { it.key }
    return picked.mapIndexed { index, group ->
        val byDate = rows.asSequence()
            .filter { it.group == group }
            .groupBy { it.date }
        ChartSeries(
            name = group,
            values = dates.map { date ->
                byDate[date]?.sumOf { it.value.toDouble() }?.toFloat() ?: 0f
            },
            color = ChartColors[index % ChartColors.size],
            details = dates.map { date ->
                byDate[date].orEmpty()
                    .mapNotNull { it.detail.takeIf { text -> text.isNotBlank() } }
                    .joinToString("\n")
            }
        )
    }
}

/**
 * 多折线图：所有序列共用同一坐标系，上方图例标出颜色与名称，
 * 点击任意位置按「最近日期」弹出当天每条线的数值。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiLineChart(
    dates: List<Long>,
    series: List<ChartSeries>,
    modifier: Modifier = Modifier,
    height: Dp = 190.dp,
    unit: String = "",
    exportName: String? = null
) {
    if (dates.isEmpty() || series.isEmpty()) {
        Box(
            modifier = modifier.fillMaxWidth().height(height),
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) {
            Text("暂无数据", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    var selected by remember(dates, series) { mutableStateOf<Int?>(null) }
    val graphicsLayer = rememberGraphicsLayer()
    val currentDates by rememberUpdatedState(dates)
    val view = LocalView.current
    var exportBounds by remember { mutableStateOf<Rect?>(null) }

    val maxValue = series.maxOf { line -> line.values.maxOrNull() ?: 0f }
    val minValue = min(0f, series.minOf { line -> line.values.minOrNull() ?: 0f })
    val range = (maxValue - minValue).coerceAtLeast(0.0001f)

    Column(modifier = modifier.fillMaxWidth()) {
      Column(
          modifier = Modifier
              .fillMaxWidth()
              .onGloballyPositioned { exportBounds = it.boundsInWindow() }
              .drawWithContent {
                  graphicsLayer.record { this@drawWithContent.drawContent() }
                  drawLayer(graphicsLayer)
              }
      ) {
        // 图例：颜色点 + 名称
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            series.forEach { line ->
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(line.color))
                    Spacer(Modifier.size(4.dp))
                    Text(
                        if (line.name.length > 12) line.name.take(12) + "…" else line.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val days = currentDates
                        if (days.isEmpty()) return@detectTapGestures
                        val padPx = 14.dp.toPx()
                        val chartWidth = (size.width - padPx * 2).coerceAtLeast(1f)
                        fun xOf(index: Int): Float =
                            if (days.size == 1) size.width / 2f
                            else padPx + chartWidth * index / (days.size - 1).toFloat()

                        // 点击总是命中横向最近的日期，避免小热区导致点了没反应
                        var bestIndex = 0
                        var bestDistance = Float.MAX_VALUE
                        days.indices.forEach { index ->
                            val distance = abs(offset.x - xOf(index))
                            if (distance < bestDistance) {
                                bestDistance = distance
                                bestIndex = index
                            }
                        }
                        selected = bestIndex
                    }
                }
        ) {
            val padX = 14.dp.toPx()
            val padY = 16.dp.toPx()
            val chartWidth = (size.width - padX * 2).coerceAtLeast(1f)
            val chartHeight = (size.height - padY * 2).coerceAtLeast(1f)

            fun xOf(index: Int): Float =
                if (dates.size == 1) size.width / 2f
                else padX + chartWidth * index / (dates.size - 1).toFloat()

            fun yOf(value: Float): Float = padY + chartHeight * (1f - (value - minValue) / range)

            // 选中日期的竖向虚线
            selected?.let { index ->
                val x = xOf(index)
                drawLine(
                    color = Color.Gray.copy(alpha = 0.45f),
                    start = Offset(x, padY * 0.4f),
                    end = Offset(x, size.height - padY * 0.4f),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
                )
            }

            val spacingPx = if (dates.size > 1) chartWidth / (dates.size - 1) else chartWidth
            // 多序列时圆点会自动关掉，只保留选中点，避免几条线叠成一片
            val showDots = spacingPx >= 6.dp.toPx() && series.size <= 2

            series.forEach { line ->
                // 稀疏序列（例如每个视频只有发布当天一个值）即使线条少也画点，否则单点线看不见
                val visibleDots = showDots || line.values.count { it != 0f } <= 3
                val path = Path()
                line.values.forEachIndexed { index, value ->
                    val x = xOf(index)
                    val y = yOf(value)
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = line.color,
                    style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                line.values.forEachIndexed { index, value ->
                    val isSelected = selected == index
                    if (visibleDots || isSelected) {
                        val center = Offset(xOf(index), yOf(value))
                        if (isSelected) {
                            drawCircle(line.color.copy(alpha = 0.22f), radius = 11.dp.toPx(), center = center)
                        }
                        drawCircle(Color.White, radius = (if (isSelected) 5.5f else 3.2f).dp.toPx(), center = center)
                        drawCircle(line.color, radius = (if (isSelected) 4f else 2.2f).dp.toPx(), center = center)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                DateUtils.format(dates.first(), "MM-dd"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                DateUtils.format(dates.last(), "MM-dd"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(4.dp))
      }
        if (exportName != null) {
            ChartExportRow(
                name = exportName,
                layer = graphicsLayer,
                view = view,
                bounds = exportBounds,
                modifier = Modifier.align(androidx.compose.ui.Alignment.End)
            )
        }
    }

    selected?.let { index ->
        val title = DateUtils.formatDate(dates[index])
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(title) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    series.forEach { line ->
                        val value = line.values.getOrNull(index) ?: 0f
                        Text(
                            "${line.name}：${formatValue(value)}$unit",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        val detail = line.details.getOrNull(index).orEmpty()
                        if (detail.isNotBlank()) {
                            Text(
                                detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 8.dp, top = 2.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selected = null }) { Text("关闭") }
            }
        )
    }
}

/** 图表右下角的「导出图片」按钮：把当前图表截屏存进导出目录 */
@Composable
private fun ChartExportRow(
    name: String,
    layer: GraphicsLayer,
    view: View,
    bounds: Rect?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    TextButton(
        onClick = {
            scope.launch {
                runCatching {
                    val bitmap = captureChartBitmap(context, view, bounds, layer)
                    withContext(Dispatchers.IO) { ImageUtils.saveChartPng(context, bitmap, name) }
                }.onSuccess { context.toast("图表已保存：${it.parentFile?.name}/${it.name}") }
                    .onFailure { context.toast("导出图片失败：${it.message ?: "未知错误"}") }
            }
        },
        modifier = modifier
    ) {
        Text("导出图片", style = MaterialTheme.typography.labelSmall)
    }
}

/**
 * 把图表转成位图：
 * 1) 优先用 GraphicsLayer 直接取图（分辨率最清晰）；
 * 2) 部分机型/时机取不到时，等一帧重试；
 * 3) 仍失败则用 PixelCopy 抓取屏幕上图表所在区域兜底。
 */
private suspend fun captureChartBitmap(
    context: android.content.Context,
    view: View,
    bounds: Rect?,
    layer: GraphicsLayer
): Bitmap {
    runCatching { withFrameNanos { } }
    val fromLayer = runCatching { layer.toImageBitmap().asAndroidBitmap() }.getOrNull()
    if (fromLayer != null && fromLayer.width > 0 && fromLayer.height > 0) {
        return if (fromLayer.config == Bitmap.Config.HARDWARE) {
            fromLayer.copy(Bitmap.Config.ARGB_8888, false) ?: fromLayer
        } else fromLayer
    }

    val window = (context as? Activity)?.window
    if (window != null && bounds != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val left = bounds.left.toInt().coerceAtLeast(0)
        val top = bounds.top.toInt().coerceAtLeast(0)
        val right = bounds.right.toInt().coerceAtLeast(left + 1)
        val bottom = bounds.bottom.toInt().coerceAtLeast(top + 1)
        val bitmap = Bitmap.createBitmap(right - left, bottom - top, Bitmap.Config.ARGB_8888)
        val code = suspendCancellableCoroutine { cont ->
            PixelCopy.request(
                window,
                android.graphics.Rect(left, top, right, bottom),
                bitmap,
                { result -> cont.resume(result) },
                Handler(Looper.getMainLooper())
            )
        }
        if (code == PixelCopy.SUCCESS) return bitmap
    }
    throw IllegalStateException("图表还没有绘制完成，请稍后再试")
}
