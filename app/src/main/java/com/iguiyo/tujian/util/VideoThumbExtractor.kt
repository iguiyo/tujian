package com.iguiyo.tujian.util

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.Log
import java.io.File

/**
 * 视频缩略图抽取：用 MediaMetadataRetriever.getFrameAtTime 抽第 1 帧
 * 存入 DIR_COVERS 目录，同名约定 "xxx.mp4" → "xxx.jpg"
 * 视频展示时找同目录下 .jpg 存在就用它做封面，不存在就兜底灰框
 */
object VideoThumbExtractor {

    private const val TAG = "VideoThumbExtractor"

    /** 从媒体目录下某视频抽帧，返回相对封面路径（可能为 null） */
    fun extract(context: Context, videoRelativePath: String): String? {
        val videoFile = FileUtils.resolve(context, videoRelativePath)
        if (!videoFile.exists()) return null

        // 约定：xxx.mp4 → xxx.jpg
        val thumbRel = videoRelativePath.substringBeforeLast('.') + ".jpg"
        val thumbFile = FileUtils.resolve(context, thumbRel)
        if (thumbFile.exists() && thumbFile.length() > 1024) {
            return thumbRel // 已抽过
        }

        val retriever = MediaMetadataRetriever()
        var bmp: Bitmap? = null
        return runCatching {
            retriever.setDataSource(videoFile.absolutePath)
            // OPTION_CLOSEST_SYNC 在第一个关键帧附近抽，速度快
            bmp = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            val b = bmp ?: return null
            // 压缩到 max 512px，JPEG 85% 质量
            val scale = 512f / maxOf(b.width, b.height)
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(b, (b.width * scale).toInt(), (b.height * scale).toInt(), true)
            } else b
            File(thumbFile.parentFile ?: return null, thumbFile.name).let { f ->
                if (!f.parentFile.exists()) f.parentFile.mkdirs()
                f.outputStream().use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
                }
            }
            thumbRel
        }.onFailure { Log.w(TAG, "extract failed: ${it.message}") }
            .getOrNull()
            .also {
                bmp?.recycle()
                retriever.release()
            }
    }

    /** 视频文件 → 封面文件存在就返回封面 File，不存在返回 null */
    fun thumbFile(context: Context, videoRelativePath: String): File? {
        val thumbRel = videoRelativePath.substringBeforeLast('.') + ".jpg"
        val f = FileUtils.resolve(context, thumbRel)
        return if (f.exists()) f else null
    }
}
