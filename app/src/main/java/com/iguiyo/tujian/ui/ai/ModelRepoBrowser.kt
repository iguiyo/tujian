package com.iguiyo.tujian.ui.ai

import com.iguiyo.tujian.ai.ModelSource
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * 拉取模型仓库里的 .gguf 文件列表。
 *
 * 推荐列表里的文件名是写死的，上游仓库改名/换量化就会 404；
 * 这里直接问仓库要真实文件名，用户点选即可，从根上避免猜错。
 */
internal object ModelRepoBrowser {

    /** @throws IOException / IllegalArgumentException，message 可直接展示给用户 */
    fun listGguf(repo: String, source: ModelSource): List<String> {
        val id = repo.trim().trimEnd('/')
        if (id.isBlank()) throw IllegalArgumentException("请先填写仓库 ID")
        if (id.startsWith("http://") || id.startsWith("https://")) {
            throw IllegalArgumentException("完整直链不支持列目录，请直接填写文件名")
        }
        return when (source) {
            ModelSource.MODEL_SCOPE -> listFromModelScope(id)
            ModelSource.HUGGING_FACE -> listFromHuggingFace("https://huggingface.co", id)
            ModelSource.HF_MIRROR -> listFromHuggingFace("https://hf-mirror.com", id)
        }
    }

    private fun listFromHuggingFace(host: String, id: String): List<String> {
        val json = JSONObject(httpText("$host/api/models/$id"))
        val siblings = json.optJSONArray("siblings") ?: return emptyList()
        return (0 until siblings.length())
            .mapNotNull { i -> siblings.optJSONObject(i)?.optString("rfilename") }
            .filter { it.endsWith(".gguf", ignoreCase = true) }
            .sorted()
    }

    private fun listFromModelScope(id: String): List<String> {
        val json = JSONObject(
            httpText("https://modelscope.cn/api/v1/models/$id/repo/files?Revision=master&Root=")
        )
        val files = json.optJSONObject("Data")?.optJSONArray("Files") ?: return emptyList()
        return (0 until files.length())
            .mapNotNull { i -> files.optJSONObject(i)?.optString("Path") }
            .filter { it.endsWith(".gguf", ignoreCase = true) }
            .sorted()
    }

    private fun httpText(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "TujianApp/1.0")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IOException("HTTP $code：仓库不存在、未公开或网络被限制")
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
