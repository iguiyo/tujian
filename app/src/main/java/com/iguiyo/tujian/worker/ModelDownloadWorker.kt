package com.iguiyo.tujian.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.R
import com.iguiyo.tujian.ai.DownloadStatus
import com.iguiyo.tujian.ai.ModelDownloadManager
import com.iguiyo.tujian.data.db.entity.LocalModelInfo
import com.iguiyo.tujian.util.FileUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** 模型下载 Worker：支持断点续传、哈希校验、进度通知 */
class ModelDownloadWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    private val channelId = "model_download"

    override suspend fun doWork(): Result {
        val workName = inputData.getString("workName") ?: return Result.failure()
        val url = inputData.getString("url") ?: return Result.failure()
        val fileName = inputData.getString("fileName") ?: return Result.failure()
        val displayName = inputData.getString("displayName") ?: fileName
        val expectedSha = inputData.getString("sha256").orEmpty()
        val quantization = inputData.getString("quantization").orEmpty()
        val paramSize = inputData.getString("paramSize").orEmpty()
        val mmprojUrl = inputData.getString("mmprojUrl").orEmpty()
        val mmprojFile = inputData.getString("mmprojFile").orEmpty()

        android.util.Log.i("ModelDownloadWorker", "▶ 开始下载: $displayName")
        android.util.Log.i("ModelDownloadWorker", "  url=$url")
        android.util.Log.i("ModelDownloadWorker", "  fileName=$fileName")

        val dir = FileUtils.dir(applicationContext, FileUtils.DIR_MODELS)
        val target = File(dir, fileName)
        val part = File(dir, "$fileName.part")

        android.util.Log.i("ModelDownloadWorker", "  dir=${dir.absolutePath} exists=${dir.exists()}")
        if (!dir.exists()) {
            dir.mkdirs()
            android.util.Log.i("ModelDownloadWorker", "  mkdirs result=${dir.exists()}")
        }

        // 空间或权限不足时提前失败，避免下到一半才报错
        val free = FileUtils.availableBytes(applicationContext)
        if (!FileUtils.isWritable(dir)) {
            ModelDownloadManager.update(workName) {
                it.copy(
                    status = DownloadStatus.FAILED,
                    error = "模型目录不可写：${dir.absolutePath}（剩余 ${FileUtils.formatSize(free)}）"
                )
            }
            return Result.failure()
        }
        if (free in 1 until 100L * 1024 * 1024) {
            ModelDownloadManager.update(workName) {
                it.copy(
                    status = DownloadStatus.FAILED,
                    error = "存储空间不足：仅剩 ${FileUtils.formatSize(free)}，请清理后重试"
                )
            }
            return Result.failure()
        }

        if (target.exists() && target.length() > 0) {
            val modelId = saveModel(target, displayName, url, expectedSha, quantization, paramSize)
            ensureMmproj(modelId, mmprojUrl, mmprojFile, workName, displayName, canShowNotification = false)
            ModelDownloadManager.update(workName) {
                it.copy(
                    status = DownloadStatus.COMPLETED,
                    bytesDownloaded = target.length(),
                    totalBytes = target.length()
                )
            }
            return Result.success()
        }

        ModelDownloadManager.update(workName) { it.copy(status = DownloadStatus.RUNNING, error = null) }

        // 通知权限前置检查：Android 13+ 用户拒授权后直接 setForeground 会抛 SecurityException 导致闪退。
        // 无权限时降级为纯后台下载，WorkManager 任务仍可执行，只是没有前台通知。
        val canShowNotification = notificationAllowed()
        if (canShowNotification) runCatching { setForeground(createForegroundInfo(displayName, 0)) }

        return try {
            download(url, part, workName, displayName, canShowNotification)

            val actualSha = if (expectedSha.isNotBlank()) FileUtils.sha256(part) else null
            if (expectedSha.isNotBlank() && !actualSha.equals(expectedSha, ignoreCase = true)) {
                part.delete()
                throw IOException("哈希校验失败，文件可能不完整")
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                FileUtils.copyFile(part, target)
                part.delete()
            }
            val modelId = saveModel(target, displayName, url, expectedSha, quantization, paramSize)
            ensureMmproj(modelId, mmprojUrl, mmprojFile, workName, displayName, canShowNotification)
            ModelDownloadManager.update(workName) {
                it.copy(
                    status = DownloadStatus.COMPLETED,
                    bytesDownloaded = target.length(),
                    totalBytes = target.length()
                )
            }
            Result.success()
        } catch (e: CancellationException) {
            ModelDownloadManager.update(workName) { it.copy(status = DownloadStatus.PAUSED) }
            throw e
        } catch (e: Exception) {
            val reason = describe(e, url)
            android.util.Log.e("ModelDownloadWorker", "下载失败: $reason", e)
            ModelDownloadManager.update(workName) {
                it.copy(status = DownloadStatus.FAILED, error = reason)
            }
            Result.failure()
        }
    }

    /** 把常见异常翻译成用户能直接照做的提示，避免只看到「下载失败」四个字 */
    private fun describe(e: Exception, url: String): String {
        val host = runCatching { java.net.URL(url).host }.getOrNull() ?: url
        val raw = e.message.orEmpty()
        return when {
            e is java.net.UnknownHostException ->
                "无法解析域名 $host：当前网络可能被限制或 DNS 异常，请切换网络或改用「魔搭 / HF Mirror」源"
            e is java.net.SocketTimeoutException ->
                "连接 $host 超时：该源在当前网络不可达，请切换下载源后重试"
            e is javax.net.ssl.SSLException ->
                "与 $host 建立安全连接失败（$raw）：可能是证书劫持或代理问题，请换源重试"
            raw.contains("EACCES", true) || raw.contains("Permission denied", true) ->
                "写入模型目录失败：存储不可写或被系统限制（$raw）"
            raw.contains("ENOSPC", true) || raw.contains("No space left", true) ->
                "存储空间不足，无法保存模型文件"
            else -> "下载失败：${e.javaClass.simpleName}${if (raw.isBlank()) "" else " · $raw"}"
        }
    }

    private suspend fun saveModel(
        file: File,
        displayName: String,
        url: String,
        sha: String,
        quantization: String,
        paramSize: String
    ): Long? {
        val existing = withContext(Dispatchers.IO) {
            AppGraph.modelRepository.modelsSnapshot().firstOrNull { it.filePath == file.absolutePath }
        }
        if (existing != null) return existing.id
        return withContext(Dispatchers.IO) {
            AppGraph.modelRepository.add(
                LocalModelInfo(
                    displayName = displayName,
                    fileName = file.name,
                    filePath = file.absolutePath,
                    sizeBytes = file.length(),
                    sha256 = sha.takeIf { it.isNotBlank() },
                    sourceUrl = url,
                    quantization = quantization,
                    paramSize = paramSize,
                    verified = sha.isNotBlank()
                )
            )
        }
    }

    /**
     * 下载视觉模型的 mmproj 伴随文件并绑定到模型记录。
     * 失败不影响主模型：仅在 DownloadState 上留一条提示，用户可稍后在模型管理中手动指定。
     */
    private suspend fun ensureMmproj(
        modelId: Long?,
        mmprojUrl: String,
        mmprojFile: String,
        workName: String,
        displayName: String,
        canShowNotification: Boolean
    ) {
        if (modelId == null || mmprojUrl.isBlank() || mmprojFile.isBlank()) return
        runCatching {
            val dir = FileUtils.dir(applicationContext, FileUtils.DIR_MODELS)
            val target = File(dir, mmprojFile)
            if (!target.exists() || target.length() == 0L) {
                val part = File(dir, "$mmprojFile.part")
                download(mmprojUrl, part, workName, "$displayName · mmproj", canShowNotification)
                if (target.exists()) target.delete()
                if (!part.renameTo(target)) {
                    FileUtils.copyFile(part, target)
                    part.delete()
                }
            }
            withContext(Dispatchers.IO) {
                AppGraph.modelRepository.setMmproj(modelId, target.absolutePath)
            }
        }.onFailure { e ->
            // 暂停/取消不能被当成"mmproj 失败"，否则任务会被标成已完成且无法续传
            if (e is CancellationException) throw e
            ModelDownloadManager.update(workName) {
                it.copy(error = "mmproj 下载失败：${e.message}（主模型已完成，可在模型管理中手动指定 mmproj）")
            }
        }
    }

    private suspend fun download(
        url: String,
        part: File,
        workName: String,
        displayName: String,
        canShowNotification: Boolean
    ) {
        withContext(Dispatchers.IO) {
            var existing = if (part.exists()) part.length() else 0L
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000
                readTimeout = 30000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "TujianApp/1.0")
                if (existing > 0) setRequestProperty("Range", "bytes=$existing-")
            }
            connection.connect()
            val code = connection.responseCode
            val append = code == HttpURLConnection.HTTP_PARTIAL
            if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                connection.disconnect()
                // 404 基本都是仓库或文件名对不上，给出可操作提示，而不是只报 HTTP 码
                throw IOException(
                    when (code) {
                        404 -> "HTTP 404：仓库或文件名不存在，请在下载页用「从仓库获取文件列表」核对，或切换下载源"
                        401, 403 -> "HTTP $code：该仓库需要授权或未公开"
                        429 -> "HTTP 429：请求过于频繁，请稍后重试"
                        else -> "下载失败，HTTP $code"
                    }
                )
            }
            if (!append) {
                existing = 0L
                part.delete()
            }
            val contentLength = connection.contentLengthLong
            val total = if (contentLength > 0) existing + contentLength else -1L
            ModelDownloadManager.update(workName) {
                it.copy(bytesDownloaded = existing, totalBytes = total, status = DownloadStatus.RUNNING)
            }

            try {
                connection.inputStream.use { input ->
                    FileOutputStream(part, append).use { output ->
                        val buffer = ByteArray(128 * 1024)
                        var downloaded = existing
                        var lastUpdate = 0L
                        while (true) {
                            if (isStopped) throw CancellationException("用户暂停下载")
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastUpdate > 300) {
                                lastUpdate = now
                                ModelDownloadManager.update(workName) {
                                    it.copy(bytesDownloaded = downloaded)
                                }
                                setProgressAsync(
                                    workDataOf("downloaded" to downloaded, "total" to total)
                                )
                                if (canShowNotification) {
                                    val percent = if (total > 0) (downloaded * 100 / total).toInt() else 0
                                    runCatching { setForeground(createForegroundInfo(displayName, percent)) }
                                }
                            }
                        }
                        output.flush()
                    }
                }
            } finally {
                connection.disconnect()
            }
        }
    }

    /** Android 13+ 需要 POST_NOTIFICATIONS 动态权限，否则 startForeground 会抛 SecurityException */
    private fun notificationAllowed(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    private fun createForegroundInfo(displayName: String, percent: Int): ForegroundInfo {
        val manager =
            applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(channelId, "模型下载", NotificationManager.IMPORTANCE_LOW)
        )
        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("正在下载模型")
            .setContentText(displayName)
            .setProgress(100, percent, percent <= 0)
            .setOngoing(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(1001, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(1001, notification)
        }
    }
}
