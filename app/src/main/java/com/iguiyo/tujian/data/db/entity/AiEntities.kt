package com.iguiyo.tujian.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.iguiyo.tujian.data.model.AiMode
import com.iguiyo.tujian.data.model.MessageRole

/** AI 会话 */
@Entity(tableName = "ai_session")
data class AiSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val mode: AiMode = AiMode.LOCAL,
    val modelName: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/** AI 对话消息 */
@Entity(
    tableName = "ai_message",
    indices = [Index("sessionId")]
)
data class AiMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val role: MessageRole,
    val content: String,
    val createdAt: Long = System.currentTimeMillis()
)

/** 本地 GGUF 模型清单 */
@Entity(tableName = "local_model")
data class LocalModelInfo(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val fileName: String,
    /** 绝对路径（位于 App 私有外部目录 models/ 下） */
    val filePath: String,
    val sizeBytes: Long,
    val sha256: String? = null,
    val sourceUrl: String = "",
    val quantization: String = "",
    val paramSize: String = "",
    /** 多模态 mmproj 文件路径（视觉投影器） */
    val mmprojPath: String? = null,
    /** 视觉开关：关闭时保留 mmprojPath，重新打开无需再选一次文件 */
    val visionEnabled: Boolean = true,
    val verified: Boolean = false,
    val importedAt: Long = System.currentTimeMillis()
)
