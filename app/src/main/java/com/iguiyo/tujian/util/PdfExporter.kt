package com.iguiyo.tujian.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.iguiyo.tujian.data.db.entity.PlanCheckIn
import com.iguiyo.tujian.data.db.entity.PlanGoal
import java.io.File
import java.io.FileOutputStream

/**
 * 导出打卡记录为 PDF 文件。
 * 零依赖：纯使用 Android 原生 android.graphics.pdf.PdfDocument（minSdk 19+ 可用）。
 *
 * 关键实现：
 *  - Page.Info 定义页面尺寸（A4：595 x 842 pt）
 *  - Canvas.drawText 绘制，用 TextPaint + StaticLayout 处理长文本自动换行
 *  - 表达到页底前自动 startPage / finishPage 分页
 *  - 表头加粗 + 交替行背景色
 */
object PdfExporter {

    private const val AUTHORITY_SUFFIX = ".fileprovider"

    // A4 页面尺寸（单位：pt，同 PdfDocument 坐标系）
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842

    // 边距
    private const val MARGIN_LEFT = 40f
    private const val MARGIN_RIGHT = 40f
    private const val MARGIN_TOP = 50f
    private const val MARGIN_BOTTOM = 50f

    fun export(context: Context, plan: PlanGoal, records: List<PlanCheckIn>): File {
        val file = buildPdf(context, plan, records)
        return file
    }

    /** 调起系统分享 */
    fun share(context: Context, file: File) {
        runCatching {
            val authority = context.packageName + AUTHORITY_SUFFIX
            val uri = FileProvider.getUriForFile(context, authority, file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "分享 PDF"))
        }.onFailure { android.widget.Toast.makeText(context, "导出失败：${it.message}", android.widget.Toast.LENGTH_SHORT).show() }
    }

    private fun buildPdf(context: Context, plan: PlanGoal, records: List<PlanCheckIn>): File {
        val exportDir = File(context.getExternalFilesDir("export") ?: context.filesDir, "").apply { mkdirs() }
        val safeName = plan.name.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
        val file = File(exportDir, "plan_${plan.id}_${System.currentTimeMillis()}_${safeName}.pdf")

        val pdf = PdfDocument()
        val header = listOf("日期", "数值", "单位", "备注")
        val rows = records.sortedBy { it.checkDate }.map { check ->
            listOf(
                DateUtils.format(check.checkDate),
                formatValue(check.value),
                plan.unit,
                check.note.ifBlank { "-" }
            )
        }

        val columnWidths = intArrayOf(120, 70, 55, 270) // 总和 = 515 = PAGE_WIDTH - MARGIN_LEFT - MARGIN_RIGHT
        val colCount = header.size

        // 表格宽度校验
        val totalColWidth = columnWidths.sum()
        val usableWidth = PAGE_WIDTH - MARGIN_LEFT - MARGIN_RIGHT
        require(totalColWidth == usableWidth.toInt()) {
            "列宽总和 $totalColWidth != 可用宽度 ${usableWidth.toInt()}"
        }

        // 画笔
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 10f
            typeface = Typeface.SANS_SERIF
            textAlign = Paint.Align.LEFT
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4A2E7A")
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.GRAY
            textSize = 10f
            typeface = Typeface.SANS_SERIF
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#AAAAAA")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val headerBgPaint = Paint().apply { color = Color.parseColor("#6B3FA0") }
        val altRowBgPaint = Paint().apply { color = Color.parseColor("#F5F0FA") }

        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()

        var page = pdf.startPage(pageInfo)
        var canvas: Canvas = page.canvas
        var currentY = MARGIN_TOP

        // 绘制标题（每页开头都要重画标题？这里只在第一页画一次，然后画表头）
        val title = "${plan.icon} ${plan.name} 打卡记录"

        fun newPage() {
            pdf.finishPage(page)
            page = pdf.startPage(pageInfo)
            canvas = page.canvas
            currentY = MARGIN_TOP
        }

        fun needPageBreak(requiredHeight: Float): Boolean {
            return currentY + requiredHeight > PAGE_HEIGHT - MARGIN_BOTTOM
        }

        // ===== 封面标题 =====
        canvas.drawText(title, MARGIN_LEFT, currentY, titlePaint)
        currentY += 26f
        val subtitle = "共 ${rows.size} 条记录 · 生成时间 ${DateUtils.formatDateTime(System.currentTimeMillis())}"
        canvas.drawText(subtitle, MARGIN_LEFT, currentY, subtitlePaint)
        currentY += 22f

        // ===== 表头 =====
        val headerRowHeight = 28f
        if (needPageBreak(headerRowHeight)) newPage()
        // 表头背景
        canvas.drawRect(
            MARGIN_LEFT, currentY,
            MARGIN_LEFT + usableWidth, currentY + headerRowHeight,
            headerBgPaint
        )
        // 表头文字
        var x = MARGIN_LEFT
        for (i in 0 until colCount) {
            canvas.drawText(header[i], x + 5f, currentY + 19f, headerPaint)
            x += columnWidths[i]
        }
        currentY += headerRowHeight

        // ===== 数据行 =====
        val maxCellLines = 4 // 每个单元格最多自动换 4 行，超出用 ... 截断
        for ((rowIndex, row) in rows.withIndex()) {
            // 测量本行实际高度（考虑自动换行）
            val rowHeights = IntArray(colCount)
            val lineBreaks = Array(colCount) { emptyList<String>() }
            for (c in 0 until colCount) {
                val lines = breakLines(row[c], columnWidths[c] - 10f, cellPaint)
                val cappedLines = lines.take(maxCellLines).toMutableList()
                if (lines.size > maxCellLines) cappedLines[maxCellLines - 1] = cappedLines.lastOrNull()?.let {
                    if (it.length > 2) it.dropLast(2) + "..." else it
                } ?: "..."
                lineBreaks[c] = cappedLines
                rowHeights[c] = cappedLines.size
            }
            val lineHeightPx = cellPaint.textSize * 1.3f
            val rowHeight = rowHeights.max() * lineHeightPx + 10f

            if (needPageBreak(rowHeight + 10f)) {
                // 换页后重画表头
                newPage()
                canvas.drawRect(
                    MARGIN_LEFT, currentY,
                    MARGIN_LEFT + usableWidth, currentY + headerRowHeight,
                    headerBgPaint
                )
                var hx = MARGIN_LEFT
                for (i in 0 until colCount) {
                    canvas.drawText(header[i], hx + 5f, currentY + 19f, headerPaint)
                    hx += columnWidths[i]
                }
                currentY += headerRowHeight
            }

            // 交替行背景
            if (rowIndex % 2 == 1) {
                canvas.drawRect(
                    MARGIN_LEFT, currentY,
                    MARGIN_LEFT + usableWidth, currentY + rowHeight,
                    altRowBgPaint
                )
            }

            // 绘制单元格文字
            x = MARGIN_LEFT
            for (c in 0 until colCount) {
                val textY = currentY + 14f
                val lines = lineBreaks[c]
                for ((li, line) in lines.withIndex()) {
                    canvas.drawText(line, x + 5f, textY + li * lineHeightPx, cellPaint)
                }
                x += columnWidths[c]
            }

            // 绘制边框
            val prevY = currentY
            val bottomY = currentY + rowHeight
            // 横线（本行底）
            canvas.drawLine(MARGIN_LEFT, bottomY, MARGIN_LEFT + usableWidth, bottomY, borderPaint)
            // 竖线
            var vx = MARGIN_LEFT
            for (c in 0..colCount) {
                canvas.drawLine(vx, prevY, vx, bottomY, borderPaint)
                if (c < colCount) vx += columnWidths[c]
            }

            currentY += rowHeight
        }

        pdf.finishPage(page)
        pdf.writeTo(FileOutputStream(file))
        pdf.close()

        return file
    }

    /** 根据可用宽度把一行文本拆成多行中文（按字符贪心切分） */
    private fun breakLines(text: String, maxWidth: Float, paint: Paint): List<String> {
        if (text.isBlank()) return listOf("")
        val out = mutableListOf<String>()
        var remaining = text
        while (remaining.isNotEmpty()) {
            var end = 1
            while (end < remaining.length) {
                val candidate = remaining.substring(0, end + 1)
                if (paint.measureText(candidate) > maxWidth) break
                end++
            }
            if (end == remaining.length) {
                out += remaining
                break
            } else {
                out += remaining.substring(0, end)
                remaining = remaining.substring(end)
            }
        }
        return out
    }

    private fun formatValue(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()
}
