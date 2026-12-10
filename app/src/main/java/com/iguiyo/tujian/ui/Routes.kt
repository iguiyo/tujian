package com.iguiyo.tujian.ui

/** 全局路由表 */
object Routes {
    // 底部 Tab
    const val GALLERY = "gallery"
    const val PLAN = "plan"
    const val AI = "ai"
    const val PROFILE = "profile"

    // 图鉴
    const val GALLERY_DETAIL = "gallery/detail/{categoryId}"
    const val GALLERY_FIELDS = "gallery/fields/{categoryId}"
    const val RECORD_EDIT = "gallery/record/{categoryId}/{recordId}"

    fun galleryDetail(id: Long) = "gallery/detail/$id"
    fun galleryFields(id: Long) = "gallery/fields/$id"
    fun recordEdit(categoryId: Long, recordId: Long) = "gallery/record/$categoryId/$recordId"

    // 计划
    const val PLAN_DETAIL = "plan/detail/{planId}"
    fun planDetail(id: Long) = "plan/detail/$id"

    // AI
    const val AI_CHAT = "ai/chat/{sessionId}"
    const val CLOUD_CONFIG = "ai/cloud"
    const val MODEL_MANAGE = "ai/models"
    const val MODEL_DOWNLOAD = "ai/models/download"

    fun aiChat(sessionId: Long) = "ai/chat/$sessionId"

    // 我的
    const val THEME = "profile/theme"
    const val AI_SETTINGS = "profile/ai-settings"
    const val MEDIA_SETTINGS = "profile/media-settings"
    const val STORAGE_CLEAN = "profile/storage"
    const val BACKUP = "profile/backup"
    const val ABOUT = "profile/about"
}
