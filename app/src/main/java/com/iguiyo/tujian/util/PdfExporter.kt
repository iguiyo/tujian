package com.iguiyo.tujian.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.iguiyo.tujian.data.db.entity.CategoryRecord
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
        val exportDir = ExportDirProvider.get(context)
        val safeName = plan.name.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
        val file = File(exportDir, "plan_${plan.id}_${System.currentTimeMillis()}_${safeName}.pdf")

        val pdf = PdfDocument()
        val header = listOf("日期", "数值", "单位", "媒体", "备注")
        val rows = records.sortedBy { it.checkDate }.map { check ->
            val media = listOfNotNull(
                check.imagePath?.takeIf { it.isNotBlank() }?.let { "图 1" },
                check.videoPath?.takeIf { it.isNotBlank() }?.let { "视频 1" }
            ).joinToString(" / ")
            listOf(
                DateUtils.format(check.checkDate),
                formatValue(check.value),
                plan.unit,
                media.ifBlank { "-" },
                check.note.ifBlank { "-" }
            )
        }
        drawTable(pdf, "${plan.icon} ${plan.name} 打卡记录", header, rows, intArrayOf(100, 60, 45, 220, 90))
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()
        return file
    }

    /** 图鉴栏目导出 PDF：逐字段展开成「字段名：值」 */
    fun exportGallery(
        context: Context,
        categoryName: String,
        fields: List<com.iguiyo.tujian.data.db.entity.TemplateField>,
        records: List<CategoryRecord>
    ): File {
        val exportDir = ExportDirProvider.get(context)
        val safeName = categoryName.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
        val file = File(exportDir, "gallery_${System.currentTimeMillis()}_${safeName}.pdf")

        val fieldNameById = fields.associate { it.id to it.name }
        val fieldUnitById = fields.associate { it.id to (it.unit ?: "") }
        val pdf = PdfDocument()
        val header = listOf("日期", "内容", "品质", "媒体", "备注")
        val rows = records.sortedBy { it.recordDate }.map { rec ->
            val content = rec.values.list.mapNotNull { v ->
                val name = fieldNameById[v.fieldId] ?: return@mapNotNull null
                when {
                    !v.text.isNullOrBlank() -> "$name：${v.text}"
                    v.number != null -> "$name：${formatValue(v.number)}${fieldUnitById[v.fieldId] ?: ""}"
                    !v.qualityLabel.isNullOrBlank() -> "$name：${v.qualityLabel}"
                    v.mediaPaths.isNotEmpty() -> "$name：${v.mediaPaths.size} 个文件"
                    else -> null
                }
            }.joinToString("；")
            val mediaCount = rec.values.list.sumOf { it.mediaPaths.size }
            listOf(
                DateUtils.format(rec.recordDate),
                content.ifBlank { "-" },
                rec.values.list.mapNotNull { it.qualityLabel }.joinToString(" / ").ifBlank { "-" },
                if (mediaCount > 0) "$mediaCount 个文件" else "-",
                rec.note.ifBlank { "-" }
            )
        }
        // 5 列表宽：日期 80 + 内容 230 + 品质 70 + 媒体 55 + 备注 80 = 515
        drawTable(pdf, "图鉴 · $categoryName · 记录", header, rows, intArrayOf(80, 230, 70, 55, 80))
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()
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

    private fun drawTable(
        pdf: PdfDocument,
        title: String,
        header: List<String>,
        rows: List<List<String>>,
        columnWidths: IntArray
    ) {
        val usableWidth = PAGE_WIDTH - MARGIN_LEFT - MARGIN_RIGHT
        val colCount = header.size
        require(columnWidths.sum() == usableWidth.toInt()) {
            "列宽总和 ${columnWidths.sum()} != 可用宽度 ${usableWidth.toInt()}"
        }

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

        fun newPage() {
            pdf.finishPage(page)
            page = pdf.startPage(pageInfo)
            canvas = page.canvas
            currentY = MARGIN_TOP
        }

        fun needPageBreak(requiredHeight: Float): Boolean {
            return currentY + requiredHeight > PAGE_HEIGHT - MARGIN_BOTTOM
        }

        canvas.drawText(title, MARGIN_LEFT, currentY, titlePaint)
        currentY += 26f
        val subtitle = "共 ${rows.size} 条记录 · 生成时间 ${DateUtils.formatDateTime(System.currentTimeMillis())}"
        canvas.drawText(subtitle, MARGIN_LEFT, currentY, subtitlePaint)
        currentY += 22f

        val headerRowHeight = 28f
        if (needPageBreak(headerRowHeight)) newPage()
        canvas.drawRect(MARGIN_LEFT, currentY, MARGIN_LEFT + usableWidth, currentY + headerRowHeight, headerBgPaint)
        var x = MARGIN_LEFT
        for (i in 0 until colCount) {
            canvas.drawText(header[i], x + 5f, currentY + 19f, headerPaint)
            x += columnWidths[i]
        }
        currentY += headerRowHeight

        val maxCellLines = 4
        for ((rowIndex, row) in rows.withIndex()) {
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
                newPage()
                canvas.drawRect(MARGIN_LEFT, currentY, MARGIN_LEFT + usableWidth, currentY + headerRowHeight, headerBgPaint)
                var hx = MARGIN_LEFT
                for (i in 0 until colCount) {
                    canvas.drawText(header[i], hx + 5f, currentY + 19f, headerPaint)
                    hx += columnWidths[i]
                }
                currentY += headerRowHeight
            }

            if (rowIndex % 2 == 1) {
                canvas.drawRect(MARGIN_LEFT, currentY, MARGIN_LEFT + usableWidth, currentY + rowHeight, altRowBgPaint)
            }

            x = MARGIN_LEFT
            for (c in 0 until colCount) {
                val textY = currentY + 14f
                val lines = lineBreaks[c]
                for ((li, line) in lines.withIndex()) {
                    canvas.drawText(line, x + 5f, textY + li * lineHeightPx, cellPaint)
                }
                x += columnWidths[c]
            }

            val prevY = currentY
            val bottomY = currentY + rowHeight
            canvas.drawLine(MARGIN_LEFT, bottomY, MARGIN_LEFT + usableWidth, bottomY, borderPaint)
            var vx = MARGIN_LEFT
            for (c in 0..colCount) {
                canvas.drawLine(vx, prevY, vx, bottomY, borderPaint)
                if (c < colCount) vx += columnWidths[c]
            }
            currentY += rowHeight
        }

        pdf.finishPage(page)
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
