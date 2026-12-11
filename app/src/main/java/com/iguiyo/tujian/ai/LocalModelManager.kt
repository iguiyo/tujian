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
 *
 * 关于上下文：JNI 层每次 generate 前都会清空 KV cache，
 * 因此这里不需要为了清缓存反复 unload/reload 引擎（那会导致状态混乱和闪退）。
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
        // 低配设备上下文 1024~2048；prompt 超长时由 JNI 侧按 token 裁剪，不会顶爆 KV cache
        val contextSize = settings.localContextSize.coerceIn(512, 2048)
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
        loadedModel = null
        _state.value = RuntimeState()
    }

    /** 退到后台 / 被系统回收时自动释放 */
    fun releaseForBackground() {
        if (engine.isLoaded) unload()
    }

    fun releaseNow() {
        runCatching { engine.unload() }
        loadedModel = null
        _state.value = RuntimeState()
    }

    /**
     * 本地离线推理。
     *
     * 稳定性要点：
     * 1. JNI 每次生成前 llama_memory_clear 清空 KV cache，位置永远从 0 开始
     * 2. prompt 只保留最近若干轮、限制字符数，JNI 再按 token 上限裁剪，避免 context 溢出
     * 3. 历史消息中的 [THINK]/[STATS] 等内部标记不会进入 prompt（见 buildPrompt）
     */
    fun generate(
        turns: List<ChatTurn>,
        settings: AppSettings,
        systemPrompt: String = ""
    ): Flow<String> = flow {
        Log.i(TAG, "generate: isLoaded=${engine.isLoaded} available=${engine.available} turns=${turns.size}")
        if (!engine.available) {
            throw IllegalStateException("当前安装包未内置 llama.cpp 原生库")
        }
        if (!engine.isLoaded) {
            throw IllegalStateException("请先在「本地模型管理」中加载模型")
        }

        val contextSize = settings.localContextSize.coerceIn(512, 2048)
        val maxTokens = settings.localMaxTokens.coerceIn(32, 256)
        val prompt = buildPrompt(turns, systemPrompt, contextSize, maxTokens)
        Log.i(TAG, "generate: prompt=${prompt.length}char ctx=$contextSize maxTokens=$maxTokens")

        val params = GenParams(
            maxTokens = maxTokens,
            temperature = settings.localTemperature.coerceIn(0.1f, 1.2f),
            topP = settings.localTopP.coerceIn(0.1f, 1f),
            topK = settings.localTopK.coerceIn(1, 200),
            repeatPenalty = settings.localRepeatPenalty.coerceIn(1.0f, 1.5f)
        )

        val result = runCatching {
            withContext(Dispatchers.Default) { engine.generate(prompt, params) }
        }
        if (result.isFailure) {
            Log.e(TAG, "generate: engine 调用失败", result.exceptionOrNull())
            throw RuntimeException("本地推理失败：${result.exceptionOrNull()?.message}", result.exceptionOrNull())
        }

        val raw = result.getOrDefault("")
        val text = sanitizeOutput(raw)
        if (text.isBlank()) {
            Log.w(TAG, "generate: 清理后为空，raw=${raw.take(100)}")
            throw IllegalStateException("模型返回空内容，可能 prompt 过长或模型损坏")
        }
        Log.i(TAG, "generate: raw=${raw.length}char → cleaned=${text.length}char")

        // 流式模拟（本地推理是一次性返回的）
        var index = 0
        val chunk = 4
        while (index < text.length) {
            val end = (index + chunk).coerceAtMost(text.length)
            emit(text.substring(index, end))
            index = end
            delay(10)
        }
        Log.i(TAG, "generate: 完成")
    }

    /**
     * ChatML 模板（Qwen/Llama 通用）。
     * 按「最近的消息优先」填充，总字符数受 context 预算约束；JNI 侧还会按 token 上限再裁一次。
     */
    private fun buildPrompt(
        turns: List<ChatTurn>,
        systemPrompt: String,
        contextSize: Int,
        maxTokens: Int
    ): String {
        val system = systemPrompt.ifBlank {
            "你是一个中文助手。必须使用简体中文回答，简洁、准确、友好。禁止输出韩文、日文或其他语言。回答要有条理。"
        }
        // 预留 64 个 token 给 ChatML 结构，其余留给对话内容
        val tokenBudget = (contextSize - maxTokens - 64).coerceAtLeast(128)
        // 中文约 1 token/字，这里按 2 字/token 放宽，最终由 JNI 按 token 精确裁剪
        val charBudget = (tokenBudget * 2).coerceAtMost(2400)

        val picked = ArrayList<ChatTurn>()
        var used = system.length
        for (turn in turns.asReversed()) {
            val text = cleanTurnText(turn.content)
            if (text.isEmpty()) continue
            val remain = charBudget - used
            if (remain <= 0) break
            val capped = if (text.length > remain) text.take(remain) else text
            picked.add(turn.copy(content = capped, parts = emptyList()))
            used += capped.length + 16
        }
        picked.reverse()

        val sb = StringBuilder()
        sb.append("<|im_start|>system\n").append(system).append("<|im_end|>\n")
        picked.forEach { turn ->
            sb.append("<|im_start|>").append(turn.role).append("\n")
                .append(turn.content)
                .append("<|im_end|>\n")
        }
        sb.append("<|im_start|>assistant\n")
        return sb.toString()
    }

    private val thinkMarker = Regex("""\[THINK:[\s\S]*?\]""")
    private val statsMarker = Regex("""\[STATS:[\s\S]*?\]""")

    /** 去掉持久化用的内部标记，避免模型模仿输出 */
    private fun cleanTurnText(content: String): String =
        statsMarker.replace(thinkMarker.replace(content, ""), "").trim()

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

        // 5. 清理
        text = text.trim()

        // 6. 中文比例仅用于诊断日志
        val chineseRatio = text.filter { it.code in 0x4e00..0x9fff }.length.toFloat() /
            (text.length.coerceAtLeast(1))
        if (text.length > 20 && chineseRatio < 0.1f) {
            Log.w(TAG, "sanitizeOutput: 中文比例过低 ($chineseRatio)，请检查模型与提示词")
        }

        return text
    }
}
