package com.iguiyo.tujian.ai

/** 模型下载源 */
enum class ModelSource(val id: String, val label: String) {
    MODEL_SCOPE("modelscope", "魔搭 ModelScope"),
    HUGGING_FACE("huggingface", "HuggingFace"),
    HF_MIRROR("hf-mirror", "HF Mirror 镜像");

    /** repoOrUrl 支持仓库 ID（如 Qwen/Qwen2.5-0.5B-Instruct-GGUF）或完整直链 */
    fun resolveUrl(repoOrUrl: String, fileName: String): String {
        val trimmed = repoOrUrl.trim()
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        return when (this) {
            MODEL_SCOPE -> "https://modelscope.cn/models/$trimmed/resolve/master/$fileName"
            HUGGING_FACE -> "https://huggingface.co/$trimmed/resolve/main/$fileName"
            HF_MIRROR -> "https://hf-mirror.com/$trimmed/resolve/main/$fileName"
        }
    }

    companion object {
        fun fromId(id: String?): ModelSource = entries.firstOrNull { it.id == id } ?: MODEL_SCOPE
    }
}
