package com.iguiyo.tujian.util

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/** 音频录制：保存到 App 私有目录，返回相对路径 */
class AudioRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var targetFile: File? = null
    private var started = false

    val isRecording: Boolean get() = started

    fun start(): Boolean {
        if (started) return true
        return runCatching {
            val file = FileUtils.newFile(context, FileUtils.DIR_AUDIO, "m4a")
            @Suppress("DEPRECATION")
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                MediaRecorder()
            }
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(44100)
            r.setAudioEncodingBitRate(96000)
            r.setOutputFile(file.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            targetFile = file
            started = true
            true
        }.getOrDefault(false)
    }

    /** 结束录音并返回相对路径，失败返回 null */
    fun stop(): String? {
        if (!started) return null
        started = false
        val file = targetFile
        val ok = runCatching {
            recorder?.stop()
            true
        }.getOrDefault(false)
        runCatching { recorder?.release() }
        recorder = null
        targetFile = null
        return if (ok && file != null && file.exists() && file.length() > 0) {
            FileUtils.relativeOf(context, file)
        } else {
            file?.delete()
            null
        }
    }

    fun cancel() {
        if (!started) return
        started = false
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        targetFile?.delete()
        targetFile = null
    }
}
