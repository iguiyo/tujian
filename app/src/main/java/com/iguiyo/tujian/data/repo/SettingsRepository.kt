package com.iguiyo.tujian.data.repo

import com.iguiyo.tujian.data.db.AppDatabase
import com.iguiyo.tujian.data.db.entity.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** 设置仓库：全局设置（本地离线，无云端配置） */
class SettingsRepository(private val db: AppDatabase) {

    private val dao = db.settingsDao()

    val settings: Flow<AppSettings> = dao.observe()
        .map { it ?: AppSettings() }
        .distinctUntilChanged()

    /** 首次启动时补齐单行记录 */
    suspend fun ensureDefaults() {
        if (dao.get() == null) dao.insert(AppSettings())
    }

    suspend fun current(): AppSettings = dao.get() ?: AppSettings().also { dao.insert(it) }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        val current = current()
        dao.update(transform(current))
    }
}
