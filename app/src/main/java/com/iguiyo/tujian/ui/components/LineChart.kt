package com.iguiyo.tujian.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.iguiyo.tujian.util.DateUtils
import kotlin.math.abs
import kotlin.math.max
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
    fillColor: Color = lineColor.copy(alpha = 0.18f)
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

    val maxValue = points.maxOf { it.value }
    val minValue = points.minOf { it.value }
    val range = maxValue - minValue
    val flat = range < 0.0001f

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        val padPx = 14.dp.toPx()
                        val chartWidth = (size.width - padPx * 2).coerceAtLeast(1f)
                        fun xOf(index: Int): Float =
                            if (points.size == 1) size.width / 2f
                            else padPx + chartWidth * index / (points.size - 1).toFloat()

                        var bestIndex = -1
                        var bestDistance = Float.MAX_VALUE
                        points.indices.forEach { index ->
                            val distance = abs(offset.x - xOf(index))
                            if (distance < bestDistance) {
                                bestDistance = distance
                                bestIndex = index
                            }
                        }
                        if (bestIndex < 0) return@detectTapGestures
                        // 热区：半个点间距与 22dp 取较大值，保证小屏和密点都好点
                        val spacing = if (points.size > 1) chartWidth / (points.size - 1) else size.width.toFloat()
                        val threshold = max(spacing / 2f, 22.dp.toPx())
                        if (bestDistance <= threshold) selected = points[bestIndex]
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
