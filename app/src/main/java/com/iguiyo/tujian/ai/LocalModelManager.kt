package com.iguiyo.tujian.ai

import android.util.Log
import com.iguiyo.tujian.data.db.entity.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "LocalModelMgr"

enum class RuntimeStatus { IDLE, LOADING, LOADED }

/** 本地模型运行状态（仅内存态，不落库） */
data class RuntimeState(
    val status: RuntimeStatus = RuntimeStatus.IDLE,
    val modelId: Long? = null,
    val modelName: String = "",
    val error: String? = null
)

/**
 * 本地模型生命周期管理者。
 * 严格区分「释放运行内存」与「删除磁盘文件」：本类只负责前者。
 */
class LocalModelManager(
    private val engine: LlamaEngine = NativeLlamaEngine()
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(RuntimeState())
    val state: StateFlow<RuntimeState> = _state.asStateFlow()

    val nativeAvailable: Boolean get() = engine.available

    val isLoaded: Boolean get() = engine.isLoaded

    /** 当前加载的本地模型（供能力检测等 UI 使用） */
    var loadedModel: com.iguiyo.tujian.data.db.entity.LocalModelInfo? = null
        private set

    suspend fun load(
        modelId: Long,
        modelPath: String,
        modelName: String,
        settings: AppSettings
    ): Boolean = mutex.withLock {
        if (!engine.available) {
            _state.value = RuntimeState(
                status = RuntimeStatus.IDLE,
                error = "当前安装包未内置 llama.cpp 原生库，无法进行本地推理"
            )
            return false
        }
        if (!File(modelPath).exists()) {
            _state.value = RuntimeState(RuntimeStatus.IDLE, error = "模型文件不存在或已被删除")
            return false
        }
        if (engine.isLoaded) {
            withContext(Dispatchers.Default) { engine.unload() }
        }
        _state.value = RuntimeState(RuntimeStatus.LOADING, modelId, modelName)
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        val ok = withContext(Dispatchers.Default) {
            engine.load(modelPath, settings.localContextSize, threads)
        }
        _state.value = if (ok) {
            // 尝试反查完整 modelInfo 存入 loadedModel
            run {
                val repo = com.iguiyo.tujian.AppGraph.modelRepository
                loadedModel = repo.modelsSnapshot().firstOrNull { it.id == modelId }
            }
            RuntimeState(RuntimeStatus.LOADED, modelId, modelName)
        } else {
            RuntimeState(RuntimeStatus.IDLE, error = "模型加载失败，可能内存不足或文件损坏")
        }
        ok
    }

    /** 手动卸载：释放运行内存与 KV Cache，保留模型文件 */
    fun unload() {
        runCatching { engine.unload() }
        _state.value = RuntimeState()
    }

    /** 退到后台 / 被系统回收时自动释放 */
    fun releaseForBackground() {
        if (engine.isLoaded) unload()
    }

    fun releaseNow() {
        runCatching { engine.unload() }
        _state.value = RuntimeState()
    }

    /**
     * 本地离线推理。
     * ⚠️ 关键：每次 generate 前先 reset engine，清掉上一轮的 KV cache。
     * 否则 native 层会把上一轮的 history 留在 context 里，
     * Kotlin 层又把完整 history 拼进 prompt → context 爆 → segfault 闪退。
     */
    fun generate(
        turns: List<ChatTurn>,
        settings: AppSettings,
        systemPrompt: String = ""
    ): Flow<String> = flow {
        Log.i(TAG, "generate: isLoaded=${engine.isLoaded} available=${engine.available} turns=${turns.size}")
        if (!engine.isLoaded) {
            Log.e(TAG, "generate: 模型未加载")
            throw IllegalStateException("请先在「本地模型管理」中加载模型")
        }
        if (!engine.available) {
            Log.e(TAG, "generate: native library 不可用")
            throw IllegalStateException("当前安装包未内置 llama.cpp 原生库")
        }

        // ★ 关键修复：每次 generate 前 unload + reload，强制清空 KV cache
        val loaded = loadedModel
        val reloadNeeded = engine.isLoaded && turns.size > 1
        if (reloadNeeded && loaded != null) {
            Log.i(TAG, "generate: 重置 engine 清 KV cache（history 有 ${turns.size} 条）")
            withContext(Dispatchers.Default) {
                engine.unload()
                engine.load(loaded.filePath, settings.localContextSize, Runtime.getRuntime().availableProcessors().coerceIn(2, 4))
            }
        }

        val prompt = buildPrompt(turns, systemPrompt)
        val params = GenParams(
            maxTokens = settings.localMaxTokens,
            temperature = settings.localTemperature,
            topP = settings.localTopP,
            topK = settings.localTopK,
            repeatPenalty = settings.localRepeatPenalty
        )
        Log.i(TAG, "generate: prompt.length=${prompt.length}, params=$params")
        val text = withContext(Dispatchers.Default) { engine.generate(prompt, params) }
        Log.i(TAG, "generate: engine 返回 ${text.length} 字符")
        if (text.isBlank()) {
            Log.e(TAG, "generate: 模型返回空文本")
            throw IllegalStateException("模型没有返回内容")
        }
        var index = 0
        val chunk = 3
        while (index < text.length) {
            val end = (index + chunk).coerceAtMost(text.length)
            emit(text.substring(index, end))
            index = end
            delay(16)
        }
        Log.i(TAG, "generate: 完成，emit 了 ${text.length} 字符")
    }

    /** ChatML 模板，兼容 Qwen/Llama 系列常见 GGUF 模型 */
    private fun buildPrompt(turns: List<ChatTurn>, systemPrompt: String): String {
        // 截断历史：只保留最近 6 条（约 3 轮 user-assistant），防止 context 爆
        val recent = turns.takeLast(6)
        val sb = StringBuilder()
        val system = systemPrompt.ifBlank {
            "你是一个运行在安卓手机本地的中文助手。" +
            "回答必须使用简体中文，简洁、准确、友好。" +
            "禁止输出韩文、日文或其他语言，除非用户明确要求。"
        }
        sb.append("<|im_start|>system\n").append(system).append("<|im_end|>\n")
        recent.forEach { turn ->
            sb.append("<|im_start|>").append(turn.role).append("\n")
                .append(turn.content.take(2000)).append("<|im_end|>\n")
        }
        sb.append("<|im_start|>assistant\n")
        return sb.toString()
    }
}
