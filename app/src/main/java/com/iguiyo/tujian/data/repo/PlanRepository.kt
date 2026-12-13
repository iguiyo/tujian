package com.iguiyo.tujian.data.repo

import android.content.Context
import androidx.room.withTransaction
import com.iguiyo.tujian.data.db.AppDatabase
import com.iguiyo.tujian.data.db.entity.PlanCheckIn
import com.iguiyo.tujian.data.db.entity.PlanGoal
import com.iguiyo.tujian.data.model.CycleType
import com.iguiyo.tujian.data.model.TrackType
import com.iguiyo.tujian.util.DateUtils
import com.iguiyo.tujian.util.FileUtils
import kotlinx.coroutines.flow.Flow

/** 单日打卡汇总 */
data class PlanDayStat(
    val date: Long,
    val sum: Double,
    val achieved: Boolean,
    val count: Int
)

/** 计划统计结果 */
data class PlanStats(
    val streak: Int = 0,
    val expectedDays: Int = 0,
    val achievedDays: Int = 0,
    val totalValue: Double = 0.0,
    val days: List<PlanDayStat> = emptyList()
) {
    val completionRate: Float
        get() = if (expectedDays == 0) 0f else achievedDays.toFloat() / expectedDays
}

/** 计划模块仓库：与图鉴数据完全隔离 */
class PlanRepository(
    private val context: Context,
    private val db: AppDatabase
) {
    private val planDao = db.planDao()
    private val checkInDao = db.planCheckInDao()

    val activePlans: Flow<List<PlanGoal>> = planDao.observeActive()
    val archivedPlans: Flow<List<PlanGoal>> = planDao.observeArchived()
    val allPlans: Flow<List<PlanGoal>> = planDao.observeAll()
    val allCheckIns: Flow<List<PlanCheckIn>> = checkInDao.observeAll()

    /** 某天范围的打卡：首页/板块页只加载今天，避免长期数据全表刷新造成卡顿 */
    fun checkInsBetween(from: Long, to: Long): Flow<List<PlanCheckIn>> =
        checkInDao.observeBetween(from, to)

    fun plan(id: Long): Flow<PlanGoal?> = planDao.observeById(id)

    suspend fun getPlan(id: Long): PlanGoal? = planDao.getById(id)

    fun checkIns(planId: Long): Flow<List<PlanCheckIn>> = checkInDao.observeByPlan(planId)

    suspend fun createPlan(item: PlanGoal): Long {
        val order = planDao.maxSortOrder() + 1
        return planDao.insert(item.copy(sortOrder = order))
    }

    suspend fun updatePlan(item: PlanGoal) {
        planDao.update(item.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deletePlan(item: PlanGoal) {
        checkInDao.getAllByPlan(item.id).forEach { check ->
            FileUtils.delete(context, check.imagePath)
            FileUtils.delete(context, check.videoPath)
        }
        checkInDao.deleteByPlan(item.id)
        planDao.delete(item)
    }

    suspend fun setArchived(item: PlanGoal, archived: Boolean) {
        planDao.setArchived(item.id, archived, System.currentTimeMillis())
    }

    suspend fun addCheckIn(item: PlanCheckIn): Long = checkInDao.insert(item)

    /** 布尔计划同一天只写入一次，事务内复查可避免连续点击产生重复记录 */
    suspend fun addBooleanCheckInOnce(item: PlanCheckIn): Boolean = db.withTransaction {
        if (checkInDao.getByPlanAndDate(item.planId, item.checkDate).isNotEmpty()) {
            return@withTransaction false
        }
        checkInDao.insert(item)
        true
    }

    /**
     * 一键快速打卡：当日已达标就拒绝写入。
     * 每次点击按计划的 stepValue 累加（默认 1，跑步 30 分钟可设 5），
     * 不足一个步长时按剩余量补齐；事务内复查，避免连点产生重复记录。
     */
    suspend fun quickCheckIn(plan: PlanGoal, date: Long = DateUtils.startOfToday()): Boolean =
        db.withTransaction {
            val sum = checkInDao.getByPlanAndDate(plan.id, date).sumOf { it.value }
            val target = if (plan.targetValue <= 0.0) 1.0 else plan.targetValue
            if (sum >= target) return@withTransaction false
            val step = (if (plan.stepValue > 0.0) plan.stepValue else 1.0)
                .coerceAtMost(target - sum)
            checkInDao.insert(
                PlanCheckIn(
                    planId = plan.id,
                    checkDate = date,
                    value = step,
                    note = "快速打卡"
                )
            )
            true
        }

    /** 行内一键打卡：布尔当天只记一次，数值每次 +1；返回是否真的写入了一条 */
    suspend fun fastCheckIn(plan: PlanGoal, date: Long = DateUtils.startOfToday()): Boolean =
        if (plan.trackType == TrackType.BOOLEAN) {
            addBooleanCheckInOnce(
                PlanCheckIn(planId = plan.id, checkDate = date, value = 1.0, note = "快速打卡")
            )
        } else {
            quickCheckIn(plan, date)
        }

    suspend fun updateCheckIn(item: PlanCheckIn) = checkInDao.update(item)

    suspend fun deleteCheckIn(item: PlanCheckIn) {
        FileUtils.delete(context, item.imagePath)
        FileUtils.delete(context, item.videoPath)
        checkInDao.delete(item)
    }

    suspend fun getCheckIn(planId: Long, date: Long): List<PlanCheckIn> =
        checkInDao.getByPlanAndDate(planId, date)

    suspend fun todaySum(planId: Long): Double =
        checkInDao.getByPlanAndDate(planId, DateUtils.startOfToday()).sumOf { it.value }

    /** 日期 -> 当日求和 */
    suspend fun daySums(planId: Long): Map<Long, Double> {
        val all = checkInDao.getAllByPlan(planId)
        return all.groupBy { DateUtils.startOfDay(it.checkDate) }
            .mapValues { entry -> entry.value.sumOf { it.value } }
    }

    /**
     * 计划统计：连续达标 streak、周期汇总、达标率。
     * @param windowDays 统计窗口（含今天）
     */
    suspend fun stats(plan: PlanGoal, windowDays: Int = 30): PlanStats {
        val today = DateUtils.startOfToday()
        val from = DateUtils.addDays(today, -(windowDays - 1).toLong())
        val checks = checkInDao.getAllByPlan(plan.id)
        val sums = checks.groupBy { DateUtils.startOfDay(it.checkDate) }
            .mapValues { entry -> entry.value.sumOf { it.value } }
        val counts = checks.groupBy { DateUtils.startOfDay(it.checkDate) }
            .mapValues { it.value.size }

        val target = if (plan.targetValue <= 0.0) 1.0 else plan.targetValue
        val days = (0 until windowDays).map { offset ->
            val date = DateUtils.addDays(from, offset.toLong())
            val sum = sums[date] ?: 0.0
            PlanDayStat(
                date = date,
                sum = sum,
                achieved = sum >= target,
                count = counts[date] ?: 0
            )
        }

        var expected = 0
        var achieved = 0
        days.forEach { day ->
            if (isExpectedDay(plan, day.date)) {
                expected++
                if (day.achieved) achieved++
            }
        }

        return PlanStats(
            streak = computeStreak(plan, sums, today),
            expectedDays = expected,
            achievedDays = achieved,
            totalValue = days.sumOf { it.sum },
            days = days
        )
    }

    /** 连续达标：从今天往前按周期逐日判断，今天未完成不打断连续记录 */
    fun computeStreak(plan: PlanGoal, sums: Map<Long, Double>, today: Long): Int {
        val target = if (plan.targetValue <= 0.0) 1.0 else plan.targetValue
        var streak = 0
        var cursor = today
        var guard = 0
        while (guard < 3650) {
            guard++
            val sum = sums[cursor] ?: 0.0
            val achieved = sum >= target
            if (isExpectedDay(plan, cursor)) {
                when {
                    achieved -> streak++
                    cursor == today -> {
                        // 今天还没打卡，继续往前看
                    }
                    else -> return streak
                }
            }
            cursor = DateUtils.addDays(cursor, -1)
        }
        return streak
    }

    fun isExpectedDay(plan: PlanGoal, date: Long): Boolean {
        return when (plan.cycleType) {
            CycleType.NONE, CycleType.DAILY -> true
            CycleType.WEEKLY -> {
                val days = plan.weekDays.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
                DateUtils.weekdayIso(date) in days
            }
        }
    }

    suspend fun clearAllCheckIns() {
        checkInDao.getAllOnce().forEach {
            FileUtils.delete(context, it.imagePath)
            FileUtils.delete(context, it.videoPath)
        }
        checkInDao.clear()
    }

    /** 日历视图：日期 -> 是否达标 */
    suspend fun calendarStatus(plan: PlanGoal, year: Int, month: Int): Map<Long, Boolean> {
        val days = DateUtils.monthDays(year, month)
        if (days.isEmpty()) return emptyMap()
        val from = days.first()
        val to = DateUtils.addDays(days.last(), 1) - 1
        val checks = checkInDao.getBetween(plan.id, from, to)
        val sums = checks.groupBy { DateUtils.startOfDay(it.checkDate) }
            .mapValues { entry -> entry.value.sumOf { it.value } }
        return days.associateWith { date -> (sums[date] ?: 0.0) >= plan.targetValue }
    }
}
