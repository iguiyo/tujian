package com.iguiyo.tujian.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.iguiyo.tujian.data.model.FieldType
import com.iguiyo.tujian.data.model.FieldValues
import com.iguiyo.tujian.data.model.QualityOptions

/** 图鉴一级栏目 */
@Entity(tableName = "category")
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** 封面图相对路径（App 私有目录） */
    val coverPath: String? = null,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/** 图鉴二级自定义字段 */
@Entity(
    tableName = "template_field",
    indices = [Index("categoryId")]
)
data class TemplateField(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryId: Long,
    val name: String,
    val fieldType: FieldType,
    /** 数值/时长字段单位，例如 分钟、次 */
    val unit: String? = null,
    /** 是否参与按日期汇总（时长类统计） */
    val durationField: Boolean = false,
    /** 品质标签的可选值 */
    val qualityOptions: QualityOptions = QualityOptions(),
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

/** 图鉴三级内容记录 */
@Entity(
    tableName = "category_record",
    indices = [Index("categoryId"), Index("recordDate")]
)
data class CategoryRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryId: Long,
    /** 记录绑定的日期（当天 00:00 的时间戳，支持任意历史日期补录） */
    val recordDate: Long,
    val note: String = "",
    val values: FieldValues = FieldValues(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
