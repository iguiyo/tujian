package com.iguiyo.tujian.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** HuggingFace 搜索到的 GGUF 模型预览项（也兼容 ModelScope 返回结构） */
data class HfModelPreview(
    val repoId: String,       // "Qwen/Qwen2.5-0.5B-Instruct-GGUF"
    val modelId: String,
    val author: String?,
    val downloads: Long,
    val likes: Long,
    val tags: List<String>,
    val pipelineTag: String?,
    val coverImage: String?
)

/** 模型仓库里的 .gguf 文件选项 */
data class HfGgufFile(
    val fileName: String,
    val sizeBytes: Long
)

/** 搜索/拉取仓库文件（HuggingFace + HF Mirror 支持相同 API；ModelScope 结构不同暂兼容基础字段） */
object HfModelApi {

    private const val TIMEOUT = 15000

    private fun baseUrlFor(source: ModelSource) = when (source) {
        ModelSource.HUGGING_FACE -> "https://huggingface.co"
        ModelSource.HF_MIRROR -> "https://hf-mirror.com"
        ModelSource.MODEL_SCOPE -> "https://modelscope.cn"
    }

    private fun sourceTagFor(source: ModelSource) = when (source) {
        ModelSource.HUGGING_FACE -> "huggingface.co"
        ModelSource.HF_MIRROR -> "hf-mirror.com"
        ModelSource.MODEL_SCOPE -> "modelscope.cn"
    }

    /** 搜索 GGUF 模型 */
    suspend fun search(
        keyword: String,
        source: ModelSource = ModelSource.HUGGING_FACE,
        limit: Int = 20
    ): List<HfModelPreview> = withContext(Dispatchers.IO) {
        val base = baseUrlFor(source)
        val q = keyword.trim().ifBlank { "qwen" }
        val url = when (source) {
            // HF 系列用 HuggingFace API 端点（HF Mirror 也兼容）
            ModelSource.HUGGING_FACE, ModelSource.HF_MIRROR ->
                "$base/api/models?search=${java.net.URLEncoder.encode(q, "UTF-8")}" +
                "&filter=gguf&limit=$limit&sort=downloads&direction=-1"
            // ModelScope 用自己的 API v1
            ModelSource.MODEL_SCOPE ->
                "$base/api/v1/models?search=${java.net.URLEncoder.encode(q, "UTF-8")}" +
                "&page_size=$limit&sort=downloads&direction=-1"
        }
        runCatching {
            val arr = getJsonArray(url)
            parseArray(arr, source)
        }.getOrElse { emptyList() }
    }

    /** 拉取仓库 .gguf 文件 */
    suspend fun listGgufFiles(
        repoId: String,
        source: ModelSource = ModelSource.HUGGING_FACE
    ): List<HfGgufFile> = withContext(Dispatchers.IO) {
        val base = baseUrlFor(source)
        val url = when (source) {
            ModelSource.HUGGING_FACE, ModelSource.HF_MIRROR ->
                "$base/api/models/${java.net.URLEncoder.encode(repoId, "UTF-8")}"
            ModelSource.MODEL_SCOPE ->
                "$base/api/v1/models/${java.net.URLEncoder.encode(repoId, "UTF-8")}"
        }
        runCatching {
            val o = getJsonObject(url)
            val siblings = o.optJSONArray("siblings")
                ?: o.optJSONArray("files")
                ?: return@withContext emptyList<HfGgufFile>()
            val result = ArrayList<HfGgufFile>()
            for (i in 0 until siblings.length()) {
                val s = siblings.getJSONObject(i)
                val name = s.optString("rfilename", s.optString("Name", ""))
                if (name.endsWith(".gguf", ignoreCase = true)) {
                    result += HfGgufFile(
                        fileName = name,
                        sizeBytes = s.optLong("size", s.optLong("Size", 0L))
                    )
                }
            }
            result.sortBy { it.fileName }
            result
        }.getOrElse { emptyList() }
    }

    private fun parseArray(arr: JSONArray, source: ModelSource): List<HfModelPreview> {
        val list = ArrayList<HfModelPreview>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list += HfModelPreview(
                repoId = o.optString("id", o.optString("modelId", "")),
                modelId = o.optString("modelId", o.optString("id", "")).substringAfter('/'),
                author = o.optString("author", o.optString("org_name", "")).takeIf { it.isNotBlank() },
                downloads = o.optLong("downloads", o.optLong("Downloads", 0L)),
                likes = o.optLong("likes", o.optLong("Likes", 0L)),
                tags = o.optJSONArray("tags")?.let { j ->
                    (0 until j.length()).map { j.getString(it) }
                } ?: emptyList(),
                pipelineTag = o.optString("pipeline_tag", "").takeIf { it.isNotBlank() },
                coverImage = sourceTagFor(source)
            )
        }
        return list
    }

    private fun getJsonArray(urlStr: String): JSONArray {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.setRequestProperty("User-Agent", "Tujian/1.0")
        conn.setRequestProperty("Accept", "application/json")
        conn.connectTimeout = TIMEOUT
        conn.readTimeout = TIMEOUT
        conn.instanceFollowRedirects = true
        val code = conn.responseCode
        if (code !in 200..299) throw RuntimeException("HTTP $code")
        return conn.inputStream.bufferedReader().use { JSONArray(it.readText()) }
    }

    private fun getJsonObject(urlStr: String): JSONObject {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.setRequestProperty("User-Agent", "Tujian/1.0")
        conn.setRequestProperty("Accept", "application/json")
        conn.connectTimeout = TIMEOUT
        conn.readTimeout = TIMEOUT
        conn.instanceFollowRedirects = true
        val code = conn.responseCode
        if (code !in 200..299) throw RuntimeException("HTTP $code")
        return conn.inputStream.bufferedReader().use { JSONObject(it.readText()) }
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0) return "未知"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var v = bytes.toDouble(); var i = 0
        while (v >= 1024 && i < units.size - 1) { v /= 1024; i++ }
        return "%.1f %s".format(v, units[i])
    }
}
