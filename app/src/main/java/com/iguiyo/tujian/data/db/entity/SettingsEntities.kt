package com.iguiyo.tujian.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 全局 App 设置（单行，id 固定为 1） */
@Entity(tableName = "app_settings")
data class AppSettings(
    @PrimaryKey val id: Int = 1,
    /** 主题：system / light / dark / book / minimal / glass / ios */
    val themeId: String = "system",
    val dynamicColor: Boolean = true,
    /** 图片裁剪默认比例：1:1 / 4:3 / 3:4 / 16:9 / 原图 */
    val defaultCropRatio: String = "1:1",
    val videoMuteByDefault: Boolean = true,
    /** 模型下载源：modelscope / huggingface / hf-mirror */
    val modelDownloadSource: String = "modelscope",
    /**
     * 本地推理默认参数（保守配置）
     * contextSize: KV cache 大小。1.5B Q4 用 1024 足够，大了反而慢
     * temperature: 0.5 保守稳定。>0.6 小模型会发散
     * topP: 0.85 截断长尾 token
     * topK: 20 强截断，模型只能在最可能的 20 个 token 里选
     * repeatPenalty: 1.15 抑制重复（>1.0）
     * maxTokens: 512 给「AI 分析」留足回答空间，模型遇到结束符会自行停笔
     */
    val localContextSize: Int = 1024,
    val localTemperature: Float = 0.5f,
    val localTopP: Float = 0.85f,
    val localTopK: Int = 20,
    val localRepeatPenalty: Float = 1.15f,
    val localMaxTokens: Int = 512,
    /** 打卡提醒总开关 */
    val reminderEnabled: Boolean = false,
    val lastBackupAt: Long = 0L,
    /** 性能模式：开启后关闭所有自定义装饰（模糊/纹理/卡片装饰），回退默认简约样式，低配机兜底 */
    val performanceMode: Boolean = false
)
