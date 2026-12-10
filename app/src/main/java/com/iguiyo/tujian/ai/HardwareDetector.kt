package com.iguiyo.tujian.ai

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.StatFs

/** 硬件评估等级 */
enum class LoadLevel(val label: String) {
    RECOMMENDED("推荐加载"),
    CAUTION("谨慎尝试"),
    NOT_RECOMMENDED("不建议加载")
}

data class HardwareReport(
    val totalRamMb: Long,
    val availRamMb: Long,
    val freeStorageMb: Long,
    val abi: String,
    val cpuCores: Int,
    val supportsVulkan: Boolean,
    val modelSizeMb: Long,
    val estimatedNeedMb: Long,
    val level: LoadLevel,
    val suggestion: String
)

/** 本地模型硬件检测：RAM、存储、CPU 架构、Vulkan 支持与加载建议 */
object HardwareDetector {

    fun report(context: Context, modelSizeBytes: Long = 0L): HardwareReport {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val totalRamMb = memInfo.totalMem / (1024 * 1024)
        val availRamMb = memInfo.availMem / (1024 * 1024)

        val stat = StatFs(context.filesDir.absolutePath)
        val freeStorageMb = stat.availableBytes / (1024 * 1024)

        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
        val vulkan = context.packageManager.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION)
        val cores = Runtime.getRuntime().availableProcessors()

        val modelMb = modelSizeBytes / (1024 * 1024)
        // 权重常驻 + KV Cache + 运行开销
        val estimated = if (modelMb > 0) (modelMb * 1.25).toLong() + 320 else 0L

        val level = when {
            modelMb <= 0 -> if (availRamMb >= 2048) LoadLevel.RECOMMENDED else LoadLevel.CAUTION
            estimated <= availRamMb * 0.55 -> LoadLevel.RECOMMENDED
            estimated <= availRamMb * 0.85 -> LoadLevel.CAUTION
            else -> LoadLevel.NOT_RECOMMENDED
        }

        val suggestion = when (level) {
            LoadLevel.RECOMMENDED -> "设备可用内存充足，可以加载该模型"
            LoadLevel.CAUTION -> "可用内存偏紧，建议先关闭其他应用，并适当降低上下文窗口"
            LoadLevel.NOT_RECOMMENDED -> "内存不足，加载可能导致闪退，建议改用更小的量化模型"
        }

        return HardwareReport(
            totalRamMb = totalRamMb,
            availRamMb = availRamMb,
            freeStorageMb = freeStorageMb,
            abi = abi,
            cpuCores = cores,
            supportsVulkan = vulkan,
            modelSizeMb = modelMb,
            estimatedNeedMb = estimated,
            level = level,
            suggestion = suggestion
        )
    }

    /** 根据手机 RAM 推荐最合适的参数规模 */
    fun recommendedParamSize(availRamMb: Long): String = when {
        availRamMb >= 6144 -> "3B"
        availRamMb >= 4096 -> "1.5B"
        availRamMb >= 2048 -> "1B"
        else -> "0.5B"
    }
}
