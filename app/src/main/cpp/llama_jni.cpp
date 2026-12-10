#include <jni.h>
#include <android/log.h>
#include <string>
#include <vector>
#include <mutex>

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
    ctxParams.n_ctx = static_cast<uint32_t>(contextSize);
    ctxParams.n_threads = threads;
    ctxParams.n_threads_batch = threads;
    handle->ctx = llama_init_from_model(handle->model, ctxParams);
    if (handle->ctx == nullptr) {
        LOGE("create context failed");
        llama_model_free(handle->model);
        delete handle;
        return 0;
    }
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
    if (handle == nullptr || handle->ctx == nullptr) {
        return env->NewStringUTF("");
    }

    const std::string promptStr = jstringToStd(env, prompt);
    const llama_vocab *vocab = llama_model_get_vocab(handle->model);

    std::vector<llama_token> tokens(promptStr.size() + 32);
    int count = llama_tokenize(vocab, promptStr.c_str(), static_cast<int32_t>(promptStr.size()),
                               tokens.data(), static_cast<int32_t>(tokens.size()), true, true);
    if (count < 0) {
        tokens.resize(-count);
        count = llama_tokenize(vocab, promptStr.c_str(), static_cast<int32_t>(promptStr.size()),
                               tokens.data(), static_cast<int32_t>(tokens.size()), true, true);
    }
    if (count <= 0) return env->NewStringUTF("");
    tokens.resize(count);

    llama_batch batch = llama_batch_get_one(tokens.data(), count);
    if (llama_decode(handle->ctx, batch) != 0) {
        LOGE("prompt decode failed");
        return env->NewStringUTF("");
    }

    // ★ 采样顺序（官方推荐）：penalties → temperature → top_k → top_p → dist
    // 之前顺序错误导致 temperature 在 top_k/top_p 之后，分布被错误截断 → 发散乱码
    llama_sampler *sampler = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(sampler, llama_sampler_init_penalties(64, repeatPenalty, 0.0f, 0.0f, 0.0f));
    llama_sampler_chain_add(sampler, llama_sampler_init_temp(temperature));
    llama_sampler_chain_add(sampler, llama_sampler_init_top_k(topK));
    llama_sampler_chain_add(sampler, llama_sampler_init_top_p(topP, 1));
    llama_sampler_chain_add(sampler, llama_sampler_init_dist(42));

    std::string output;
    for (int i = 0; i < maxTokens; ++i) {
        llama_token token = llama_sampler_sample(sampler, handle->ctx, -1);
        if (llama_vocab_is_eog(vocab, token)) break;

        char piece[256];
        int pieceLen = llama_token_to_piece(vocab, token, piece, sizeof(piece), 0, false);
        if (pieceLen > 0) output.append(piece, pieceLen);

        // ★ 手动 EOG 提前停止：<|im_end|> 或 <|endoftext|>
        if (output.find("<|im_end|>") != std::string::npos) break;
        if (output.find("<|endoftext|>") != std::string::npos) break;

        llama_batch next = llama_batch_get_one(&token, 1);
        if (llama_decode(handle->ctx, next) != 0) break;
    }
    llama_sampler_free(sampler);
    return env->NewStringUTF(output.c_str());
}
