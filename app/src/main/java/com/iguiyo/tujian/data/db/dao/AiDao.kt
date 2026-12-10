package com.iguiyo.tujian.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.iguiyo.tujian.data.db.entity.AiMessage
import com.iguiyo.tujian.data.db.entity.AiSession
import com.iguiyo.tujian.data.db.entity.AppSettings
import com.iguiyo.tujian.data.db.entity.CloudAiConfig
import com.iguiyo.tujian.data.db.entity.LocalModelInfo
import kotlinx.coroutines.flow.Flow

@Dao
interface AiDao {
    @Query("SELECT * FROM ai_session ORDER BY updatedAt DESC")
    fun observeSessions(): Flow<List<AiSession>>

    @Query("SELECT * FROM ai_session WHERE id = :id")
    suspend fun getSession(id: Long): AiSession?

    @Query("SELECT * FROM ai_session ORDER BY updatedAt DESC")
    suspend fun getAllSessionsOnce(): List<AiSession>

    @Insert
    suspend fun insertSession(item: AiSession): Long

    @Update
    suspend fun updateSession(item: AiSession)

    @Query("DELETE FROM ai_session WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Query("DELETE FROM ai_session")
    suspend fun clearSessions()

    @Query("SELECT * FROM ai_message WHERE sessionId = :sessionId ORDER BY id ASC")
    fun observeMessages(sessionId: Long): Flow<List<AiMessage>>

    @Query("SELECT * FROM ai_message WHERE sessionId = :sessionId ORDER BY id ASC")
    suspend fun getMessages(sessionId: Long): List<AiMessage>

    @Query("SELECT * FROM ai_message ORDER BY sessionId ASC, id ASC")
    suspend fun getAllMessagesOnce(): List<AiMessage>

    @Insert
    suspend fun insertMessage(item: AiMessage): Long

    @Query("UPDATE ai_message SET content = :content WHERE id = :id")
    suspend fun updateMessageContent(id: Long, content: String)

    @Query("DELETE FROM ai_message WHERE sessionId = :sessionId")
    suspend fun clearMessages(sessionId: Long)

    @Query("DELETE FROM ai_message")
    suspend fun clearAllMessages()
}

@Dao
interface ModelDao {
    @Query("SELECT * FROM local_model ORDER BY importedAt DESC")
    fun observeAll(): Flow<List<LocalModelInfo>>

    @Query("SELECT * FROM local_model ORDER BY importedAt DESC")
    suspend fun getAllOnce(): List<LocalModelInfo>

    @Query("SELECT * FROM local_model WHERE id = :id")
    suspend fun getById(id: Long): LocalModelInfo?

    @Insert
    suspend fun insert(item: LocalModelInfo): Long

    @Query("UPDATE local_model SET verified = :verified WHERE id = :id")
    suspend fun setVerified(id: Long, verified: Boolean)

    @Query("DELETE FROM local_model WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM local_model")
    suspend fun clear()
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun observe(): Flow<AppSettings?>

    @Query("SELECT * FROM app_settings WHERE id = 1")
    suspend fun get(): AppSettings?

    @Insert
    suspend fun insert(item: AppSettings)

    @Update
    suspend fun update(item: AppSettings)

    @Query("SELECT * FROM cloud_ai_config WHERE id = 1")
    fun observeCloudConfig(): Flow<CloudAiConfig?>

    @Query("SELECT * FROM cloud_ai_config WHERE id = 1")
    suspend fun getCloudConfig(): CloudAiConfig?

    @Insert
    suspend fun insertCloudConfig(item: CloudAiConfig)

    @Update
    suspend fun updateCloudConfig(item: CloudAiConfig)
}
