package com.iguiyo.tujian.data.repo

import com.iguiyo.tujian.data.db.AppDatabase
import com.iguiyo.tujian.data.db.entity.AppSettings
import com.iguiyo.tujian.data.db.entity.CloudAiConfig
import com.iguiyo.tujian.util.CryptoUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** 设置仓库：全局设置 + 云端 AI 配置（密钥加密存储） */
class SettingsRepository(private val db: AppDatabase) {

    private val dao = db.settingsDao()

    val settings: Flow<AppSettings> = dao.observe()
        .map { it ?: AppSettings() }
        .distinctUntilChanged()

    val cloudConfig: Flow<CloudAiConfig> = dao.observeCloudConfig()
        .map { it ?: CloudAiConfig() }
        .distinctUntilChanged()

    /** 首次启动时补齐单行记录 */
    suspend fun ensureDefaults() {
        if (dao.get() == null) dao.insert(AppSettings())
        if (dao.getCloudConfig() == null) dao.insertCloudConfig(CloudAiConfig())
    }

    suspend fun current(): AppSettings = dao.get() ?: AppSettings().also { dao.insert(it) }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        val current = current()
        dao.update(transform(current))
    }

    suspend fun currentCloud(): CloudAiConfig =
        dao.getCloudConfig() ?: CloudAiConfig().also { dao.insertCloudConfig(it) }

    suspend fun updateCloud(transform: (CloudAiConfig) -> CloudAiConfig) {
        val current = currentCloud()
        dao.updateCloudConfig(transform(current))
    }

    /** 读取明文密钥 */
    fun apiKeyOf(config: CloudAiConfig): String = CryptoUtils.decrypt(config.apiKeyCipher)

    /** 保存密钥（自动加密） */
    suspend fun saveApiKey(plain: String) {
        val cipher = CryptoUtils.encrypt(plain)
        updateCloud { it.copy(apiKeyCipher = cipher) }
    }
}
