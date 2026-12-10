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

        if (target.exists() && target.length() > 0) {
            saveModel(target, displayName, url, expectedSha, quantization, paramSize)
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
            saveModel(target, displayName, url, expectedSha, quantization, paramSize)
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
            ModelDownloadManager.update(workName) {
                it.copy(status = DownloadStatus.FAILED, error = e.message ?: "下载失败")
            }
            Result.failure()
        }
    }

    private suspend fun saveModel(
        file: File,
        displayName: String,
        url: String,
        sha: String,
        quantization: String,
        paramSize: String
    ) {
        val existing = withContext(Dispatchers.IO) {
            AppGraph.modelRepository.modelsSnapshot().firstOrNull { it.filePath == file.absolutePath }
        }
        if (existing == null) {
            withContext(Dispatchers.IO) {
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
                throw IOException("下载失败，HTTP $code")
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
