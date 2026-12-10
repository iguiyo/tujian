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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.iguiyo.tujian.util.DateUtils
import kotlin.math.abs
import kotlin.math.roundToInt

/** 折线图数据点 */
data class ChartPoint(
    val date: Long,
    val value: Float,
    val title: String = DateUtils.format(date, "MM-dd"),
    val detail: String = ""
)

/**
 * 极简无坐标轴折线图：只有点位 + 折线，点击点位弹出详情弹窗。
 * 图鉴模块和计划模块共用这一个组件。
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
    var canvasWidth by remember { mutableStateOf(0) }

    val maxValue = points.maxOf { it.value }
    val minValue = points.minOf { it.value }
    val range = (maxValue - minValue).takeIf { it > 0.0001f } ?: 1f

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .onSizeChanged { canvasWidth = it.width }
                .pointerInput(points, canvasWidth) {
                    detectTapGestures { offset ->
                        if (canvasWidth <= 0) return@detectTapGestures
                        val index = if (points.size == 1) 0 else {
                            ((offset.x / canvasWidth) * (points.size - 1))
                                .roundToInt()
                                .coerceIn(0, points.size - 1)
                        }
                        selected = points[index]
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
                padY + chartHeight * (1f - (value - minValue) / range)

            val linePath = Path()
            points.forEachIndexed { index, point ->
                val x = xOf(index)
                val y = yOf(point.value)
                if (index == 0) linePath.moveTo(x, y) else linePath.lineTo(x, y)
            }

            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(xOf(points.lastIndex), size.height - padY)
                lineTo(xOf(0), size.height - padY)
                close()
            }
            drawPath(fillPath, Brush.verticalGradient(listOf(fillColor, Color.Transparent)))
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            val showDots = points.size <= 60
            points.forEachIndexed { index, point ->
                val isSelected = selected === point
                if (showDots || isSelected) {
                    val center = Offset(xOf(index), yOf(point.value))
                    drawCircle(color = Color.White, radius = (if (isSelected) 5.5f else 3.2f).dp.toPx(), center = center)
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
