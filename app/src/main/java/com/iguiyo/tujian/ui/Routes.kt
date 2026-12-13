package com.iguiyo.tujian.ui

/** 全局路由表 */
object Routes {
    // 底部 Tab
    const val GALLERY = "gallery"
    const val SELF = "self"
    const val AI = "ai"
    const val SETTINGS = "settings"

    // 图鉴
    const val GALLERY_DETAIL = "gallery/detail/{categoryId}"
    const val GALLERY_FIELDS = "gallery/fields/{categoryId}"
    const val RECORD_EDIT = "gallery/record/{categoryId}/{recordId}"

    fun galleryDetail(id: Long) = "gallery/detail/$id"
    fun galleryFields(id: Long) = "gallery/fields/$id"
    fun recordEdit(categoryId: Long, recordId: Long) = "gallery/record/$categoryId/$recordId"

    // self 二级模块（「今日计划」已是 self 首页）
    const val SELF_FITNESS = "self/fitness"
    const val SELF_DIET = "self/diet"
    const val SELF_DEV = "self/dev"
    const val SELF_MEDIA = "self/media"
    const val SELF_GAME = "self/game"
    const val SELF_CONSULT = "self/consult"
    const val SELF_MODULE = "self/module/{moduleKey}"
    const val PLAN_DETAIL = "self/plan/detail/{planId}"

    fun selfFitness() = SELF_FITNESS
    fun selfDiet() = SELF_DIET
    fun selfDev() = SELF_DEV
    fun selfMedia() = SELF_MEDIA
    fun selfGame() = SELF_GAME
    fun selfConsult() = SELF_CONSULT
    fun selfModule(key: String) = "self/module/$key"
    fun planDetail(id: Long) = "self/plan/detail/$id"

    // AI
    const val AI_CHAT = "ai/chat/{sessionId}"
    const val MODEL_MANAGE = "ai/models"
    const val MODEL_DOWNLOAD = "ai/models/download"

    fun aiChat(sessionId: Long) = "ai/chat/$sessionId"

    // 设置
    const val THEME = "settings/theme"
    const val AI_SETTINGS = "settings/ai-settings"
    const val MEDIA_SETTINGS = "settings/media-settings"
    const val STORAGE_CLEAN = "settings/storage"
    const val EXPORT_FILES = "settings/exports"
    const val BACKUP = "settings/backup"
    const val ABOUT = "settings/about"
}
