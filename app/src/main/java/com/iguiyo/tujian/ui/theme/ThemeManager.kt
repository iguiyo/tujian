package com.iguiyo.tujian.ui.theme

import com.iguiyo.tujian.data.repo.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** 全局主题管理：任意页面切换后，由根组合函数订阅设置流自动重组 */
class ThemeManager(private val repository: SettingsRepository) {

    val themeId: Flow<String> = repository.settings
        .map { it.themeId }
        .distinctUntilChanged()

    val dynamicColor: Flow<Boolean> = repository.settings
        .map { it.dynamicColor }
        .distinctUntilChanged()

    val performanceMode: Flow<Boolean> = repository.settings
        .map { it.performanceMode }
        .distinctUntilChanged()

    suspend fun setTheme(id: String) {
        repository.update { it.copy(themeId = id) }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        repository.update { it.copy(dynamicColor = enabled) }
    }

    suspend fun setPerformanceMode(enabled: Boolean) {
        repository.update { it.copy(performanceMode = enabled) }
    }
}
