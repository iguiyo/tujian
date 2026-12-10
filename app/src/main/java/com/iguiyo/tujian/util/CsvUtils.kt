package com.iguiyo.tujian.util

/** CSV 导出工具（带 UTF-8 BOM，Excel 打开不乱码） */
object CsvUtils {

    private fun escape(value: String): String {
        val needQuote = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        val escaped = value.replace("\"", "\"\"")
        return if (needQuote) "\"$escaped\"" else escaped
    }

    fun build(header: List<String>, rows: List<List<String>>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(header.joinToString(",") { escape(it) }).append("\r\n")
        rows.forEach { row ->
            sb.append(row.joinToString(",") { escape(it) }).append("\r\n")
        }
        return sb.toString()
    }
}
