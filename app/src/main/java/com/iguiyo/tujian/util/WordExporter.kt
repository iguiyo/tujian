package com.iguiyo.tujian.util

import android.content.Context
import android.content.Intent
import android.os.Environment
import androidx.core.content.FileProvider
import com.iguiyo.tujian.data.db.entity.CategoryRecord
import com.iguiyo.tujian.data.db.entity.PlanCheckIn
import com.iguiyo.tujian.data.db.entity.PlanGoal
import java.io.File

/** 统一导出目录：公共 Documents/图鉴导出，用户在文件管理器里可直接看到 */
object ExportDirProvider {
    fun get(context: Context): File {
        val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            ?: context.getExternalFilesDir(null) ?: context.filesDir
        val dir = File(publicDir, "图鉴导出")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }
}

/**
 * 导出打卡记录为 HTML 文件（Microsoft Word / WPS 可完美打开）。
 * 零依赖：纯手写 HTML + UTF-8 BOM，解决中文乱码。
 */
object WordExporter {

    private const val AUTHORITY_SUFFIX = ".fileprovider"

    fun export(context: Context, plan: PlanGoal, records: List<PlanCheckIn>): File {
        val header = listOf("日期", "数值", "单位", "备注")
        val rows = records.sortedBy { it.checkDate }.map { check ->
            listOf(
                DateUtils.format(check.checkDate),
                formatValue(check.value),
                plan.unit,
                check.note
            )
        }
        val title = "${plan.icon} ${plan.name} 打卡记录"
        val html = buildHtml(title, header, rows)

        val exportDir = ExportDirProvider.get(context)
        val safeName = plan.name.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
        val file = File(exportDir, "plan_${plan.id}_${System.currentTimeMillis()}_${safeName}.html")
        file.writeText(html, Charsets.UTF_8)
        return file
    }

    /** 图鉴栏目导出：把字段值展开成行 */
    fun exportGallery(context: Context, categoryName: String, records: List<CategoryRecord>): File {
        val header = listOf("日期", "感想/主字段", "品质", "媒体", "备注")
        val rows = records.sortedBy { it.recordDate }.map { rec ->
            val primaryText = rec.values.list.firstOrNull()?.text ?: ""
            val quality = rec.values.list.mapNotNull { it.qualityLabel }.joinToString(" / ")
            val mediaCount = rec.values.list.sumOf { it.mediaPaths.size }
            val mediaLabel = if (mediaCount > 0) "$mediaCount 个文件" else ""
            listOf(
                DateUtils.format(rec.recordDate),
                primaryText,
                quality,
                mediaLabel,
                rec.note
            )
        }
        val title = "图鉴 · $categoryName · 记录"
        val html = buildHtml(title, header, rows)

        val exportDir = ExportDirProvider.get(context)
        val safeName = categoryName.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
        val file = File(exportDir, "gallery_${System.currentTimeMillis()}_${safeName}.html")
        file.writeText(html, Charsets.UTF_8)
        return file
    }

    /** 调起系统分享，让用户选 Word / WPS 打开 */
    fun share(context: Context, file: File) {
        runCatching {
            val authority = context.packageName + AUTHORITY_SUFFIX
            val uri = FileProvider.getUriForFile(context, authority, file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/html"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "用 Word / WPS 打开"))
        }.onFailure { android.widget.Toast.makeText(context, "导出失败：${it.message}", android.widget.Toast.LENGTH_SHORT).show() }
    }

    private fun buildHtml(title: String, header: List<String>, rows: List<List<String>>): String {
        val sb = StringBuilder()
        // UTF-8 BOM
        sb.append('\uFEFF')
        sb.append("<!-- 可用 Microsoft Word / WPS 打开此文件 -->\n")
        sb.append("<!DOCTYPE html>\n<html lang=\"zh-CN\">\n<head>\n")
        sb.append("<meta charset=\"UTF-8\">\n")
        sb.append("<title>${escapeHtml(title)}</title>\n")
        sb.append("</head>\n<body style=\"font-family: 'Microsoft YaHei', sans-serif; padding: 24px;\">\n")
        sb.append("<h2 style=\"color:#4A2E7A;\">${escapeHtml(title)}</h2>\n")
        sb.append("<p style=\"color:#666;\">共 ${rows.size} 条记录 · 生成时间 ${escapeHtml(DateUtils.formatDateTime(System.currentTimeMillis()))}</p>\n")
        sb.append(
            "<table border=\"1\" cellpadding=\"6\" cellspacing=\"0\" " +
                "style=\"border-collapse:collapse;font-family:sans-serif;min-width:480px;\">\n"
        )
        sb.append("<thead><tr style=\"background:#6B3FA0;color:#FFFFFF;\">")
        header.forEach { h -> sb.append("<th>${escapeHtml(h)}</th>") }
        sb.append("</tr></thead>\n<tbody>\n")
        rows.forEachIndexed { idx, row ->
            val bg = if (idx % 2 == 0) "#FFFFFF" else "#F5F0FA"
            sb.append("<tr style=\"background:$bg;\">")
            row.forEach { cell -> sb.append("<td>${escapeHtml(cell)}</td>") }
            sb.append("</tr>\n")
        }
        sb.append("</tbody>\n</table>\n</body>\n</html>")
        return sb.toString()
    }

    private fun escapeHtml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("\n", "<br/>")

    private fun formatValue(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()
}
