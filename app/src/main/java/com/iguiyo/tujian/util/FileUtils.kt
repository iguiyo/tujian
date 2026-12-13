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

    /** 已完成可写性探测的根目录缓存，避免每次读写都做一次探针写入 */
    @Volatile
    private var cachedRoot: File? = null

    /**
     * 私有根目录：优先使用应用专属外部目录（容量大且无需权限），否则用内部目录。
     * 外部目录「存在但不可写」的情况真实存在（存储被卸载、被系统限制、空间写满），
     * 之前只判断 exists()，会导致图片/视频导入与模型下载同时静默失败，这里加写入探针兜底。
     */
    fun root(context: Context): File {
        cachedRoot?.let { if (it.exists()) return it }
        val app = context.applicationContext
        val external = app.getExternalFilesDir(null)
        val dir = when {
            external != null && isWritable(external) -> external
            isWritable(app.filesDir) -> app.filesDir
            else -> external ?: app.filesDir
        }
        if (!dir.exists()) dir.mkdirs()
        cachedRoot = dir
        return dir
    }

    /**
     * 真实写一个探针文件，确认目录可写。
     * 不能用 `File.canWrite()`：Android 11+ 的 FUSE 存储上它对可写目录也会返回 false，
     * 会让「目录明明能写」被误判成不可写。
     */
    fun isWritable(dir: File): Boolean {
        if (!dir.exists() && !dir.mkdirs()) return false
        return runCatching {
            val probe = File(dir, ".rw_probe_${System.currentTimeMillis()}")
            probe.writeText("ok")
            probe.delete()
            true
        }.getOrDefault(false)
    }

    /** 当前根目录剩余可用空间（字节），用于提前提示「存储空间不足」 */
    fun availableBytes(context: Context): Long =
        runCatching { root(context).usableSpace }.getOrDefault(0L)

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
    fun copyUri(context: Context, uri: Uri, relativeDir: String, ext: String): String? =
        runCatching { copyUriOrThrow(context, uri, relativeDir, ext) }.getOrNull()

    /** 与 copyUri 相同，但失败时抛出带原因异常，供界面直接展示给用户 */
    fun copyUriOrThrow(context: Context, uri: Uri, relativeDir: String, ext: String): String {
        val target = newFile(context, relativeDir, ext)
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("无法读取所选文件（系统未提供内容流）")
        try {
            input.use { source ->
                FileOutputStream(target).use { output -> source.copyTo(output) }
            }
        } catch (e: Exception) {
            runCatching { target.delete() }
            throw IllegalStateException(e.message ?: "写入文件失败", e)
        }
        if (target.length() == 0L) {
            runCatching { target.delete() }
            throw IllegalStateException("所选文件内容为空")
        }
        return relativeOf(context, target)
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
