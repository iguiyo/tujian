package com.iguiyo.tujian.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 云端 AI 配置（密钥密文保存在此表，禁止明文） */
@Entity(tableName = "cloud_ai_config")
data class CloudAiConfig(
    @PrimaryKey val id: Int = 1,
    val baseUrl: String = "https://api.openai.com/v1",
    /** Keystore AES-GCM 加密后的 Base64 密文 */
    val apiKeyCipher: String = "",
    val model: String = "gpt-4o-mini",
    /** 温度：0=确定，1=发散。云端/本地都建议 0.5 */
    val temperature: Float = 0.5f,
    /** 单次最大生成 token，建议 ≤512（小模型超长会发散） */
    val maxTokens: Int = 512,
    val topP: Float = 0.85f,
    val systemPrompt: String = "",
    val timeoutSeconds: Int = 60,
    val maxRetries: Int = 2
)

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
     * maxTokens: 256 小模型回答短，长了容易发散
     */
    val localContextSize: Int = 1024,
    val localTemperature: Float = 0.5f,
    val localTopP: Float = 0.85f,
    val localTopK: Int = 20,
    val localRepeatPenalty: Float = 1.15f,
    val localMaxTokens: Int = 256,
    /** 打卡提醒总开关 */
    val reminderEnabled: Boolean = false,
    val lastBackupAt: Long = 0L
)
