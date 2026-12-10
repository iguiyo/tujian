package com.iguiyo.tujian.ai

import com.iguiyo.tujian.data.db.entity.CloudAiConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class CloudAiException(
    override val message: String,
    val code: Int? = null,
    val retryable: Boolean = false
) : Exception(message)

/**
 * OpenAI 兼容协议的云端客户端。
 * 使用 HttpURLConnection + SSE 手动解析，避免引入重型网络库。
 */
object CloudAiClient {

    fun streamChat(
        config: CloudAiConfig,
        apiKey: String,
        turns: List<ChatTurn>
    ): Flow<String> = flow {
        val base = config.baseUrl.trim().trimEnd('/')
        if (base.isBlank()) throw CloudAiException("请先在「云端 AI 配置」中填写接口地址")
        if (apiKey.isBlank()) throw CloudAiException("请先填写 API Key")
        val endpoint = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
        val payload = buildPayload(config, turns)

        var attempt = 0
        var emittedAny = false
        while (true) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = config.timeoutSeconds * 1000
                    readTimeout = config.timeoutSeconds * 1000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "text/event-stream")
                    setRequestProperty("Authorization", "Bearer $apiKey")
                }
                connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }

                val code = connection.responseCode
                if (code != HttpURLConnection.HTTP_OK) {
                    val errorBody = runCatching {
                        connection.errorStream?.bufferedReader()?.use { it.readText() }
                    }.getOrNull().orEmpty()
                    throw CloudAiException(
                        messageForCode(code, errorBody),
                        code,
                        retryable = code == 429 || code >= 500
                    )
                }

                connection.inputStream.bufferedReader().use { reader ->
                    var line: String?
                    while (true) {
                        line = reader.readLine() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.substringAfter("data:").trim()
                        if (data.isEmpty()) continue
                        if (data == "[DONE]") break
                        val delta = parseDelta(data)
                        if (!delta.isNullOrEmpty()) {
                            emittedAny = true
                            emit(delta)
                        }
                    }
                }
                return@flow
            } catch (e: CloudAiException) {
                if (!emittedAny && attempt < config.maxRetries && e.retryable) {
                    attempt++
                    delay(800L * attempt)
                    continue
                }
                throw e
            } catch (e: IOException) {
                if (!emittedAny && attempt < config.maxRetries) {
                    attempt++
                    delay(800L * attempt)
                    continue
                }
                throw CloudAiException("网络请求失败：${e.message ?: "请检查网络连接"}")
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun buildPayload(config: CloudAiConfig, turns: List<ChatTurn>): String {
        val messages = JSONArray()
        if (config.systemPrompt.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", config.systemPrompt))
        }
        turns.forEach { turn ->
            if (turn.hasImages) {
                // OpenAI vision 格式: content = [{"type":"text","text":"..."},{"type":"image_url","image_url":{"url":"..."}}]
                val parts = JSONArray()
                // 先拼文本
                val textPart = turn.parts.filterIsInstance<MessagePart.Text>().joinToString(" ") { it.content }
                if (textPart.isNotBlank()) {
                    parts.put(JSONObject()
                        .put("type", "text")
                        .put("text", textPart))
                }
                // 再拼图片
                turn.parts.filterIsInstance<MessagePart.VisionImage>().forEach { img ->
                    parts.put(JSONObject()
                        .put("type", "image_url")
                        .put("image_url", JSONObject().put("url", img.base64DataUrl)))
                }
                messages.put(JSONObject().put("role", turn.role).put("content", parts))
            } else {
                messages.put(JSONObject().put("role", turn.role).put("content", turn.pureText))
            }
        }
        return JSONObject()
            .put("model", config.model)
            .put("messages", messages)
            .put("temperature", config.temperature.toDouble())
            .put("max_tokens", config.maxTokens)
            .put("top_p", config.topP.toDouble())
            .put("stream", true)
            .toString()
    }

    private fun parseDelta(data: String): String? {
        return runCatching {
            val obj = JSONObject(data)
            val choices = obj.optJSONArray("choices") ?: return null
            if (choices.length() == 0) return null
            val delta = choices.optJSONObject(0)?.optJSONObject("delta") ?: return null
            delta.optString("content", "").takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private fun messageForCode(code: Int, body: String): String {
        val detail = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message")
        }.getOrNull()?.takeIf { it.isNotBlank() }?.let { "：$it" } ?: ""
        return when (code) {
            401 -> "鉴权失败（401）：API Key 无效或已过期"
            403 -> "没有访问权限（403）$detail"
            404 -> "接口地址不正确（404），请检查 Base URL$detail"
            429 -> "请求过于频繁（429），请稍后重试"
            in 500..599 -> "服务端错误（$code）$detail"
            else -> "请求失败（$code）$detail"
        }
    }
}
