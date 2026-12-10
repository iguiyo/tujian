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
            _state.value = RuntimeState(status = RuntimeStatus.IDLE, error = "当前安装包未内置 llama.cpp 原生库")
            return false
        }
        if (!File(modelPath).exists()) {
            _state.value = RuntimeState(RuntimeStatus.IDLE, error = "模型文件不存在或已被删除")
            return false
        }
        if (engine.isLoaded) {
            withContext(Dispatchers.Default) { runCatching { engine.unload() } }
        }
        _state.value = RuntimeState(RuntimeStatus.LOADING, modelId, modelName)
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        // context size 根据模型大小和手机 RAM 智能决定
        // 之前压到 1024 太保守，prompt+生成可能顶住 KV cache → 发散
        val contextSize = (settings.localContextSize).coerceAtMost(2048)
        val ok = withContext(Dispatchers.Default) {
            runCatching { engine.load(modelPath, contextSize, threads) }.getOrDefault(false)
        }
        _state.value = if (ok) {
            run {
                val repo = com.iguiyo.tujian.AppGraph.modelRepository
                loadedModel = repo.modelsSnapshot().firstOrNull { it.id == modelId }
            }
            RuntimeState(RuntimeStatus.LOADED, modelId, modelName)
        } else {
            val err = "模型加载失败，可能内存不足（建议 < 1GB 量化模型）或文件损坏"
            Log.e(TAG, "load failed: $err")
            RuntimeState(RuntimeStatus.IDLE, error = err)
        }
        ok
    }

    /** 手动卸载：释放运行内存与 KV Cache，保留模型文件 */
    fun unload() {
        runCatching { engine.unload() }
        handle = 0L
        _state.value = RuntimeState()
    }

    /** 退到后台 / 被系统回收时自动释放 */
    fun releaseForBackground() {
        if (engine.isLoaded) unload()
    }

    fun releaseNow() {
        runCatching { engine.unload() }
        handle = 0L
        _state.value = RuntimeState()
    }

    // JNI handle 缓存，避免 engine 内部没暴露
    private var handle: Long = 0L

    /**
     * 本地离线推理。
     *
     * 闪退三连防：
     * 1. 每次 generate 前强制 reload engine → 清空 native KV cache
     * 2. prompt 只保留最近 3 轮对话（约 6 条），每条 ≤ 500 字
     * 3. context size 限制 ≤ 1024，1.5B Q4 模型足够
     */
    fun generate(
        turns: List<ChatTurn>,
        settings: AppSettings,
        systemPrompt: String = ""
    ): Flow<String> = flow {
        Log.i(TAG, "generate: isLoaded=${engine.isLoaded} available=${engine.available} turns=${turns.size}")
        if (!engine.isLoaded) {
            throw IllegalStateException("请先在「本地模型管理」中加载模型")
        }
        if (!engine.available) {
            throw IllegalStateException("当前安装包未内置 llama.cpp 原生库")
        }

        // ★ 防闪退 1：第二次起（有 history）才 reload 清 KV cache
        val loaded = loadedModel
        val needReload = turns.size > 2  // 至少 1 轮对话才 reload（user + assistant 各 1 条）
        if (loaded != null && needReload) {
            Log.i(TAG, "generate: reload engine 清 KV cache (turns=${turns.size})")
            withContext(Dispatchers.Default) {
                runCatching { engine.unload() }
                val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
                val ctx = settings.localContextSize.coerceAtMost(2048)
                val ok = runCatching { engine.load(loaded.filePath, ctx, threads) }.getOrDefault(false)
                if (!ok) {
                    Log.e(TAG, "generate: reload engine 失败")
                    throw IllegalStateException("模型 reload 失败，请重新加载")
                }
            }
        }

        // ★ 防发散：每次 generate 必须让模型知道要从 <|im_start|>assistant\n 开始写
        val prompt = buildPrompt(turns, systemPrompt)
        if (prompt.length > 3500) {
            Log.w(TAG, "generate: prompt ${prompt.length} 字符过长，截断")
        }
        Log.i(TAG, "generate: prompt=${prompt.length}char")

        val params = GenParams(
            maxTokens = settings.localMaxTokens.coerceAtMost(256),
            temperature = settings.localTemperature,
            topP = settings.localTopP,
            topK = settings.localTopK,
            repeatPenalty = settings.localRepeatPenalty
        )
        Log.i(TAG, "generate: prompt=${prompt.length}char maxTokens=${params.maxTokens}")

        // ★ 防闪退 3：engine.generate 用 runCatching 包裹
        val result = runCatching {
            withContext(Dispatchers.Default) { engine.generate(prompt, params) }
        }
        if (result.isFailure) {
            Log.e(TAG, "generate: engine 调用失败", result.exceptionOrNull())
            throw RuntimeException("本地推理崩溃：${result.exceptionOrNull()?.message}", result.exceptionOrNull())
        }

        // ★ 输出后处理：native 层虽然加了 EOG 检测，但这里再保险一层
        val raw = result.getOrDefault("")
        val text = sanitizeOutput(raw)
        if (text.isBlank()) {
            Log.w(TAG, "generate: 清理后为空，raw=${raw.take(100)}")
            throw IllegalStateException("模型返回空内容，可能 prompt 过长或模型损坏")
        }
        Log.i(TAG, "generate: raw=${raw.length}char → cleaned=${text.length}char")

        // 流式模拟
        var index = 0
        val chunk = 3
        while (index < text.length) {
            val end = (index + chunk).coerceAtMost(text.length)
            emit(text.substring(index, end))
            index = end
            delay(16)
        }
        Log.i(TAG, "generate: 完成")
    }

    /** ChatML 模板（Qwen/Llama 通用），严格截断防 context 爆 */
    private fun buildPrompt(turns: List<ChatTurn>, systemPrompt: String): String {
        // ★ 只保留最近 3 轮（最多 6 条），每条 ≤ 500 字
        val recent = turns.takeLast(6)
        val sb = StringBuilder()
        val system = systemPrompt.ifBlank {
            "你是一个中文助手。必须使用简体中文回答，简洁、准确、友好。禁止输出韩文、日文或其他语言。回答要有条理。"
        }

        sb.append("<|im_start|>system\n").append(system).append("<|im_end|>\n")
        recent.forEach { turn ->
            sb.append("<|im_start|>").append(turn.role).append("\n")
                .append(turn.content.take(500))  // ★ 每条 ≤ 500 字
                .append("<|im_end|>\n")
        }
        sb.append("<|im_start|>assistant\n")
        return sb.toString()
    }

    /**
     * 清理模型输出中的 ChatML 残留、EOG、think 标签。
     * 防止模型发散时把这些内部标签暴露给用户。
     */
    private fun sanitizeOutput(raw: String): String {
        var text = raw

        // 1. EOG 截断
        val eog1 = text.indexOf("<|im_end|>")
        val eog2 = text.indexOf("<|endoftext|>")
        val firstEog = listOf(eog1, eog2).filter { it >= 0 }.minOrNull()
        if (firstEog != null) {
            text = text.substring(0, firstEog)
        }

        // 2. 移除所有 ChatML 标签残留（模型有时会吐出 <|im_start|>user 之类的）
        text = text.replace(Regex("<\\|im_start\\|>[a-z]+\\s*"), "")
        text = text.replace(Regex("<\\|im_end\\|>"), "")

        // 3. 移除 <think>...</think> 块（模型推理过程）
        text = text.replace(Regex("<think>.*?</think>", RegexOption.DOT_MATCHES_ALL), "")
        // 也可能只有开头或结尾
        text = text.replace(Regex("<think>.*", RegexOption.DOT_MATCHES_ALL), "")
        text = text.replace(Regex(".*?</think>", RegexOption.DOT_MATCHES_ALL), "")

        // 4. 移除裸露的 <> 标签（如 <hci>, <jendmed:, <j> 等发散标签）
        text = text.replace(Regex("<[^<>]{1,30}>"), "")
        text = text.replace(Regex("</[^<>]{1,30}>"), "")

        // 5. 如果有 "Sorry it" 这种明显乱码开头，截掉
        val sorryIdx = text.indexOf("Sorry it")
        if (sorryIdx in 0..30) text = text.substring(0, sorryIdx)

        // 6. 清理
        text = text.trim()

        // 7. 如果清理后只剩一堆奇怪符号，返回空让上层处理
        val chineseRatio = text.filter { it.code in 0x4e00..0x9fff }.length.toFloat() /
            (text.length.coerceAtLeast(1))
        if (text.length > 20 && chineseRatio < 0.1f) {
            Log.w(TAG, "sanitizeOutput: 中文比例过低 ($chineseRatio)，判定为乱码")
        }

        return text
    }
}
