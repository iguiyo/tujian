package com.iguiyo.tujian.util

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Debug
import android.os.Process
import java.io.File

/** 系统运行状态快照 */
data class SystemStats(
    val totalMemMB: Long,
    val availMemMB: Long,
    val usedMemMB: Long,
    val appRssMB: Long,
    val heapUsedMB: Long,
    val temperatureC: Float?,
    val batteryPct: Int?,
    val isCharging: Boolean,
    val cpuCores: Int
) {
    val memPct: Int get() = if (totalMemMB > 0) ((usedMemMB * 100f) / totalMemMB).toInt() else 0
    fun brief(): String = buildString {
        append("💾 ${usedMemMB}MB/${totalMemMB}MB")
        temperatureC?.let { append("  🌡️ %.0f°C".format(it)) }
        append("  📱 App ${appRssMB}MB")
    }
}

object RuntimeStats {

    private val cpuCount: Int by lazy { Runtime.getRuntime().availableProcessors() }

    fun snapshot(context: Context): SystemStats {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val totalMemMB = memInfo.totalMem / 1024L / 1024L
        val availMemMB = memInfo.availMem / 1024L / 1024L
        val usedMemMB = totalMemMB - availMemMB

        val appRssMB = runCatching {
            val mi = Debug.MemoryInfo()
            Debug.getMemoryInfo(mi)
            (mi.totalPss.toLong() / 1024L).coerceAtLeast(0L)
        }.getOrDefault(0L)

        val heapUsedMB = runCatching {
            (Debug.getNativeHeapAllocatedSize() / 1024L / 1024L).coerceAtLeast(0L)
        }.getOrDefault(0L)

        val temp = readTemperature()
        val (battery, charging) = readBattery(context)

        return SystemStats(
            totalMemMB = totalMemMB,
            availMemMB = availMemMB,
            usedMemMB = usedMemMB,
            appRssMB = appRssMB,
            heapUsedMB = heapUsedMB,
            temperatureC = temp,
            batteryPct = battery,
            isCharging = charging,
            cpuCores = cpuCount
        )
    }

    private fun readTemperature(): Float? {
        return runCatching {
            val dir = File("/sys/class/thermal/")
            if (!dir.exists()) return@runCatching null
            val zones = dir.listFiles { f -> f.name.startsWith("thermal_zone") } ?: return@runCatching null
            for (zone in zones) {
                val typeFile = File(zone, "type")
                val tempFile = File(zone, "temp")
                if (!typeFile.exists() || !tempFile.exists()) continue
                val type = typeFile.readText().trim()
                if (type.contains("cpu", ignoreCase = true) ||
                    type.contains("soc", ignoreCase = true) ||
                    type.contains("mtk", ignoreCase = true)) {
                    val millicStr = tempFile.readText().trim()
                    val millic = millicStr.toLongOrNull() ?: continue
                    return@runCatching millic.toFloat() / 1000f
                }
            }
            null
        }.getOrNull()
    }

    private fun readBattery(context: Context): Pair<Int?, Boolean> {
        return runCatching {
            val cm = context.getSystemService(Context.BATTERY_SERVICE) as? android.os.BatteryManager
                ?: return@runCatching null to false
            val pct = cm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
            val status = cm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_STATUS)
            val charging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == android.os.BatteryManager.BATTERY_STATUS_FULL
            pct to charging
        }.getOrDefault(null to false)
    }
}

/** 推理耗时统计 */
data class GenStats(
    val promptChars: Int = 0,
    val outputChars: Int = 0,
    val elapsedMs: Long = 0L,
    val thinkingMs: Long = 0L
) {
    val totalSeconds: Double get() = elapsedMs / 1000.0
    val speedPerSec: Double get() = if (elapsedMs > 0) (outputChars * 1000.0 / elapsedMs) else 0.0
    val speedLabel: String get() = "%.1f chars/s".format(speedPerSec)

    fun format(): String = buildString {
        append("⏱ %.1fs".format(totalSeconds))
        append(" · 📝 $outputChars chars")
        if (speedPerSec > 0) append(" · ⚡ $speedLabel")
        if (thinkingMs > 0) append(" · 🤔 %.1fs 思考".format(thinkingMs / 1000.0))
    }

    fun formatForContent(): String =
        "${outputChars}|${elapsedMs}|${speedPerSec.toLong()}"
}

/** 从模型输出里切分 <think>...</think> 思考段 */
object ThinkSplitter {
    private val THINK_OPEN = Regex("""<think[^>]*>|<thinking[^>]*>""", RegexOption.IGNORE_CASE)
    private val THINK_CLOSE = Regex("""</think>|</thinking>""", RegexOption.IGNORE_CASE)

    fun split(text: String): Pair<String, String> {
        val openMatch = THINK_OPEN.find(text)
        val closeMatch = THINK_CLOSE.find(text)
        return when {
            openMatch != null && closeMatch != null && closeMatch.range.first > openMatch.range.last -> {
                val thinking = text.substring(openMatch.range.last, closeMatch.range.first).trim()
                val answer = (text.substring(0, openMatch.range.first) + text.substring(closeMatch.range.last)).trim()
                thinking to answer
            }
            openMatch != null -> {
                val thinking = text.substring(openMatch.range.last).trim()
                thinking to ""
            }
            else -> "" to text.trim()
        }
    }

    fun hasThink(text: String): Boolean {
        return THINK_OPEN.containsMatchIn(text) || THINK_CLOSE.containsMatchIn(text)
    }
}
