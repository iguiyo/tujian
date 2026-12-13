package com.iguiyo.tujian.util

import android.content.Context
import android.content.Intent
import android.os.Environment
import androidx.core.content.FileProvider
import com.iguiyo.tujian.data.db.entity.CategoryRecord
import com.iguiyo.tujian.data.db.entity.PlanCheckIn
import com.iguiyo.tujian.data.db.entity.PlanGoal
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** 统一导出目录：优先公共 Documents/图鉴导出；不可写时退回应用私有目录，保证导出不失败 */
object ExportDirProvider {
    fun get(context: Context): File {
        val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            ?: context.getExternalFilesDir(null) ?: context.filesDir
        val dir = File(publicDir, "图鉴导出")
        if (!dir.exists()) dir.mkdirs()
        if (dir.isDirectory && FileUtils.isWritable(dir)) return dir
        val fallback = File(context.getExternalFilesDir(null) ?: context.filesDir, "图鉴导出")
        if (!fallback.exists()) fallback.mkdirs()
        return fallback
    }
}

/**
 * 导出为真正的 Word 文档（.docx，OOXML）。
 * 零依赖：用 java.util.zip 手工写入最小 OOXML 包，
 * Word / WPS / Google Docs 都能正常打开并保留表格样式。
 */
object WordExporter {

    private const val AUTHORITY_SUFFIX = ".fileprovider"

    // 文档正文可用宽度（A4 纸张，左右各 1440 twips 页边距）
    private const val A4_WIDTH_TWIPS = 11906
    private const val A4_HEIGHT_TWIPS = 16838

    fun export(context: Context, plan: PlanGoal, records: List<PlanCheckIn>): File {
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
        val title = "${plan.icon} ${plan.name} 打卡记录"
        val safeName = plan.name.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
        val file = File(ExportDirProvider.get(context), "plan_${plan.id}_${System.currentTimeMillis()}_${safeName}.docx")
        writeDocx(file, buildDocument(title, header, rows, intArrayOf(1800, 1200, 800, 4000, 1226)))
        return file
    }

    /** 图鉴栏目导出：逐字段展开成「字段名：值」，不再只保留主字段 */
    fun exportGallery(
        context: Context,
        categoryName: String,
        fields: List<com.iguiyo.tujian.data.db.entity.TemplateField>,
        records: List<CategoryRecord>
    ): File {
        val fieldNameById = fields.associate { it.id to it.name }
        val fieldUnitById = fields.associate { it.id to (it.unit ?: "") }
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
            val quality = rec.values.list.mapNotNull { it.qualityLabel }.joinToString(" / ")
            val mediaCount = rec.values.list.sumOf { it.mediaPaths.size }
            val mediaLabel = if (mediaCount > 0) "$mediaCount 个文件" else ""
            listOf(
                DateUtils.format(rec.recordDate),
                content,
                quality,
                mediaLabel,
                rec.note
            )
        }
        val title = "图鉴 · $categoryName · 记录"
        val safeName = categoryName.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
        val file = File(ExportDirProvider.get(context), "gallery_${System.currentTimeMillis()}_${safeName}.docx")
        writeDocx(file, buildDocument(title, header, rows, intArrayOf(1500, 3300, 1200, 900, 2126)))
        return file
    }

    /** 预览用：从 docx 包里的 word/document.xml 抽出纯文本 */
    fun extractText(file: File): String {
        val xml = runCatching {
            ZipFile(file).use { zip ->
                val entry = zip.getEntry("word/document.xml") ?: return@use null
                zip.getInputStream(entry).bufferedReader().use { it.readText() }
            }
        }.getOrNull() ?: return "（无法解析该 Word 文件）"
        return xml
            .replace("</w:p>", "\n")
            .replace("<w:br/>", "\n")
            .replace("<w:tab/>", "\t")
            .replace("<[^>]+>".toRegex(), "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("\n{3,}".toRegex(), "\n\n")
            .trim()
            .ifBlank { "（文档没有可预览的文字内容）" }
    }

    /** 调起系统分享，让用户选 Word / WPS 打开 */
    fun share(context: Context, file: File) {        runCatching {
            val authority = context.packageName + AUTHORITY_SUFFIX
            val uri = FileProvider.getUriForFile(context, authority, file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "用 Word / WPS 打开"))
        }.onFailure { android.widget.Toast.makeText(context, "导出失败：${it.message}", android.widget.Toast.LENGTH_SHORT).show() }
    }

    // ==================== OOXML 组装 ====================

    private fun buildDocument(
        title: String,
        header: List<String>,
        rows: List<List<String>>,
        columnWidths: IntArray
    ): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        sb.append("<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">")
        sb.append("<w:body>")

        // 标题
        sb.append(paragraph(run(title, bold = true, color = "4A2E7A", sizeHalf = 36)))
        // 副标题
        val subtitle = "共 ${rows.size} 条记录 · 生成时间 ${DateUtils.formatDateTime(System.currentTimeMillis())}"
        sb.append(paragraph(run(subtitle, bold = false, color = "666666", sizeHalf = 20)))

        // 表格
        sb.append("<w:tbl>")
        sb.append("<w:tblPr>")
        sb.append("<w:tblW w:w=\"0\" w:type=\"auto\"/>")
        sb.append("<w:tblBorders>")
        listOf("top", "left", "bottom", "right", "insideH", "insideV").forEach { edge ->
            sb.append("<w:$edge w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"AAAAAA\"/>")
        }
        sb.append("</w:tblBorders>")
        sb.append("</w:tblPr>")

        // 列宽
        sb.append("<w:tblGrid>")
        columnWidths.forEach { w -> sb.append("<w:gridCol w:w=\"$w\"/>") }
        sb.append("</w:tblGrid>")

        // 表头
        sb.append("<w:tr><w:trPr><w:tblHeader/></w:trPr>")
        header.forEachIndexed { i, h ->
            sb.append(cell(h, columnWidths[i], bold = true, color = "FFFFFF", fill = "6B3FA0"))
        }
        sb.append("</w:tr>")

        // 数据行
        rows.forEachIndexed { idx, row ->
            val fill = if (idx % 2 == 1) "F5F0FA" else null
            sb.append("<w:tr>")
            row.forEachIndexed { i, value ->
                sb.append(cell(value, columnWidths[i], bold = false, color = null, fill = fill))
            }
            sb.append("</w:tr>")
        }
        sb.append("</w:tbl>")

        // 页面设置（A4 + 页边距）
        sb.append("<w:sectPr>")
        sb.append("<w:pgSz w:w=\"$A4_WIDTH_TWIPS\" w:h=\"$A4_HEIGHT_TWIPS\"/>")
        sb.append("<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"720\" w:footer=\"720\" w:gutter=\"0\"/>")
        sb.append("</w:sectPr>")

        sb.append("</w:body></w:document>")
        return sb.toString()
    }

    private fun cell(text: String, width: Int, bold: Boolean, color: String?, fill: String?): String {
        val shd = if (fill != null) "<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"$fill\"/>" else ""
        return "<w:tc><w:tcPr><w:tcW w:w=\"$width\" w:type=\"dxa\"/>$shd</w:tcPr>" +
                paragraph(run(text, bold, color, sizeHalf = null)) +
                "</w:tc>"
    }

    private fun paragraph(runs: String): String = "<w:p>$runs</w:p>"

    /** 生成一个或多个 run；换行用 <w:br/> 表示 */
    private fun run(text: String, bold: Boolean, color: String?, sizeHalf: Int?): String {
        val parts = text.split('\n')
        val sb = StringBuilder()
        parts.forEachIndexed { i, part ->
            if (i > 0) sb.append("<w:r><w:br/></w:r>")
            sb.append("<w:r><w:rPr>")
            if (bold) sb.append("<w:b/><w:bCs/>")
            if (color != null) sb.append("<w:color w:val=\"$color\"/>")
            if (sizeHalf != null) sb.append("<w:sz w:val=\"$sizeHalf\"/><w:szCs w:val=\"$sizeHalf\"/>")
            sb.append("</w:rPr>")
            sb.append("<w:t xml:space=\"preserve\">${escapeXml(part)}</w:t>")
            sb.append("</w:r>")
        }
        return sb.toString()
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun writeDocx(file: File, documentXml: String) {
        ZipOutputStream(BufferedOutputStream(FileOutputStream(file))).use { zip ->
            fun put(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("[Content_Types].xml", CONTENT_TYPES)
            put("_rels/.rels", RELS)
            put("word/document.xml", documentXml)
        }
    }

    private const val CONTENT_TYPES =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
            "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
            "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
            "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>" +
            "</Types>"

    private const val RELS =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>" +
            "</Relationships>"

    private fun formatValue(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()
}
