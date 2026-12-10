package com.iguiyo.tujian.ai

import android.util.Log

/** 多模态消息片段 */
sealed interface MessagePart {
    val textHint: String
    data class VisionImage(val base64DataUrl: String, override val textHint: String = "[图片]") : MessagePart
    data class Text(val content: String) : MessagePart {
        override val textHint: String = content
    }
}

/** 统一的对话轮次（支持多模态 parts + 纯文本 content 双轨） */
data class ChatTurn(
    val role: String,
    val content: String = "",
    val parts: List<MessagePart> = emptyList()
) {
    /** 本地/旧接口兼容：提取纯文本 */
    val pureText: String
        get() = if (content.isNotBlank()) content else parts
            .filterIsInstance<MessagePart.Text>()
            .joinToString(" ") { it.content }

    val hasImages: Boolean get() = parts.any { it is MessagePart.VisionImage }
}

/** 推理参数 */
data class GenParams(
    val maxTokens: Int = 512,
    val temperature: Float = 0.7f,
    val topP: Float = 0.9f,
    val topK: Int = 40,
    val repeatPenalty: Float = 1.1f
)

/** llama.cpp 推理引擎抽象，便于替换/测试 */
interface LlamaEngine {
    val available: Boolean
    val isLoaded: Boolean
    fun load(modelPath: String, contextSize: Int, threads: Int): Boolean
    fun unload()
    fun generate(prompt: String, params: GenParams): String
}

private const val TAG = "LlamaEngine"

/**
 * JNI 桥接层。
 * 原生库 libllama_jni.so 由 app/src/main/cpp 提供，需安装 NDK 并使用
 * ./gradlew assembleRelease -PwithLlama=true 编译；未编译时自动降级，不影响其他功能。
 */
object LlamaNative {

    val available: Boolean by lazy {
        runCatching { System.loadLibrary("llama_jni") }.isSuccess
    }

    external fun init(modelPath: String, contextSize: Int, threads: Int): Long

    external fun free(handle: Long)

    external fun generate(
        handle: Long,
        prompt: String,
        maxTokens: Int,
        temperature: Float,
        topP: Float,
        topK: Int,
        repeatPenalty: Float
    ): String
}

class NativeLlamaEngine : LlamaEngine {

    private var handle: Long = 0L

    override val available: Boolean get() = LlamaNative.available
    override val isLoaded: Boolean get() = handle != 0L

    override fun load(modelPath: String, contextSize: Int, threads: Int): Boolean {
        if (!available) {
            Log.e(TAG, "load: native library 不可用 (libllama_jni.so 未加载)")
            return false
        }
        val result = runCatching {
            handle = LlamaNative.init(modelPath, contextSize, threads)
            handle != 0L
        }
        if (result.isFailure) {
            Log.e(TAG, "load: JNI init 失败 path=$modelPath ctx=$contextSize threads=$threads", result.exceptionOrNull())
            handle = 0L
            return false
        }
        if (handle == 0L) {
            Log.e(TAG, "load: JNI init 返回 handle=0 (模型加载失败，可能文件损坏或内存不足)")
        } else {
            Log.i(TAG, "load: 成功 handle=$handle")
        }
        return handle != 0L
    }

    override fun unload() {
        if (handle != 0L) {
            runCatching { LlamaNative.free(handle) }
            handle = 0L
            Log.i(TAG, "unload: done")
        }
    }

    override fun generate(prompt: String, params: GenParams): String {
        if (handle == 0L) {
            Log.e(TAG, "generate: handle=0 (模型未加载)")
            throw IllegalStateException("模型未加载，请先加载本地模型")
        }
        val result = runCatching {
            LlamaNative.generate(
                handle,
                prompt,
                params.maxTokens,
                params.temperature,
                params.topP,
                params.topK,
                params.repeatPenalty
            )
        }
        return if (result.isSuccess) {
            val text = result.getOrNull().orEmpty()
            Log.i(TAG, "generate: 返回 ${text.length} 字符")
            text
        } else {
            Log.e(TAG, "generate: JNI 调用失败", result.exceptionOrNull())
            throw RuntimeException("本地推理失败：${result.exceptionOrNull()?.message}", result.exceptionOrNull())
        }
    }
}
