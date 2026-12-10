package com.iguiyo.tujian

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import com.iguiyo.tujian.ai.LocalModelManager
import com.iguiyo.tujian.data.db.AppDatabase
import com.iguiyo.tujian.data.repo.AiRepository
import com.iguiyo.tujian.data.repo.GalleryRepository
import com.iguiyo.tujian.data.repo.ModelRepository
import com.iguiyo.tujian.data.repo.PlanRepository
import com.iguiyo.tujian.data.repo.SettingsRepository
import com.iguiyo.tujian.ui.theme.ThemeManager

/** 轻量服务定位器：统一持有数据库与各模块仓库，模块之间互不直接依赖 */
object AppGraph {

    lateinit var appContext: Context
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    val database: AppDatabase get() = AppDatabase.get(appContext)

    val galleryRepository: GalleryRepository by lazy { GalleryRepository(appContext, database) }
    val planRepository: PlanRepository by lazy { PlanRepository(appContext, database) }
    val aiRepository: AiRepository by lazy { AiRepository(database) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(database) }
    val modelRepository: ModelRepository by lazy { ModelRepository(appContext, database) }
    val themeManager: ThemeManager by lazy { ThemeManager(settingsRepository) }
    val runtimeModelManager: LocalModelManager by lazy { LocalModelManager() }
}

class TujianApp : Application(), ComponentCallbacks2 {

    override fun onCreate() {
        super.onCreate()
        AppGraph.init(this)
        registerComponentCallbacks(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            // 应用退到后台/被系统回收时释放本地模型运行内存（不删除模型文件）
            AppGraph.runtimeModelManager.releaseForBackground()
        }
    }

    override fun onTerminate() {
        AppGraph.runtimeModelManager.releaseNow()
        super.onTerminate()
    }
}
