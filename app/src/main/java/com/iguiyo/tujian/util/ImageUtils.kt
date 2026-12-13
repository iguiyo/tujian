package com.iguiyo.tujian.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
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

    /** 按 EXIF 方向旋转/翻转，避免竖拍照片侧倒 */
    fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    fun readOrientation(file: File): Int = runCatching {
        ExifInterface(file.absolutePath)
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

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
            val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
            applyExifOrientation(decoded, readOrientation(file))
        }.getOrNull()
    }

    fun decodeSampled(context: Context, uri: Uri, reqSize: Int): Bitmap? {
        return runCatching { decodeSampledOrThrow(context, uri, reqSize) }.getOrNull()
    }

    /** 单张图片读取上限，超过时直接给出可读提示，避免 OOM 或长时间卡住 */
    private const val MAX_SOURCE_BYTES = 64L * 1024 * 1024

    /**
     * 从 Uri 采样解码。
     *
     * 注意：这里**只打开一次输入流**。之前的实现先读尺寸、再重新 openInputStream 解码，
     * 部分 ROM 的相册 ContentProvider 不支持同一 Uri 二次打开，第二次直接返回空流，
     * 结果就是「选完图立刻提示导入失败」。
     */
    fun decodeSampledOrThrow(context: Context, uri: Uri, reqSize: Int): Bitmap {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytesCompat() }
            ?: throw IllegalStateException("无法读取所选文件（系统未提供内容流）")
        if (bytes.isEmpty()) throw IllegalStateException("所选文件内容为空")
        if (bytes.size.toLong() > MAX_SOURCE_BYTES) {
            throw IllegalStateException("图片过大（${bytes.size / 1024 / 1024} MB），请先压缩再导入")
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalStateException("无法解析该图片格式（可能是 HEIC/RAW 或文件损坏）")
        }
        var sample = 1
        while (bounds.outWidth / sample > reqSize * 2 && bounds.outHeight / sample > reqSize * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            ?: throw IllegalStateException("图片解码失败（可能是 HEIC/RAW 或文件损坏）")
        val orientation = runCatching {
            ExifInterface(java.io.ByteArrayInputStream(bytes))
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        return applyExifOrientation(decoded, orientation)
    }

    private fun java.io.InputStream.readBytesCompat(): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = read(buffer)
            if (read <= 0) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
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
    ): String? = runCatching {
        importImageOrThrow(context, uri, relativeDir, ratioLabel, maxDim, quality)
    }.getOrNull()

    /** 与 importImage 相同，但失败时抛出带原因异常，供界面直接展示给用户 */
    fun importImageOrThrow(
        context: Context,
        uri: Uri,
        relativeDir: String,
        ratioLabel: String?,
        maxDim: Int = 1600,
        quality: Int = 88
    ): String {
        val source = decodeSampledOrThrow(context, uri, maxDim)
        val cropped = centerCrop(source, ratioOf(ratioLabel))
        val scaled = scaleDown(cropped, maxDim)
        val target = FileUtils.newFile(context, relativeDir, "jpg")
        if (!saveJpeg(target, scaled, quality)) {
            val free = FileUtils.availableBytes(context)
            throw IllegalStateException("保存图片失败：剩余空间 ${FileUtils.formatSize(free)}，请清理后重试")
        }
        return FileUtils.relativeOf(context, target)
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

    /**
     * 把图表改成白底 PNG 存进导出目录，返回文件。
     * 图例/折线本身是透明背景，直接存 PNG 在相册里会发黑，所以先铺一层白底。
     */
    fun saveChartPng(context: Context, bitmap: Bitmap, name: String): File {
        val safe = name.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
        val file = File(ExportDirProvider.get(context), "chart_${System.currentTimeMillis()}_$safe.png")
        val flattened = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(flattened)
        canvas.drawColor(android.graphics.Color.WHITE)
        canvas.drawBitmap(bitmap, 0f, 0f, null)
        FileOutputStream(file).use { out ->
            if (!flattened.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                throw IllegalStateException("图片写入失败")
            }
        }
        return file
    }

    /**
     * 把本地图片转成 base64 data URL，供「让 AI 分析」直接送进视觉模型。
     * 采样到 [maxDim] 内并压到 [maxBytes] 以下，失败返回 null（调用方跳过该图）。
     */
    fun fileToDataUrl(file: File, maxDim: Int = 1280, maxBytes: Int = 700 * 1024): String? {
        if (!file.exists() || !file.isFile) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
            val upright = applyExifOrientation(decoded, readOrientation(file))
            val scale = maxDim.toFloat() / maxOf(upright.width, upright.height)
            val bitmap = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    upright,
                    (upright.width * scale).toInt().coerceAtLeast(1),
                    (upright.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                upright
            }
            val out = ByteArrayOutputStream()
            var quality = 88
            while (true) {
                out.reset()
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                if (out.size() <= maxBytes || quality <= 40) break
                quality -= 12
            }
            "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }
}
