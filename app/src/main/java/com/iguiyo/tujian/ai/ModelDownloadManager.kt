package com.iguiyo.tujian.ai

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.iguiyo.tujian.worker.ModelDownloadWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class DownloadStatus { QUEUED, RUNNING, PAUSED, COMPLETED, FAILED }

data class DownloadState(
    val workName: String,
    val displayName: String,
    val url: String,
    val fileName: String,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val error: String? = null,
    /** 视觉模型的 mmproj 伴随文件（可选，断点续传时保留） */
    val mmprojUrl: String = "",
    val mmprojFile: String = "",
    /** 断点续传时透传：否则"继续"后哈希校验被跳过、量化/参数量被写成空 */
    val sha256: String? = null,
    val quantization: String = "",
    val paramSize: String = ""
) {
    val progress: Float
        get() = if (totalBytes > 0) (bytesDownloaded.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
}

/**
 * 模型下载调度中心（内存态进度 + WorkManager 后台任务，支持进度、暂停、继续、取消）。
 */
object ModelDownloadManager {

    private val _states = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val states: StateFlow<Map<String, DownloadState>> = _states.asStateFlow()

    fun workNameFor(fileName: String): String = "model_download_${fileName.hashCode()}"

    fun start(
        context: Context,
        source: ModelSource,
        repoOrUrl: String,
        fileName: String,
        displayName: String,
        sha256: String?,
        quantization: String,
        paramSize: String,
        mmprojFile: String = ""
    ): String {
        val url = source.resolveUrl(repoOrUrl, fileName)
        val mmprojUrl = if (mmprojFile.isNotBlank()) source.resolveUrl(repoOrUrl, mmprojFile) else ""
        enqueue(context, url, fileName, displayName, sha256, quantization, paramSize, mmprojUrl, mmprojFile)
        return workNameFor(fileName)
    }

    /** 直接使用直链下载（也用于继续下载） */
    fun enqueue(
        context: Context,
        url: String,
        fileName: String,
        displayName: String,
        sha256: String?,
        quantization: String,
        paramSize: String,
        mmprojUrl: String = "",
        mmprojFile: String = ""
    ): String {
        val workName = workNameFor(fileName)
        _states.value = _states.value + (workName to DownloadState(
            workName = workName,
            displayName = displayName.ifBlank { fileName },
            url = url,
            fileName = fileName,
            status = DownloadStatus.QUEUED,
            mmprojUrl = mmprojUrl,
            mmprojFile = mmprojFile,
            sha256 = sha256,
            quantization = quantization,
            paramSize = paramSize
        ))
        val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
            .setInputData(
                workDataOf(
                    "workName" to workName,
                    "url" to url,
                    "fileName" to fileName,
                    "displayName" to displayName.ifBlank { fileName },
                    "sha256" to (sha256 ?: ""),
                    "quantization" to quantization,
                    "paramSize" to paramSize,
                    "mmprojUrl" to mmprojUrl,
                    "mmprojFile" to mmprojFile
                )
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            workName,
            ExistingWorkPolicy.REPLACE,
            request
        )
        return workName
    }

    /** 暂停：取消任务，保留已下载分片，便于继续 */
    fun pause(context: Context, workName: String) {
        WorkManager.getInstance(context).cancelUniqueWork(workName)
        update(workName) { it.copy(status = DownloadStatus.PAUSED) }
    }

    /** 取消：取消任务并删除分片 */
    fun cancel(context: Context, workName: String, partFile: java.io.File?) {
        WorkManager.getInstance(context).cancelUniqueWork(workName)
        runCatching { partFile?.delete() }
        _states.value = _states.value - workName
    }

    fun remove(workName: String) {
        _states.value = _states.value - workName
    }

    fun update(workName: String, transform: (DownloadState) -> DownloadState) {
        val current = _states.value[workName] ?: return
        _states.value = _states.value + (workName to transform(current))
    }
}
