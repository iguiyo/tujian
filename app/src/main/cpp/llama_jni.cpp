#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <mutex>
#include <string>
#include <vector>

#include "llama.h"

#define LOG_TAG "LlamaJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

struct LlamaHandle {
    llama_model *model = nullptr;
    llama_context *ctx = nullptr;
};

std::recursive_mutex gMutex;

std::string jstringToStd(JNIEnv *env, jstring value) {
    if (value == nullptr) return {};
    const char *chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

// 去掉末尾不完整的 UTF-8 序列，避免 NewStringUTF 拿到非法字节产生乱码
void trimIncompleteUtf8(std::string &s) {
    if (s.empty()) return;
    size_t i = s.size();
    while (i > 0 && (static_cast<unsigned char>(s[i - 1]) & 0xC0) == 0x80) {
        --i;
    }
    if (i == 0) {
        s.clear();
        return;
    }
    const unsigned char lead = static_cast<unsigned char>(s[i - 1]);
    size_t need = 1;
    if ((lead & 0x80) == 0) {
        need = 1;
    } else if ((lead & 0xE0) == 0xC0) {
        need = 2;
    } else if ((lead & 0xF0) == 0xE0) {
        need = 3;
    } else if ((lead & 0xF8) == 0xF0) {
        need = 4;
    } else {
        // 非法首字节，直接丢弃
        s.resize(i - 1);
        return;
    }
    if (i - 1 + need > s.size()) {
        s.resize(i - 1);
    }
}

} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_iguiyo_tujian_ai_LlamaNative_init(
        JNIEnv *env, jobject /*thiz*/, jstring modelPath, jint contextSize, jint threads) {
    std::lock_guard<std::recursive_mutex> lock(gMutex);
    const std::string path = jstringToStd(env, modelPath);
    if (path.empty()) return 0;

    llama_backend_init();

    llama_model_params modelParams = llama_model_default_params();
    modelParams.n_gpu_layers = 0; // CPU 推理，兼容中低配设备

    auto *handle = new LlamaHandle();
    handle->model = llama_model_load_from_file(path.c_str(), modelParams);
    if (handle->model == nullptr) {
        LOGE("load model failed: %s", path.c_str());
        delete handle;
        return 0;
    }

    llama_context_params ctxParams = llama_context_default_params();
    ctxParams.n_ctx = static_cast<uint32_t>(std::max(256, static_cast<int>(contextSize)));
    ctxParams.n_threads = threads;
    ctxParams.n_threads_batch = threads;
    ctxParams.n_batch = static_cast<uint32_t>(std::max(64, std::min(static_cast<int>(contextSize), 512)));
    ctxParams.n_ubatch = ctxParams.n_batch;
    handle->ctx = llama_init_from_model(handle->model, ctxParams);
    if (handle->ctx == nullptr) {
        LOGE("create context failed");
        llama_model_free(handle->model);
        delete handle;
        return 0;
    }
    LOGI("init ok: ctx=%d n_batch=%d", static_cast<int>(llama_n_ctx(handle->ctx)),
         static_cast<int>(ctxParams.n_batch));
    return reinterpret_cast<jlong>(handle);
}

extern "C" JNIEXPORT void JNICALL
Java_com_iguiyo_tujian_ai_LlamaNative_free(JNIEnv * /*env*/, jobject /*thiz*/, jlong ptr) {
    std::lock_guard<std::recursive_mutex> lock(gMutex);
    auto *handle = reinterpret_cast<LlamaHandle *>(ptr);
    if (handle == nullptr) return;
    if (handle->ctx != nullptr) llama_free(handle->ctx);
    if (handle->model != nullptr) llama_model_free(handle->model);
    delete handle;
    llama_backend_free();
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_iguiyo_tujian_ai_LlamaNative_generate(
        JNIEnv *env, jobject /*thiz*/, jlong ptr, jstring prompt,
        jint maxTokens, jfloat temperature, jfloat topP, jint topK, jfloat repeatPenalty) {
    std::lock_guard<std::recursive_mutex> lock(gMutex);
    auto *handle = reinterpret_cast<LlamaHandle *>(ptr);
    if (handle == nullptr || handle->ctx == nullptr || handle->model == nullptr) {
        return env->NewStringUTF("");
    }

    const std::string promptStr = jstringToStd(env, prompt);
    const llama_vocab *vocab = llama_model_get_vocab(handle->model);
    const int n_ctx = static_cast<int>(llama_n_ctx(handle->ctx));
    const int max_new = std::max(1, std::min(static_cast<int>(maxTokens), n_ctx / 2));

    // ★ 关键修复 1：每次生成前清空 KV cache，位置永远从 0 开始。
    //   之前只在 Java 层偶尔 reload 引擎，跨会话/多轮时会复用旧 KV，位置错乱导致输出语无伦次。
    llama_memory_clear(llama_get_memory(handle->ctx), true);

    // 先探测 token 数量
    int n_prompt = llama_tokenize(vocab, promptStr.c_str(), static_cast<int32_t>(promptStr.size()),
                                  nullptr, 0, true, true);
    if (n_prompt == 0) return env->NewStringUTF("");
    if (n_prompt < 0) n_prompt = -n_prompt;

    std::vector<llama_token> tokens(static_cast<size_t>(n_prompt));
    int count = llama_tokenize(vocab, promptStr.c_str(), static_cast<int32_t>(promptStr.size()),
                               tokens.data(), n_prompt, true, true);
    if (count <= 0) {
        LOGE("tokenize failed: %d", count);
        return env->NewStringUTF("");
    }
    tokens.resize(static_cast<size_t>(count));

    // ★ 关键修复 2：为生成本身预留空间；超长时裁掉最旧的 token，避免 llama_decode 直接失败
    const int budget = std::max(64, n_ctx - max_new - 8);
    if (count > budget) {
        const int drop = count - budget;
        tokens.erase(tokens.begin(), tokens.begin() + drop);
        count = budget;
        LOGI("prompt 过长，裁剪 %d tokens (n_ctx=%d)", drop, n_ctx);
    }

    // 分块喂入 prompt（每块不超过 n_batch）
    const int chunk = std::max(32, std::min(512, n_ctx));
    for (int off = 0; off < count; off += chunk) {
        const int n = std::min(chunk, count - off);
        llama_batch batch = llama_batch_get_one(tokens.data() + off, n);
        if (llama_decode(handle->ctx, batch) != 0) {
            LOGE("prompt decode failed at offset=%d", off);
            return env->NewStringUTF("");
        }
    }

    // 采样链顺序（官方推荐）：penalties → temperature → top_k → top_p → dist
    // ★ 关键修复 3：llama_sampler_init_penalties 在当前 llama.cpp 的签名是
    //   (n_vocab, penalty_last_n, repeat, freq, present)。
    //   之前把 repeatPenalty 当成 last_n 传入、repeat 传 0，导致正 logit 被除以 0（inf），
    //   采样分布被彻底破坏 —— 这是“输出语无伦次”的直接原因。
    llama_sampler *sampler = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(sampler, llama_sampler_init_penalties(
            llama_vocab_n_tokens(vocab),
            64,
            std::max(1.0f, repeatPenalty),
            0.0f,
            0.0f));
    if (temperature > 0.0f) {
        llama_sampler_chain_add(sampler, llama_sampler_init_temp(temperature));
    }
    if (topK > 0) {
        llama_sampler_chain_add(sampler, llama_sampler_init_top_k(topK));
    }
    if (topP > 0.0f && topP < 1.0f) {
        llama_sampler_chain_add(sampler, llama_sampler_init_top_p(topP, 1));
    }
    llama_sampler_chain_add(sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    std::string output;
    for (int i = 0; i < max_new; ++i) {
        llama_token token = llama_sampler_sample(sampler, handle->ctx, -1);
        if (llama_vocab_is_eog(vocab, token)) break;

        char piece[256];
        int pieceLen = llama_token_to_piece(vocab, token, piece, sizeof(piece), 0, true);
        if (pieceLen < 0) {
            std::vector<char> big(static_cast<size_t>(-pieceLen) + 1);
            pieceLen = llama_token_to_piece(vocab, token, big.data(),
                                            static_cast<int>(big.size()), 0, true);
            if (pieceLen > 0) output.append(big.data(), static_cast<size_t>(pieceLen));
        } else if (pieceLen > 0) {
            output.append(piece, static_cast<size_t>(pieceLen));
        }

        // 手动 EOG 提前停止：<|im_end|> / <|endoftext|>
        if (output.find("<|im_end|>") != std::string::npos) break;
        if (output.find("<|endoftext|>") != std::string::npos) break;

        llama_batch next = llama_batch_get_one(&token, 1);
        if (llama_decode(handle->ctx, next) != 0) {
            LOGE("token decode failed at step=%d", i);
            break;
        }
    }
    llama_sampler_free(sampler);

    // 生成被 maxTokens 截断时可能停在半个字符上，裁掉不完整的 UTF-8 尾部
    trimIncompleteUtf8(output);
    return env->NewStringUTF(output.c_str());
}
