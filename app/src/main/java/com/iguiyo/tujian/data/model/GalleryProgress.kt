package com.iguiyo.tujian.data.model

import com.iguiyo.tujian.data.db.entity.Category
import com.iguiyo.tujian.data.db.entity.CategoryRecord
import com.iguiyo.tujian.util.DateUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** 收集等级：由栏目下的记录数量推导，图鉴与 self 板块共用同一套口径 */
enum class CollectLevel(val label: String) {
    LOCKED("未解锁"),
    STARTED("初探"),
    GROWING("积累"),
    RICH("丰富");

    companion object {
        fun of(recordCount: Int): CollectLevel = when {
            recordCount <= 0 -> LOCKED
            recordCount < 5 -> STARTED
            recordCount < 20 -> GROWING
            else -> RICH
        }
    }
}

/** 单个图鉴栏目的收集进度 */
data class CategoryProgress(
    val categoryId: Long,
    val name: String,
    val coverPath: String?,
    val recordCount: Int,
    val todayCount: Int,
    val activeDays: Int,
    val lastRecordDate: Long?
) {
    val unlocked: Boolean get() = recordCount > 0
    val level: CollectLevel get() = CollectLevel.of(recordCount)
}

/**
 * 图鉴整体收集进度。
 * 这是「图鉴」与「self」两个板块之间唯一的数据契约：
 * self 的收集/成就模块只读这里的数据，图鉴写入记录后由 Room 的 Flow 自动推送更新。
 */
data class GalleryProgress(
    val totalCategories: Int = 0,
    val unlockedCategories: Int = 0,
    val totalRecords: Int = 0,
    val todayRecords: Int = 0,
    val categories: List<CategoryProgress> = emptyList()
) {
    val unlockRatio: Float
        get() = if (totalCategories == 0) 0f else unlockedCategories.toFloat() / totalCategories

    val isEmpty: Boolean get() = totalCategories == 0

    companion object {
        /** 纯函数：由栏目与记录推导进度，便于单元测试 */
        fun build(
            categories: List<Category>,
            records: List<CategoryRecord>,
            today: Long
        ): GalleryProgress {
            val categoryIds = categories.map { it.id }.toSet()
            // 栏目已删除时残留的记录不计入统计，避免两侧数据口径不一致
            val validRecords = records.filter { it.categoryId in categoryIds }
            val grouped = validRecords.groupBy { it.categoryId }
            val items = categories.map { category ->
                val list = grouped[category.id].orEmpty()
                CategoryProgress(
                    categoryId = category.id,
                    name = category.name,
                    coverPath = category.coverPath,
                    recordCount = list.size,
                    todayCount = list.count { DateUtils.startOfDay(it.recordDate) == today },
                    activeDays = list.map { DateUtils.startOfDay(it.recordDate) }.distinct().size,
                    lastRecordDate = list.maxOfOrNull { it.recordDate }
                )
            }
            return GalleryProgress(
                totalCategories = categories.size,
                unlockedCategories = items.count { it.unlocked },
                totalRecords = validRecords.size,
                todayRecords = validRecords.count { DateUtils.startOfDay(it.recordDate) == today },
                categories = items
            )
        }

        /**
         * 两板块共用的数据源：合并栏目流与记录流。
         * 图鉴新增/删除记录、或新增/删除栏目后，self 板块的统计会同步刷新。
         */
        fun observe(
            categories: Flow<List<Category>>,
            records: Flow<List<CategoryRecord>>,
            today: () -> Long = { DateUtils.startOfToday() }
        ): Flow<GalleryProgress> =
            combine(categories, records) { cats, recs -> build(cats, recs, today()) }
                .distinctUntilChanged()
    }
}
