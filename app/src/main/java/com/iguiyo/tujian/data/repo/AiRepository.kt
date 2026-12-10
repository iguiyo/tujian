package com.iguiyo.tujian.data.repo

import com.iguiyo.tujian.data.db.AppDatabase
import com.iguiyo.tujian.data.db.entity.AiMessage
import com.iguiyo.tujian.data.db.entity.AiSession
import com.iguiyo.tujian.data.model.AiMode
import com.iguiyo.tujian.data.model.MessageRole
import kotlinx.coroutines.flow.Flow

/** AI 模块仓库：会话与消息 */
class AiRepository(private val db: AppDatabase) {

    private val dao = db.aiDao()

    val sessions: Flow<List<AiSession>> = dao.observeSessions()

    fun messages(sessionId: Long): Flow<List<AiMessage>> = dao.observeMessages(sessionId)

    suspend fun session(id: Long): AiSession? = dao.getSession(id)

    suspend fun createSession(title: String, mode: AiMode, modelName: String): Long =
        dao.insertSession(AiSession(title = title, mode = mode, modelName = modelName))

    suspend fun renameSession(item: AiSession, title: String) =
        dao.updateSession(item.copy(title = title, updatedAt = System.currentTimeMillis()))

    suspend fun touchSession(item: AiSession) =
        dao.updateSession(item.copy(updatedAt = System.currentTimeMillis()))

    suspend fun deleteSession(id: Long) {
        dao.clearMessages(id)
        dao.deleteSession(id)
    }

    suspend fun addMessage(sessionId: Long, role: MessageRole, content: String): Long =
        dao.insertMessage(AiMessage(sessionId = sessionId, role = role, content = content))

    suspend fun updateMessage(id: Long, content: String) = dao.updateMessageContent(id, content)

    suspend fun history(sessionId: Long): List<AiMessage> = dao.getMessages(sessionId)

    suspend fun clearAllDialog() {
        dao.clearAllMessages()
        dao.clearSessions()
    }

    suspend fun clearAllSessionsOnly() {
        dao.clearAllMessages()
        dao.clearSessions()
    }
}
