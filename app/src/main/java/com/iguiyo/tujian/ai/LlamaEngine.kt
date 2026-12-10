package com.iguiyo.tujian.ai

/** 统一的对话轮次 */
data class ChatTurn(val role: String, val content: String)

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
        if (!available) return false
        return runCatching {
            handle = LlamaNative.init(modelPath, contextSize, threads)
            handle != 0L
        }.getOrDefault(false)
    }

    override fun unload() {
        if (handle != 0L) {
            runCatching { LlamaNative.free(handle) }
            handle = 0L
        }
    }

    override fun generate(prompt: String, params: GenParams): String {
        if (handle == 0L) return ""
        return runCatching {
            LlamaNative.generate(
                handle,
                prompt,
                params.maxTokens,
                params.temperature,
                params.topP,
                params.topK,
                params.repeatPenalty
            )
        }.getOrDefault("")
    }
}
