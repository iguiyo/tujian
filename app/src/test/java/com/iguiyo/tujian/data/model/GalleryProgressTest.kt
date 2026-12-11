package com.iguiyo.tujian.data.model

import com.iguiyo.tujian.data.db.entity.Category
import com.iguiyo.tujian.data.db.entity.CategoryRecord
import com.iguiyo.tujian.util.DateUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 图鉴收集进度单元测试。
 * 这里的口径同时被「图鉴」与「self」两个板块使用，任何口径变动都必须先改测试。
 */
class GalleryProgressTest {

    private val today = DateUtils.startOfToday()
    private val yesterday = DateUtils.addDays(today, -1)
    private val twoDaysAgo = DateUtils.addDays(today, -2)

    private fun record(categoryId: Long, date: Long) =
        CategoryRecord(categoryId = categoryId, recordDate = date)

    private fun category(id: Long, name: String) = Category(id = id, name = name)

    @Test
    fun emptyDataProducesZeroProgress() {
        val progress = GalleryProgress.build(emptyList(), emptyList(), today)
        assertEquals(0, progress.totalCategories)
        assertEquals(0, progress.unlockedCategories)
        assertEquals(0, progress.totalRecords)
        assertEquals(0, progress.todayRecords)
        assertEquals(0f, progress.unlockRatio, 0.0001f)
        assertTrue(progress.isEmpty)
        assertTrue(progress.categories.isEmpty())
    }

    @Test
    fun countsRecordsTodayAndActiveDays() {
        val categories = listOf(category(1, "游戏"), category(2, "电影"))
        val records = listOf(
            record(1, today),
            record(1, today),
            record(1, yesterday),
            record(2, twoDaysAgo)
        )

        val progress = GalleryProgress.build(categories, records, today)

        assertEquals(2, progress.totalCategories)
        assertEquals(2, progress.unlockedCategories)
        assertEquals(4, progress.totalRecords)
        assertEquals(2, progress.todayRecords)
        assertEquals(1f, progress.unlockRatio, 0.0001f)

        val game = progress.categories.first { it.categoryId == 1L }
        assertEquals(3, game.recordCount)
        assertEquals(2, game.todayCount)
        assertEquals(2, game.activeDays)
        assertEquals(today, game.lastRecordDate)
        assertTrue(game.unlocked)
    }

    @Test
    fun emptyCategoryStaysLocked() {
        val progress = GalleryProgress.build(listOf(category(1, "游戏"), category(2, "电影")), emptyList(), today)

        assertEquals(0, progress.unlockedCategories)
        assertEquals(0.0f, progress.unlockRatio, 0.0001f)
        val film = progress.categories.first { it.categoryId == 2L }
        assertFalse(film.unlocked)
        assertEquals(CollectLevel.LOCKED, film.level)
        assertNull(film.lastRecordDate)
    }

    @Test
    fun levelThresholds() {
        assertEquals(CollectLevel.LOCKED, CollectLevel.of(0))
        assertEquals(CollectLevel.STARTED, CollectLevel.of(1))
        assertEquals(CollectLevel.STARTED, CollectLevel.of(4))
        assertEquals(CollectLevel.GROWING, CollectLevel.of(5))
        assertEquals(CollectLevel.GROWING, CollectLevel.of(19))
        assertEquals(CollectLevel.RICH, CollectLevel.of(20))
    }

    @Test
    fun orphanRecordsAreIgnored() {
        // 栏目被删除后残留的记录不应污染两侧统计
        val progress = GalleryProgress.build(
            categories = listOf(category(1, "游戏")),
            records = listOf(record(1, today), record(99, today)),
            today = today
        )

        assertEquals(1, progress.totalRecords)
        assertEquals(1, progress.todayRecords)
        assertEquals(1, progress.categories.size)
        assertEquals(1, progress.categories.first().recordCount)
    }

    @Test
    fun unlockRatioUsesUnlockedCategories() {
        val progress = GalleryProgress.build(
            categories = listOf(category(1, "游戏"), category(2, "电影"), category(3, "书")),
            records = listOf(record(2, yesterday)),
            today = today
        )
        assertEquals(1, progress.unlockedCategories)
        assertEquals(1f / 3f, progress.unlockRatio, 0.0001f)
    }
}
