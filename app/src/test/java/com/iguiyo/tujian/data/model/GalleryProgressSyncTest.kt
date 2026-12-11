package com.iguiyo.tujian.data.model

import com.iguiyo.tujian.data.db.entity.Category
import com.iguiyo.tujian.data.db.entity.CategoryRecord
import com.iguiyo.tujian.util.DateUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 跨板块数据联动集成测试。
 * 用两个 MutableStateFlow 模拟图鉴的「栏目表」和「记录表」，
 * 验证 self 板块消费的进度流能随图鉴写入 / 删除实时同步，且不会重复推送相同状态。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GalleryProgressSyncTest {

    private val today = DateUtils.startOfToday()

    @Test
    fun addingRecordPushesNewProgressToSelfModule() = runTest {
        val categories = MutableStateFlow(listOf(Category(id = 1, name = "游戏")))
        val records = MutableStateFlow<List<CategoryRecord>>(emptyList())
        val progressFlow = GalleryProgress.observe(categories, records) { today }

        val emissions = mutableListOf<GalleryProgress>()
        val job = launch { progressFlow.collect { emissions += it } }
        advanceUntilIdle()

        assertEquals(1, emissions.size)
        assertEquals(0, emissions.last().totalRecords)
        assertEquals(0, emissions.last().unlockedCategories)

        // 图鉴板块新增一条记录 -> self 板块无需重新订阅即可拿到新值
        records.value = listOf(CategoryRecord(categoryId = 1, recordDate = today))
        advanceUntilIdle()

        assertEquals(2, emissions.size)
        assertEquals(1, emissions.last().totalRecords)
        assertEquals(1, emissions.last().todayRecords)
        assertEquals(1, emissions.last().unlockedCategories)
        assertEquals(CollectLevel.STARTED, emissions.last().categories.first().level)

        job.cancel()
    }

    @Test
    fun deletingRecordRollsStateBack() = runTest {
        val categories = MutableStateFlow(listOf(Category(id = 7, name = "电影")))
        val records = MutableStateFlow(listOf(CategoryRecord(categoryId = 7, recordDate = today)))
        val progressFlow = GalleryProgress.observe(categories, records) { today }

        val emissions = mutableListOf<GalleryProgress>()
        val job = launch { progressFlow.collect { emissions += it } }
        advanceUntilIdle()
        assertEquals(1, emissions.last().totalRecords)

        records.value = emptyList()
        advanceUntilIdle()

        assertEquals(0, emissions.last().totalRecords)
        assertEquals(0, emissions.last().unlockedCategories)
        assertTrue(emissions.last().categories.first().recordCount == 0)

        job.cancel()
    }

    @Test
    fun newCategoryAppearsWithoutRecord() = runTest {
        val categories = MutableStateFlow(listOf(Category(id = 1, name = "游戏")))
        val records = MutableStateFlow<List<CategoryRecord>>(emptyList())
        val progressFlow = GalleryProgress.observe(categories, records) { today }

        val emissions = mutableListOf<GalleryProgress>()
        val job = launch { progressFlow.collect { emissions += it } }
        advanceUntilIdle()

        categories.value = categories.value + Category(id = 2, name = "书单")
        advanceUntilIdle()

        assertEquals(2, emissions.last().totalCategories)
        assertEquals(0, emissions.last().unlockedCategories)
        assertEquals(0f, emissions.last().unlockRatio, 0.0001f)

        job.cancel()
    }

    @Test
    fun duplicateStateIsNotReEmitted() = runTest {
        val categories = MutableStateFlow(listOf(Category(id = 1, name = "游戏")))
        val records = MutableStateFlow(listOf(CategoryRecord(categoryId = 1, recordDate = today)))
        val progressFlow = GalleryProgress.observe(categories, records) { today }

        val emissions = mutableListOf<GalleryProgress>()
        val job = launch { progressFlow.collect { emissions += it } }
        advanceUntilIdle()
        val countAfterFirst = emissions.size

        // 内容完全相同的重复写入，不应产生新的状态推送
        records.value = listOf(CategoryRecord(categoryId = 1, recordDate = today))
        advanceUntilIdle()

        assertEquals(countAfterFirst, emissions.size)

        job.cancel()
    }
}
