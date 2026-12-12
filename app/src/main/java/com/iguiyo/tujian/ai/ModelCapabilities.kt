package com.iguiyo.tujian.ai

import com.iguiyo.tujian.data.db.entity.LocalModelInfo

/**
 * 本地模型能力集 — UI 根据它决定显示哪些控件。
 * 纯文本 GGUF 模型不支持图片理解，只有带 mmproj 投影文件的模型才标记为多模态。
 */
data class ModelCapabilities(
    val supportsVision: Boolean,      // 图片输入 (多模态)
    val supportsVideo: Boolean,       // 视频理解
    val supportsAudioInput: Boolean,  // 音频理解
    val supportsLongContext: Boolean, // 大上下文 (> 128K)
    val contextSizeHint: Int,         // 建议 context 长度 (0 = 未知)
    val supportsThinking: Boolean = false // Qwen3 / R1 等推理模型
) {
    /** 综合：附件按钮能不能显示 */
    val canAttachAnything: Boolean
        get() = supportsVision || supportsAudioInput

    companion object {
        /** 本地 GGUF：有 mmproj 且视觉开关打开 = vision；纯文本模型按参数量分层 */
        fun forLocal(model: LocalModelInfo): ModelCapabilities {
            val hasVision = !model.mmprojPath.isNullOrBlank() && model.visionEnabled
            // 本地参数量越大支持越长上下文
            val paramB = parseParamBillions(model.paramSize)
            val ctxGuess = when {
                hasVision -> 4096
                paramB >= 70 -> 32_768
                paramB >= 33 -> 16_384
                paramB >= 7 -> 8192
                paramB >= 1 -> 4096
                else -> 2048
            }
            return ModelCapabilities(
                supportsVision = hasVision,
                supportsVideo = false,
                supportsAudioInput = false,
                supportsLongContext = paramB >= 7,
                contextSizeHint = ctxGuess,
                supportsThinking = isThinkingModel(model)
            )
        }

        /** 按模型名称和文件名识别常见的可思考模型 */
        fun isThinkingModel(model: LocalModelInfo?): Boolean {
            if (model == null) return false
            val identity = "${model.displayName} ${model.filePath}".lowercase()
            return listOf("qwen3", "deepseek-r1", "r1-distill", "qwq").any { it in identity }
        }

        private fun parseParamBillions(s: String): Double {
            if (s.isBlank()) return 0.0
            val n = Regex("""([\d.]+)""").find(s)?.value?.toDoubleOrNull() ?: 0.0
            return if (s.endsWith("B", true)) n else n / 1000.0
        }
    }
}
