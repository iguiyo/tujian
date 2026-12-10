package com.iguiyo.tujian.ai

import com.iguiyo.tujian.data.db.entity.CloudAiConfig
import com.iguiyo.tujian.data.db.entity.LocalModelInfo

/**
 * 模型能力集 — UI 根据它决定哪些控件显示/隐藏
 * 云端靠模型名字推断，本地靠有没有 mmproj 投影文件
 */
data class ModelCapabilities(
    val supportsVision: Boolean,      // 图片输入 (多模态)
    val supportsVideo: Boolean,       // 视频理解 (极少模型支持，暂用同一 vision 开关裁剪)
    val supportsAudioInput: Boolean,  // 音频理解 (Whisper-like)
    val supportsLongContext: Boolean, // 大上下文 (> 128K)
    val contextSizeHint: Int          // 建议 context 长度 (0 = 未知)
) {
    /** 综合：加号附件按钮能不能显示 */
    val canAttachAnything: Boolean
        get() = supportsVision || supportsAudioInput

    companion object {
        /** 云端：按模型名关键字启发式 */
        fun forCloud(model: String): ModelCapabilities {
            val m = model.lowercase()
            val vision = m.contains("vision") ||
                    m.contains("gpt-4o") ||
                    m.contains("gpt-4.1") ||
                    m.contains("o1") ||
                    m.contains("o3") ||
                    m.contains("claude-3.5-sonnet") ||
                    m.contains("claude-3-haiku") ||
                    m.contains("claude-4") ||
                    m.contains("gemini-1.5") ||
                    m.contains("gemini-2") ||
                    m.contains("qwen-vl") ||
                    m.contains("qwen2.5-vl") ||
                    m.contains("qwen2-vl") ||
                    m.contains("glm-4v") ||
                    m.contains("doubao-vision") ||
                    m.contains("moonshot-v1-8k")
            val audio = m.contains("whisper") || m.contains("audio")
            val longCtx = m.contains("128k") || m.contains("200k") ||
                    m.contains("gpt-4o") || m.contains("o1") ||
                    m.contains("claude-4") || m.contains("gemini-1.5-pro")
            val ctx = when {
                m.contains("128k") -> 128_000
                m.contains("200k") -> 200_000
                m.contains("1M") || m.contains("1m") -> 1_000_000
                m.contains("32k") -> 32_000
                m.contains("16k") -> 16_000
                else -> if (longCtx) 128_000 else 8_000
            }
            return ModelCapabilities(
                supportsVision = vision,
                supportsVideo = vision, // 简化：能看图像基本也能看视频帧
                supportsAudioInput = audio,
                supportsLongContext = longCtx,
                contextSizeHint = ctx
            )
        }

        /** 本地 GGUF：有 mmproj = vision；纯文本模型按上下文大小分层 */
        fun forLocal(model: LocalModelInfo): ModelCapabilities {
            val hasVision = !model.mmprojPath.isNullOrBlank()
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
                supportsVideo = false, // llama.cpp vision 支持静态图，视频帧序列太复杂
                supportsAudioInput = false,
                supportsLongContext = paramB >= 7,
                contextSizeHint = ctxGuess
            )
        }

        private fun parseParamBillions(s: String): Double {
            if (s.isBlank()) return 0.0
            val n = Regex("""([\d.]+)""").find(s)?.value?.toDoubleOrNull() ?: 0.0
            return if (s.endsWith("B", true)) n else n / 1000.0
        }
    }
}
