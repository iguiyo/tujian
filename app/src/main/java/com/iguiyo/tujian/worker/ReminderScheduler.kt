package com.iguiyo.tujian.worker

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.iguiyo.tujian.data.db.entity.PlanGoal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** 打卡提醒调度：每个计划一个周期性 WorkManager 任务 */
object ReminderScheduler {

    private const val CHANNEL_ID = "plan_reminder"
    private const val NOTIFICATION_ID_BASE = 2000

    private fun uniqueName(planId: Long) = "plan_reminder_$planId"

    fun channelId() = CHANNEL_ID

    fun notificationId(planId: Long) = NOTIFICATION_ID_BASE + (planId % 1000).toInt()

    fun schedule(context: Context, plan: PlanGoal) {
        if (!plan.reminderEnabled) return
        val now = System.currentTimeMillis()
        val next = nextTriggerMillis(plan.reminderHour, plan.reminderMinute)
        val delay = (next - now).coerceAtLeast(0L)
        val request = PeriodicWorkRequestBuilder<CheckInReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    "planId" to plan.id,
                    "planName" to plan.name
                )
            )
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            uniqueName(plan.id),
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancel(context: Context, planId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(uniqueName(planId))
    }

    private fun nextTriggerMillis(hour: Int, minute: Int): Long {
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        var target = LocalDate.now(zone).atTime(hour, minute)
        if (!target.isAfter(now)) {
            target = target.plusDays(1)
        }
        return target.atZone(zone).toInstant().toEpochMilli()
    }
}
