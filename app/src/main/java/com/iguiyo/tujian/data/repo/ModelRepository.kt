package com.iguiyo.tujian.data.repo

import android.content.Context
import com.iguiyo.tujian.data.db.AppDatabase
import com.iguiyo.tujian.data.db.entity.LocalModelInfo
import com.iguiyo.tujian.util.FileUtils
import kotlinx.coroutines.flow.Flow
import java.io.File

/** 本地模型清单仓库（只管理磁盘文件与数据库记录，不涉及运行内存） */
class ModelRepository(
    private val context: Context,
    private val db: AppDatabase
) {
    private val dao = db.modelDao()

    val models: Flow<List<LocalModelInfo>> = dao.observeAll()

    suspend fun add(item: LocalModelInfo): Long = dao.insert(item)

    suspend fun modelsSnapshot(): List<LocalModelInfo> = dao.getAllOnce()

    suspend fun get(id: Long): LocalModelInfo? = dao.getById(id)

    suspend fun setVerified(id: Long, verified: Boolean) = dao.setVerified(id, verified)

    /** 绑定视觉模型的 mmproj 伴随文件路径（下载完成后调用） */
    suspend fun setMmproj(id: Long, path: String) = dao.setMmproj(id, path)

    /** 删除模型：删除磁盘 GGUF 文件 + 数据库记录 */
    suspend fun remove(item: LocalModelInfo) {
        runCatching { File(item.filePath).delete() }
        item.mmprojPath?.let { runCatching { File(it).delete() } }
        dao.deleteById(item.id)
    }

    suspend fun clear() {
        dao.getAllOnce().forEach { item ->
            runCatching { File(item.filePath).delete() }
            item.mmprojPath?.let { runCatching { File(it).delete() } }
        }
        dao.clear()
    }

    fun sha256(file: File): String? = FileUtils.sha256(file)
}
