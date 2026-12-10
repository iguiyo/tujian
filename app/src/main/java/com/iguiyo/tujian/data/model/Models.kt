package com.iguiyo.tujian.data.model

/** 图鉴二级字段类型 */
enum class FieldType {
    TEXT, // 文本
    NUMBER, // 数值
    IMAGE, // 图片
    AUDIO, // 音频
    VIDEO, // 视频
    QUALITY // 品质标签
}

/** 计划追踪类型 */
enum class TrackType {
    BOOLEAN, // 布尔打卡
    DURATION, // 时长统计
    COUNT, // 计数
    CUSTOM // 自定义数值
}

/** 计划周期 */
enum class CycleType {
    NONE, // 无周期
    DAILY, // 每日
    WEEKLY // 每周指定星期
}

/** AI 会话模式 */
enum class AiMode {
    CLOUD, LOCAL
}

/** AI 消息角色 */
enum class MessageRole {
    USER, ASSISTANT, ERROR
}

/** 单条字段值（保存到记录里） */
data class FieldValue(
    val fieldId: Long,
    val text: String? = null,
    val number: Double? = null,
    val mediaPaths: List<String> = emptyList(),
    val qualityLabel: String? = null,
    val qualityColor: Long? = null
)

/** 品质标签可选值 */
data class QualityOption(
    val label: String,
    val color: Long
)

/** 包装类型，避免 Room TypeConverter 泛型擦除冲突 */
data class FieldValues(val list: List<FieldValue> = emptyList()) {
    fun of(fieldId: Long): FieldValue? = list.firstOrNull { it.fieldId == fieldId }
    fun upsert(value: FieldValue): FieldValues =
        FieldValues(list.filterNot { it.fieldId == value.fieldId } + value)
}

data class QualityOptions(val list: List<QualityOption> = emptyList())
