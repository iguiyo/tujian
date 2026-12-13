package com.iguiyo.tujian.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// ========== 健身 ==========
/** 健身记录 */
@Entity(tableName = "self_fitness_log")
data class FitnessLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Long,              // 当天 00:00 时间戳
    /** 类型：力量训练/有氧跑步/高强度间歇/拉伸放松/其他 */
    val type: String = "有氧跑步",
    /** 部位：胸/背/腿/肩/手臂/核心/全身 */
    val part: String = "全身",
    val action: String = "",
    val sets: Int = 0,
    val reps: String = "",       // 次数或重量x次数
    val durationMin: Int = 0,    // 时长分钟
    val distanceKm: Double = 0.0,
    val note: String = "",
    /** 附件：私有目录相对路径 */
    val imagePath: String? = null,
    val videoPath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

// ========== 饮食 ==========
/** 饮食记录 */
@Entity(tableName = "self_diet_log")
data class DietLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Long,
    /** 餐次：breakfast/lunch/dinner/snack */
    val meal: String = "breakfast",
    val foodName: String = "",
    val amount: String = "",     // 如 "1碗"
    val note: String = "",
    val imagePath: String? = null,
    val videoPath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

/** 常用食物 */
@Entity(tableName = "self_diet_food")
data class DietFood(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val emoji: String = "🍽️"
)

// ========== 开发工作 ==========
@Entity(tableName = "self_dev_project")
data class DevProject(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val status: String = "进行中",  // 进行中/暂停/已完成
    val desc: String = "",
    val imagePath: String? = null,
    val videoPath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "self_dev_task",
    foreignKeys = [ForeignKey(entity = DevProject::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("projectId")]
)
data class DevTask(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val content: String,
    val priority: String = "中",    // 高/中/低
    val done: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "self_dev_progress",
    foreignKeys = [ForeignKey(entity = DevProject::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("projectId")]
)
data class DevProgress(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val date: Long,
    val content: String,
    val imagePath: String? = null,
    val videoPath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

// ========== 自媒体 ==========
@Entity(tableName = "self_media_idea")
data class MediaIdea(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    /** 平台：b站/抖音 */
    val platform: String = "b站",
    val genre: String = "",       // 类型：生活/知识/游戏
    val status: String = "待用",   // 待用/已用/放弃
    val note: String = "",
    val imagePath: String? = null,
    val videoPath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "self_media_video")
data class MediaVideo(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val platform: String = "b站",
    val publishDate: Long = System.currentTimeMillis(),
    val views: Int = 0,
    val likes: Int = 0,
    val collects: Int = 0,
    val comments: Int = 0,
    val imagePath: String? = null,
    val videoPath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "self_media_income")
data class MediaIncome(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Long,
    val platform: String = "b站",
    val item: String = "",
    val amount: Double = 0.0,
    val received: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

// ========== 咨询工作 ==========
@Entity(tableName = "self_consult_client")
data class ConsultClient(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val industry: String = "",
    val note: String = "",
    val imagePath: String? = null,
    val videoPath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "self_consult_project",
    indices = [Index("clientName")]
)
data class ConsultProject(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val clientName: String = "",
    val name: String,
    val amount: Double = 0.0,
    val status: String = "进行中",
    val note: String = "",
    val imagePath: String? = null,
    val videoPath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "self_consult_income")
data class ConsultIncome(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Long,
    val client: String = "",
    val project: String = "",
    val amount: Double = 0.0,
    val received: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

// ========== 游戏娱乐 ==========
@Entity(tableName = "self_game")
data class GameItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val emoji: String = "🎮",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "self_game_record",
    foreignKeys = [ForeignKey(entity = GameItem::class, parentColumns = ["id"], childColumns = ["gameId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("gameId"), Index("date")]
)
data class GameRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameId: Long,
    val date: Long,
    val durationMin: Int = 0,
    val note: String = "",
    val imagePath: String? = null,
    val videoPath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
