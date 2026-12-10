package com.iguiyo.tujian.util

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 统一日期工具：全部日期以「当天 00:00 的毫秒时间戳」表示，支持任意历史回溯 */
object DateUtils {

    private val zone: ZoneId get() = ZoneId.systemDefault()

    fun startOfDay(millis: Long): Long =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
            .atStartOfDay(zone).toInstant().toEpochMilli()

    fun startOfToday(): Long = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()

    fun toLocalDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    fun fromLocalDate(date: LocalDate): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()

    fun addDays(millis: Long, days: Long): Long = fromLocalDate(toLocalDate(millis).plusDays(days))

    fun addMonths(millis: Long, months: Long): Long = fromLocalDate(toLocalDate(millis).plusMonths(months))

    fun format(millis: Long, pattern: String = "yyyy-MM-dd"): String =
        DateTimeFormatter.ofPattern(pattern).format(Instant.ofEpochMilli(millis).atZone(zone))

    fun formatDate(millis: Long): String = format(millis, "yyyy年MM月dd日")

    fun formatDateTime(millis: Long): String = format(millis, "yyyy-MM-dd HH:mm")

    fun formatTime(millis: Long): String = format(millis, "HH:mm")

    /** ISO 星期：周一=1 ... 周日=7 */
    fun weekdayIso(millis: Long): Int = toLocalDate(millis).dayOfWeek.value

    fun weekdayName(millis: Long): String =
        listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")[weekdayIso(millis) - 1]

    /** 某月所有日期（每天 00:00 时间戳） */
    fun monthDays(year: Int, month: Int): List<Long> {
        val ym = YearMonth.of(year, month)
        return (1..ym.lengthOfMonth()).map { fromLocalDate(ym.atDay(it)) }
    }

    /** 以 end 为终点、往前共 count 天的日期列表（含 end） */
    fun lastDays(end: Long, count: Int): List<Long> {
        val endDate = toLocalDate(end)
        return (count - 1 downTo 0).map { fromLocalDate(endDate.minusDays(it.toLong())) }
    }

    /** 距今天数（正数表示过去） */
    fun daysAgo(millis: Long): Long = toLocalDate(startOfToday()).toEpochDay() - toLocalDate(millis).toEpochDay()

    fun isToday(millis: Long): Boolean = startOfDay(millis) == startOfToday()

    fun yearMonth(millis: Long): YearMonth = YearMonth.from(toLocalDate(millis))

    /** 当月第一天 00:00 */
    fun startOfMonth(millis: Long): Long {
        val d = toLocalDate(millis)
        return fromLocalDate(d.withDayOfMonth(1))
    }

    /** 当周周一 00:00 */
    fun startOfWeek(millis: Long): Long {
        val d = toLocalDate(millis)
        val dow = d.dayOfWeek.value  // 周一=1 ... 周日=7
        return fromLocalDate(d.minusDays((dow - 1).toLong()))
    }
}
