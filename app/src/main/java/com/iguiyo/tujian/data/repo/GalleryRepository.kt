package com.iguiyo.tujian.data.repo

import android.content.Context
import com.iguiyo.tujian.data.db.AppDatabase
import com.iguiyo.tujian.data.db.entity.Category
import com.iguiyo.tujian.data.db.entity.CategoryRecord
import com.iguiyo.tujian.data.db.entity.TemplateField
import com.iguiyo.tujian.data.model.FieldType
import com.iguiyo.tujian.data.model.FieldValue
import com.iguiyo.tujian.data.model.FieldValues
import com.iguiyo.tujian.data.model.GalleryProgress
import com.iguiyo.tujian.data.model.QualityOptions
import com.iguiyo.tujian.util.DateUtils
import com.iguiyo.tujian.util.FileUtils
import kotlinx.coroutines.flow.Flow

/** 单个日期的汇总数据 */
data class DailyStat(
    val date: Long,
    val total: Double,
    val recordCount: Int
)

/** 图鉴模块仓库：栏目、模板字段、记录、统计 */
class GalleryRepository(
    private val context: Context,
    private val db: AppDatabase
) {
    private val categoryDao = db.categoryDao()
    private val fieldDao = db.templateFieldDao()
    private val recordDao = db.categoryRecordDao()

    val categories: Flow<List<Category>> = categoryDao.observeAll()

    /**
     * 图鉴收集进度（self 板块的收集/成就模块直接消费这份数据）。
     * 与图鉴页共用同一个 Room Flow，任一侧写入记录后双方同时刷新。
     */
    val progress: Flow<GalleryProgress> =
        GalleryProgress.observe(categories, recordDao.observeAll())

    fun category(id: Long): Flow<Category?> = categoryDao.observeById(id)

    fun fields(categoryId: Long): Flow<List<TemplateField>> = fieldDao.observeByCategory(categoryId)

    fun records(categoryId: Long): Flow<List<CategoryRecord>> = recordDao.observeByCategory(categoryId)

    suspend fun createCategory(name: String, coverPath: String?): Long {
        val order = categoryDao.maxSortOrder() + 1
        return categoryDao.insert(
            Category(name = name, coverPath = coverPath, sortOrder = order)
        )
    }

    suspend fun updateCategory(item: Category) {
        categoryDao.update(item.copy(updatedAt = System.currentTimeMillis()))
    }

    /** 删除栏目：同时清理字段、记录与记录中的媒体文件 */
    suspend fun deleteCategory(item: Category) {
        val fields = fieldDao.getByCategory(item.id)
        val records = recordDao.getAllOnce().filter { it.categoryId == item.id }
        records.forEach { record -> cleanupMedia(record.values, fields) }
        FileUtils.delete(context, item.coverPath)
        recordDao.deleteByCategory(item.id)
        fieldDao.deleteByCategory(item.id)
        categoryDao.delete(item)
    }

    /** 排序：与相邻栏目交换 sortOrder */
    suspend fun moveCategory(id: Long, moveUp: Boolean) {
        val list = categoryDao.getAllOnce().toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index < 0) return
        val target = if (moveUp) index - 1 else index + 1
        if (target !in list.indices) return
        val a = list[index]
        val b = list[target]
        categoryDao.update(a.copy(sortOrder = b.sortOrder))
        categoryDao.update(b.copy(sortOrder = a.sortOrder))
    }

    suspend fun addField(
        categoryId: Long,
        name: String,
        type: FieldType,
        unit: String?,
        durationField: Boolean,
        qualityOptions: QualityOptions
    ): Long {
        val order = fieldDao.maxSortOrder(categoryId) + 1
        return fieldDao.insert(
            TemplateField(
                categoryId = categoryId,
                name = name,
                fieldType = type,
                unit = unit,
                durationField = durationField,
                qualityOptions = qualityOptions,
                sortOrder = order
            )
        )
    }

    suspend fun updateField(item: TemplateField) = fieldDao.update(item)

    suspend fun deleteField(item: TemplateField) {
        val records = recordDao.getAllOnce().filter { r ->
            r.categoryId == item.categoryId && r.values.list.any { it.fieldId == item.id }
        }
        records.forEach { record ->
            val removed = record.values.list.filter { it.fieldId == item.id }
            removed.forEach { fv -> fv.mediaPaths.forEach { FileUtils.delete(context, it) } }
            val newValues = FieldValues(record.values.list.filterNot { it.fieldId == item.id })
            recordDao.update(record.copy(values = newValues, updatedAt = System.currentTimeMillis()))
        }
        fieldDao.delete(item)
    }

    suspend fun moveField(item: TemplateField, moveUp: Boolean) {
        val list = fieldDao.getByCategory(item.categoryId).toMutableList()
        val index = list.indexOfFirst { it.id == item.id }
        if (index < 0) return
        val target = if (moveUp) index - 1 else index + 1
        if (target !in list.indices) return
        val a = list[index]
        val b = list[target]
        fieldDao.update(a.copy(sortOrder = b.sortOrder))
        fieldDao.update(b.copy(sortOrder = a.sortOrder))
    }

    suspend fun getRecord(id: Long): CategoryRecord? = recordDao.getById(id)

    suspend fun listFields(categoryId: Long): List<TemplateField> = fieldDao.getByCategory(categoryId)

    suspend fun saveRecord(record: CategoryRecord): Long {
        return if (record.id == 0L) {
            recordDao.insert(record)
        } else {
            val old = recordDao.getById(record.id)
            if (old != null) {
                // 清理编辑后不再引用的媒体文件
                val oldPaths = old.values.list.flatMap { it.mediaPaths }.toSet()
                val newPaths = record.values.list.flatMap { it.mediaPaths }.toSet()
                (oldPaths - newPaths).forEach { path -> FileUtils.delete(context, path) }
            }
            recordDao.update(record.copy(updatedAt = System.currentTimeMillis()))
            record.id
        }
    }

    suspend fun deleteRecord(record: CategoryRecord) {
        val fields = fieldDao.getByCategory(record.categoryId)
        cleanupMedia(record.values, fields)
        recordDao.delete(record)
    }

    private fun cleanupMedia(values: FieldValues, fields: List<TemplateField>) {
        values.list.forEach { fv ->
            fv.mediaPaths.forEach { path -> FileUtils.delete(context, path) }
        }
    }

    /**
     * 按日期汇总时长类数据。
     * 有标记 durationField 的数值字段时只汇总这些字段，否则汇总所有数值字段。
     */
    suspend fun dailyStats(categoryId: Long, from: Long, to: Long): List<DailyStat> {
        val fields = fieldDao.getByCategory(categoryId)
        val numericFields = fields.filter { it.fieldType == FieldType.NUMBER }
        val durationFields = numericFields.filter { it.durationField }
        val targetFieldIds =
            (if (durationFields.isNotEmpty()) durationFields else numericFields).map { it.id }.toSet()
        val records = recordDao.getBetween(categoryId, from, to)
        val grouped = records.groupBy { DateUtils.startOfDay(it.recordDate) }
        return grouped.entries
            .sortedBy { it.key }
            .map { (date, list) ->
                val total = list.sumOf { record ->
                    record.values.list
                        .filter { it.fieldId in targetFieldIds }
                        .sumOf { it.number ?: 0.0 }
                }
                DailyStat(date = date, total = total, recordCount = list.size)
            }
    }

    suspend fun clearAllRecords() {
        FileUtils.deleteAll(context, FileUtils.DIR_IMAGES)
        FileUtils.deleteAll(context, FileUtils.DIR_AUDIO)
        FileUtils.deleteAll(context, FileUtils.DIR_VIDEO)
        recordDao.clear()
    }

    suspend fun clearAllCategories() {
        FileUtils.deleteAll(context, FileUtils.DIR_COVERS)
        recordDao.clear()
        fieldDao.clear()
        categoryDao.clear()
    }

    /** 组装单条字段值（供录入页使用） */
    fun fieldValueOf(record: CategoryRecord, fieldId: Long): FieldValue =
        record.values.of(fieldId) ?: FieldValue(fieldId = fieldId)
}
