package com.iguiyo.tujian.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.iguiyo.tujian.data.model.CycleType
import com.iguiyo.tujian.data.model.TrackType

/** 计划组（计划目标） */
@Entity(tableName = "plan_goal")
data class PlanGoal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Emoji 图标 */
    val icon: String = "\uD83C\uDFAF",
    /** self 模块归属：plan/fitness/diet/dev/media/game/consult */
    val selfModule: String = "plan",
    /** 标签颜色 ARGB */
    val color: Long = 0xFF2F5D50,
    val category: String = "",
    val trackType: TrackType = TrackType.BOOLEAN,
    /** 数值单位，例如 分钟、次、页 */
    val unit: String = "",
    val cycleType: CycleType = CycleType.DAILY,
    /** 每周指定星期，ISO 1=周一 ... 7=周日，逗号分隔 */
    val weekDays: String = "1,2,3,4,5,6,7",
    /** 达标阈值 */
    val targetValue: Double = 1.0,
    /** 每次快速打卡累加的量（数值型计划用，默认 1；如跑步 30 分钟每次 +5） */
    val stepValue: Double = 1.0,
    /** 仅当天有效：0 = 每天重复；非 0 = 只在这一天出现 */
    val planDate: Long = 0L,
    val note: String = "",
    val archived: Boolean = false,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 20,
    val reminderMinute: Int = 0,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/** 计划打卡记录 */
@Entity(
    tableName = "plan_check_in",
    indices = [Index("planId"), Index("checkDate")]
)
data class PlanCheckIn(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planId: Long,
    /** 打卡日期（当天 00:00 时间戳，支持历史补录） */
    val checkDate: Long,
    val value: Double = 1.0,
    val note: String = "",
    /** 可选配图相对路径 */
    val imagePath: String? = null,
    /** 可选配视频相对路径 */
    val videoPath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
