package com.iguiyo.tujian.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/** 图片工具：采样解码、裁剪、压缩、缩略图缓存 */
object ImageUtils {

    data class Ratio(val label: String, val width: Float, val height: Float)

    val ratios = listOf(
        Ratio("1:1", 1f, 1f),
        Ratio("4:3", 4f, 3f),
        Ratio("3:4", 3f, 4f),
        Ratio("16:9", 16f, 9f),
        Ratio("原图", 0f, 0f)
    )

    fun ratioOf(label: String?): Ratio = ratios.firstOrNull { it.label == label } ?: ratios.first()

    /** 按目标尺寸采样解码，避免大图 OOM */
    fun decodeSampled(file: File, reqSize: Int): Bitmap? {
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > reqSize * 2 && bounds.outHeight / sample > reqSize * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    fun decodeSampled(context: Context, uri: Uri, reqSize: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > reqSize * 2 && bounds.outHeight / sample > reqSize * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        }.getOrNull()
    }

    /** 居中裁剪为指定比例（原图比例时直接返回） */
    fun centerCrop(bitmap: Bitmap, ratio: Ratio): Bitmap {
        if (ratio.width <= 0f || ratio.height <= 0f) return bitmap
        val targetRatio = ratio.width / ratio.height
        val currentRatio = bitmap.width.toFloat() / bitmap.height.toFloat()
        if (Math.abs(targetRatio - currentRatio) < 0.01f) return bitmap
        return if (currentRatio > targetRatio) {
            val newWidth = (bitmap.height * targetRatio).toInt().coerceIn(1, bitmap.width)
            Bitmap.createBitmap(
                bitmap,
                (bitmap.width - newWidth) / 2,
                0,
                newWidth,
                bitmap.height
            )
        } else {
            val newHeight = (bitmap.width / targetRatio).toInt().coerceIn(1, bitmap.height)
            Bitmap.createBitmap(
                bitmap,
                0,
                (bitmap.height - newHeight) / 2,
                bitmap.width,
                newHeight
            )
        }
    }

    fun scaleDown(bitmap: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= maxDim) return bitmap
        val scale = maxDim.toFloat() / maxSide
        val matrix = Matrix().apply { postScale(scale, scale) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    fun saveJpeg(file: File, bitmap: Bitmap, quality: Int = 88): Boolean {
        file.parentFile?.mkdirs()
        return runCatching {
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
            true
        }.getOrDefault(false)
    }

    /** 从相册导入图片：解码 -> 裁剪 -> 压缩 -> 保存到私有目录，返回相对路径 */
    fun importImage(
        context: Context,
        uri: Uri,
        relativeDir: String,
        ratioLabel: String?,
        maxDim: Int = 1600,
        quality: Int = 88
    ): String? {
        return runCatching {
            val source = decodeSampled(context, uri, maxDim) ?: return null
            val cropped = centerCrop(source, ratioOf(ratioLabel))
            val scaled = scaleDown(cropped, maxDim)
            val target = FileUtils.newFile(context, relativeDir, "jpg")
            if (!saveJpeg(target, scaled, quality)) return null
            FileUtils.relativeOf(context, target)
        }.getOrNull()
    }

    /** 缩略图（带磁盘缓存），用于列表快速展示
     *  - 图片：BitmapFactory 采样解码
     *  - 视频：MediaMetadataRetriever 抽首帧（旧数据没存封面的兜底）
     */
    fun thumbnail(context: Context, relativePath: String?, maxDim: Int = 480): Bitmap? {
        if (relativePath.isNullOrBlank()) return null
        val sourceFile = FileUtils.resolve(context, relativePath)
        if (!sourceFile.exists()) return null

        val cacheDir = File(context.cacheDir, "thumbs")
        if (!cacheDir.exists()) cacheDir.mkdirs()
        val key = Integer.toHexString(relativePath.hashCode()) + "_$maxDim.jpg"
        val cacheFile = File(cacheDir, key)
        if (cacheFile.exists()) {
            BitmapFactory.decodeFile(cacheFile.absolutePath)?.let { return it }
        }

        val source = decodeSampled(sourceFile, maxDim)
            ?: if (isVideo(relativePath)) extractVideoFrame(sourceFile) else null
            ?: return null
        val scaled = scaleDown(source!!, maxDim)
        saveJpeg(cacheFile, scaled, 80)
        return scaled
    }

    private fun isVideo(path: String): Boolean {
        val ext = path.substringAfterLast('.', "").lowercase()
        return ext in listOf("mp4", "mov", "3gp", "mkv", "avi", "flv", "webm", "m4v")
    }

    private fun extractVideoFrame(file: File): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return runCatching {
            retriever.setDataSource(file.absolutePath)
            retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        }.also {
            runCatching { retriever.release() }
        }.getOrNull()
    }

    fun clearThumbnailCache(context: Context) {
        runCatching { File(context.cacheDir, "thumbs").deleteRecursively() }
    }
}
