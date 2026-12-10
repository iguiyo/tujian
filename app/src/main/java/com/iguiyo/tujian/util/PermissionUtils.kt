package com.iguiyo.tujian.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/** 权限统一申请：全部按需触发，不主动打扰用户 */
object PermissionUtils {

    fun notifications(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.POST_NOTIFICATIONS else null

    fun camera(): String = Manifest.permission.CAMERA

    fun recordAudio(): String = Manifest.permission.RECORD_AUDIO

    /** 读取媒体权限（分区存储适配） */
    fun mediaRead(kind: MediaKind = MediaKind.IMAGE): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            when (kind) {
                MediaKind.IMAGE -> Manifest.permission.READ_MEDIA_IMAGES
                MediaKind.VIDEO -> Manifest.permission.READ_MEDIA_VIDEO
                MediaKind.AUDIO -> Manifest.permission.READ_MEDIA_AUDIO
            }
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    enum class MediaKind { IMAGE, VIDEO, AUDIO }

    fun granted(context: Context, permission: String?): Boolean {
        if (permission == null) return true
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }
}
