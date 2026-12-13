package com.iguiyo.tujian.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.MainActivity
import com.iguiyo.tujian.R
import com.iguiyo.tujian.util.DateUtils

/** 计划打卡提醒 Worker */
class CheckInReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val planId = inputData.getLong("planId", -1L)
        if (planId <= 0) return Result.success()
        val plan = AppGraph.planRepository.getPlan(planId) ?: return Result.success()
        if (plan.archived || !plan.reminderEnabled) return Result.success()
        // 「仅今天」的计划过了那一天就不再提醒
        if (plan.planDate != 0L &&
            DateUtils.startOfDay(plan.planDate) != DateUtils.startOfToday()
        ) return Result.success()
        // 每周计划只在设定的星期提醒
        if (!AppGraph.planRepository.isExpectedDay(plan, DateUtils.startOfToday())) {
            return Result.success()
        }

        val todaySum = AppGraph.planRepository.todaySum(plan.id)
        // 已达标就不再提醒
        if (todaySum >= plan.targetValue) return Result.success()

        showNotification(planId, plan.name)
        return Result.success()
    }

    private fun showNotification(planId: Long, planName: String) {
        val context = applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            ReminderScheduler.channelId(),
            "计划打卡提醒",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = "提醒你完成今天的计划打卡" }
        manager.createNotificationChannel(channel)

        val intent = Intent(context, MainActivity::class.java)
        val pending = PendingIntent.getActivity(
            context,
            planId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, ReminderScheduler.channelId())
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("该打卡啦：$planName")
            .setContentText("今天还没有完成目标，别忘了记录 ${DateUtils.formatDate(DateUtils.startOfToday())}")
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        manager.notify(ReminderScheduler.notificationId(planId), notification)
    }
}
