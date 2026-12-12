package com.iguiyo.tujian.ai

import android.util.Log
import com.iguiyo.tujian.data.db.entity.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "LocalModelMgr"

/** 单次请求最多送入的图片数（手机端内存与上下文都有限） */
private const val MAX_VISION_IMAGES = 2

/** 每张图片占用的 token 预算，与 native 层 kImageMaxTokens 保持一致 */
private const val VISION_IMAGE_TOKENS = 256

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

    /** 后台卸载用的作用域：native free 会等推理锁，不能放在主线程 */
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** 每次 load 自增，用来作废「执行前就已被新加载取代」的卸载任务 */
    @Volatile
    private var loadEpoch: Long = 0L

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
        loadEpoch++
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        // 低配设备上下文 1024~2048；prompt 超长时由 JNI 侧按 token 裁剪，不会顶爆 KV cache
        val contextSize = settings.localContextSize.coerceIn(512, 2048)
        // 视觉模型需要 mmproj 投影器；文件不存在时按纯文本加载
        val info = withContext(Dispatchers.IO) {
            runCatching {
                com.iguiyo.tujian.AppGraph.modelRepository.modelsSnapshot()
            }.getOrNull()?.firstOrNull { it.id == modelId }
        }
        val mmprojPath = info?.mmprojPath?.takeIf {
            it.isNotBlank() && info.visionEnabled && File(it).exists()
        }
        // 加载本身不可中断：用 NonCancellable 包住，避免页面退出把状态永远卡在 LOADING
        val ok = withContext(Dispatchers.Default + NonCancellable) {
            runCatching { engine.loadWithMmproj(modelPath, mmprojPath, contextSize, threads) }
                .getOrDefault(false)
        }
        withContext(NonCancellable) {
            _state.value = if (ok) {
                loadedModel = info ?: withContext(Dispatchers.IO) {
                    runCatching {
                        com.iguiyo.tujian.AppGraph.modelRepository.modelsSnapshot()
                    }.getOrNull()?.firstOrNull { it.id == modelId }
                }
                if (mmprojPath != null && !engine.visionReady) {
                    Log.w(TAG, "mmproj 已指定但视觉未启用，可能是 mmproj 与主模型不匹配")
                }
                RuntimeState(RuntimeStatus.LOADED, modelId, modelName)
            } else {
                val err = "模型加载失败，可能内存不足（建议 < 1GB 量化模型）或文件损坏"
                Log.e(TAG, "load failed: $err")
                RuntimeState(RuntimeStatus.IDLE, error = err)
            }
        }
        ok
    }

    /**
     * 手动卸载：释放运行内存与 KV Cache，保留模型文件。
     * 真正的 native free 要等推理锁（生成期间一直持有），所以放到后台执行，
     * 否则在生成中按 Home / 点卸载会把主线程卡住（ANR）。
     */
    fun unload() {
        loadedModel = null
        _state.value = RuntimeState()
        runCatching { engine.cancelGeneration() }
        val epoch = loadEpoch
        bgScope.launch {
            // 期间如果又加载了新模型，这次卸载必须作废，否则会释放新 handle
            if (loadEpoch == epoch) runCatching { engine.unload() }
        }
    }

    /** 退到后台 / 被系统回收时自动释放 */
    fun releaseForBackground() {
        if (engine.isLoaded) unload()
    }

    fun releaseNow() {
        loadedModel = null
        _state.value = RuntimeState()
        runCatching { engine.cancelGeneration() }
        val epoch = loadEpoch
        bgScope.launch {
            if (loadEpoch == epoch) runCatching { engine.unload() }
        }
    }

    /**
     * 中断正在进行的生成（离开对话页时调用）。
     * 只置标志位、不阻塞，native 会在下一个 token 处收尾并释放推理锁，
     * 否则重新进入对话时新请求会一直排队等待，表现为「卡死」。
     */
    fun cancelGeneration() {
        runCatching { engine.cancelGeneration() }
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
        systemPrompt: String = "",
        enableThinking: Boolean = true
    ): Flow<String> = flow {
        Log.i(TAG, "generate: isLoaded=${engine.isLoaded} available=${engine.available} turns=${turns.size}")
        if (!engine.available) {
            throw IllegalStateException("当前安装包未内置 llama.cpp 原生库")
        }
        if (!engine.isLoaded) {
            throw IllegalStateException("请先在「本地模型管理」中加载模型")
        }

        val contextSize = settings.localContextSize.coerceIn(512, 2048)
        val maxTokens = settings.localMaxTokens.coerceIn(32, 1024)
        val supportsThinking = ModelCapabilities.isThinkingModel(loadedModel)
        val keepThinking = supportsThinking && enableThinking
        // 组 prompt 与 base64 解码都放到后台线程：图片解码是 CPU 活，
        // 放在主线程会让退出/重进对话时卡帧。
        val (prompt, images) = withContext(Dispatchers.Default) {
            // 只有 mmproj 真正加载成功时才会把图像交给 native；否则图片退化为文字占位
            val visionActive = engine.visionReady
            val imgs = if (visionActive) collectVisionImages(turns) else emptyList()
            val text = buildPrompt(
                turns, systemPrompt, contextSize, maxTokens, supportsThinking, enableThinking,
                visionActive, imgs.size
            )
            text to imgs
        }
        Log.i(
            TAG,
            "generate: prompt=${prompt.length}char ctx=$contextSize maxTokens=$maxTokens " +
                "images=${images.size}"
        )

        val params = GenParams(
            maxTokens = maxTokens,
            temperature = settings.localTemperature.coerceIn(0.1f, 1.2f),
            topP = settings.localTopP.coerceIn(0.1f, 1f),
            topK = settings.localTopK.coerceIn(1, 200),
            repeatPenalty = settings.localRepeatPenalty.coerceIn(1.0f, 1.5f)
        )

        val result = runCatching {
            withContext(Dispatchers.Default) {
                if (images.isEmpty()) engine.generate(prompt, params)
                else engine.generate(prompt, images, params)
            }
        }
        if (result.isFailure) {
            Log.e(TAG, "generate: engine 调用失败", result.exceptionOrNull())
            throw RuntimeException("本地推理失败：${result.exceptionOrNull()?.message}", result.exceptionOrNull())
        }

        val raw = result.getOrDefault("")
        val text = sanitizeOutput(raw, keepThinking)
        if (text.isBlank()) {
            Log.w(TAG, "generate: 清理后为空，raw=${raw.take(100)}")
            throw IllegalStateException(
                if (images.isNotEmpty()) {
                    "模型没有返回内容：图片占用了太多上下文，请减少图片数量或调大「上下文长度」"
                } else {
                    "模型返回空内容，可能 prompt 过长或模型损坏"
                }
            )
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
     *
     * 视觉：只有最新一轮用户消息里的图片会真正送进 native（用 mediaMarker 占位），
     * 历史图片与纯文本模型则退化为「（用户发送了 N 张图片）」文字说明。
     */
    private fun buildPrompt(
        turns: List<ChatTurn>,
        systemPrompt: String,
        contextSize: Int,
        maxTokens: Int,
        supportsThinking: Boolean,
        enableThinking: Boolean,
        visionActive: Boolean,
        imageCount: Int
    ): String {
        val system = systemPrompt.ifBlank {
            "你是一个中文助手。必须使用简体中文回答，简洁、准确、友好。禁止输出韩文、日文或其他语言。回答要有条理。"
        } + if (supportsThinking && !enableThinking) {
            "\n请直接给出最终答案，不要输出思考过程。"
        } else {
            ""
        }
        // 预留 64 个 token 给 ChatML 结构、图像 token 也给文字让位
        val tokenBudget = (contextSize - maxTokens - 64 - imageCount * VISION_IMAGE_TOKENS)
            .coerceAtLeast(128)
        // 中文约 1 token/字，这里按 2 字/token 放宽，最终由 JNI 按 token 精确裁剪
        val charBudget = (tokenBudget * 2).coerceAtMost(2400)

        val picked = ArrayList<ChatTurn>()
        val pickedImageCounts = ArrayList<Int>()
        var used = system.length
        for (turn in turns.asReversed()) {
            val text = cleanTurnText(turn.content)
            if (text.isEmpty() && !turn.hasImages) continue
            val remain = charBudget - used
            if (remain <= 0) break
            val capped = if (text.length > remain) text.take(remain) else text
            picked.add(turn.copy(content = capped, parts = emptyList()))
            pickedImageCounts.add(turn.parts.count { it is MessagePart.VisionImage })
            used += capped.length + 16
        }
        picked.reverse()
        pickedImageCounts.reverse()

        // 只有最新一轮用户消息才带真图
        val lastUserIdx = picked.indexOfLast { it.role == "user" }

        val sb = StringBuilder()
        sb.append("<|im_start|>system\n").append(system).append("<|im_end|>\n")
        picked.forEachIndexed { idx, turn ->
            val nImg = pickedImageCounts.getOrElse(idx) { 0 }
            sb.append("<|im_start|>").append(turn.role).append("\n")
            if (nImg > 0) {
                if (visionActive && idx == lastUserIdx && imageCount > 0) {
                    // native 会把每个 media marker 替换成一张图片
                    repeat(minOf(nImg, imageCount)) {
                        sb.append(LlamaNative.mediaMarker).append('\n')
                    }
                } else {
                    sb.append("（用户发送了 ").append(nImg).append(" 张图片）\n")
                }
            }
            sb.append(turn.content)
            sb.append("<|im_end|>\n")
        }
        sb.append("<|im_start|>assistant\n")
        if (supportsThinking) {
            // Qwen3 / R1：思考模式进入 think 块；直答模式用空 think 块关闭推理
            sb.append(if (enableThinking) "<think>\n" else "<think>\n\n</think>\n")
        }
        return sb.toString()
    }

    /**
     * 取最新一轮用户消息里的图片（含 data URL 的 base64 解码）。
     * 只发最新一轮：历史图片既耗 token 又对当前问题帮助有限。
     */
    private fun collectVisionImages(turns: List<ChatTurn>): List<ByteArray> {
        val last = turns.lastOrNull() ?: return emptyList()
        if (last.role != "user") return emptyList()
        return last.parts.filterIsInstance<MessagePart.VisionImage>()
            .take(MAX_VISION_IMAGES)
            .mapNotNull { decodeBase64DataUrl(it.base64DataUrl) }
    }

    /** 把 `data:image/jpeg;base64,xxxx` 解码成原始字节；失败返回 null */
    private fun decodeBase64DataUrl(dataUrl: String): ByteArray? {
        val raw = if (dataUrl.startsWith("data:")) {
            dataUrl.substringAfter("base64,", "")
        } else {
            dataUrl
        }
        if (raw.isBlank()) return null
        return runCatching {
            android.util.Base64.decode(raw, android.util.Base64.DEFAULT)
        }.getOrNull()
    }

    private val thinkMarker = Regex("""\[THINK:[\s\S]*?\]""")
    private val statsMarker = Regex("""\[STATS:[\s\S]*?\]""")
    private val rawThinkMarker = Regex("""<think[^>]*>[\s\S]*?</think>""", RegexOption.IGNORE_CASE)

    /** 去掉持久化用的内部标记，避免模型模仿输出 */
    private fun cleanTurnText(content: String): String =
        statsMarker.replace(thinkMarker.replace(rawThinkMarker.replace(content, ""), ""), "").trim()

    /**
     * 清理 ChatML/EOG 残留。思考模式下保留并规范化 think 块，直答模式则移除。
     */
    private fun sanitizeOutput(raw: String, keepThinking: Boolean): String {
        var text = raw

        val firstEog = listOf(text.indexOf("<|im_end|>"), text.indexOf("<|endoftext|>"))
            .filter { it >= 0 }
            .minOrNull()
        if (firstEog != null) text = text.substring(0, firstEog)

        text = text.replace(Regex("<\\|im_start\\|>[a-z]+\\s*"), "")
        text = text.replace(Regex("<\\|im_end\\|>"), "")

        // 完整或未闭合的 think 块都先提取，避免被通用标签清理误删
        val thoughts = mutableListOf<String>()
        val thinkPattern = Regex(
            "<think(?:ing)?[^>]*>([\\s\\S]*?)(?:</think>|</thinking>|$)",
            RegexOption.IGNORE_CASE
        )
        text = thinkPattern.replace(text) { match ->
            thoughts += match.groupValues[1].trim()
            ""
        }
        // assistant 预填了 <think> 时，原始输出只有“思考内容 + </think> + 答案”
        val closeOnly = Regex("^([\\s\\S]*?)(?:</think>|</thinking>)", RegexOption.IGNORE_CASE)
        closeOnly.find(text)?.let { match ->
            thoughts += match.groupValues[1].trim()
            text = text.removeRange(match.range)
        }
        text = text.replace(Regex("</?(?:think|thinking)>", RegexOption.IGNORE_CASE), "")

        // 移除其他发散标签
        text = text.replace(Regex("<[^<>]{1,30}>"), "")
        text = text.replace(Regex("</[^<>]{1,30}>"), "")
        text = text.trim()

        val chineseRatio = text.count { it.code in 0x4e00..0x9fff }.toFloat() /
            text.length.coerceAtLeast(1)
        if (text.length > 20 && chineseRatio < 0.1f) {
            Log.w(TAG, "sanitizeOutput: 中文比例过低 ($chineseRatio)，请检查模型与提示词")
        }

        val thought = thoughts.filter { it.isNotBlank() }.joinToString("\n\n").trim()
        return if (keepThinking && thought.isNotBlank()) {
            "<think>\n$thought\n</think>\n$text"
        } else {
            text
        }
    }
}
