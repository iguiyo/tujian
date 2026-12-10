package com.iguiyo.tujian.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** App 私有目录文件管理：媒体、模型、备份均落盘在应用专属目录，只保存相对路径 */
object FileUtils {

    const val DIR_IMAGES = "media/images"
    const val DIR_AUDIO = "media/audio"
    const val DIR_VIDEO = "media/video"
    const val DIR_COVERS = "media/covers"
    const val DIR_MODELS = "models"
    const val DIR_BACKUP = "backup"
    const val DIR_CACHE = "cache"

    /** 私有根目录：优先使用应用专属外部目录（容量大且无需权限），否则用内部目录 */
    fun root(context: Context): File {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun dir(context: Context, relativeDir: String): File {
        val f = File(root(context), relativeDir)
        if (!f.exists()) f.mkdirs()
        return f
    }

    fun resolve(context: Context, relativePath: String): File = File(root(context), relativePath)

    fun relativeOf(context: Context, file: File): String =
        file.absolutePath.removePrefix(root(context).absolutePath + File.separator)

    fun newFile(context: Context, relativeDir: String, ext: String): File {
        val name = "f_${System.currentTimeMillis()}_${(1000..9999).random()}.$ext"
        return File(dir(context, relativeDir), name)
    }

    /** 从相册/系统选择器拷贝到私有目录，返回相对路径 */
    fun copyUri(context: Context, uri: Uri, relativeDir: String, ext: String): String? {
        return runCatching {
            val target = newFile(context, relativeDir, ext)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            } ?: return null
            relativeOf(context, target)
        }.getOrNull()
    }

    fun displayName(context: Context, uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull() ?: uri.lastPathSegment ?: "unknown"
    }

    fun delete(context: Context, relativePath: String?) {
        if (relativePath.isNullOrBlank()) return
        runCatching { resolve(context, relativePath).delete() }
    }

    fun deleteAll(context: Context, relativeDir: String) {
        runCatching { dir(context, relativeDir).deleteRecursively() }
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format("%.1f MB", mb)
        return String.format("%.2f GB", mb / 1024.0)
    }

    fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun sha256(file: File): String? {
        if (!file.exists()) return null
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    /** 打包目录/文件到 zip */
    fun zip(output: File, entries: Map<String, File>) {
        ZipOutputStream(FileOutputStream(output).buffered()).use { zos ->
            entries.forEach { (name, file) ->
                if (file.isDirectory) {
                    file.walkTopDown().filter { it.isFile }.forEach { f ->
                        val entryName = "$name/" + f.relativeTo(file).path.replace('\\', '/')
                        zos.putNextEntry(ZipEntry(entryName))
                        FileInputStream(f).use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                } else if (file.isFile) {
                    zos.putNextEntry(ZipEntry(name))
                    FileInputStream(file).use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        }
    }

    /** 解压 zip 到目标目录，返回解压出的文件数 */
    fun unzip(zipFile: File, targetDir: File): Int {
        if (targetDir.exists()) targetDir.deleteRecursively()
        targetDir.mkdirs()
        var count = 0
        ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                val safeName = entry.name.replace("..", "").trimStart('/', '\\')
                val outFile = File(targetDir, safeName)
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { zis.copyTo(it) }
                    count++
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return count
    }

    fun copyFile(src: File, dst: File) {
        dst.parentFile?.mkdirs()
        FileInputStream(src).use { input ->
            FileOutputStream(dst).use { output -> input.copyTo(output) }
        }
    }

    fun copyDir(src: File, dst: File) {
        if (!src.exists()) return
        dst.mkdirs()
        src.listFiles()?.forEach { child ->
            val target = File(dst, child.name)
            if (child.isDirectory) copyDir(child, target) else copyFile(child, target)
        }
    }
}
