#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <atomic>
#include <mutex>
#include <unordered_set>
#include <string>
#include <vector>

#include "llama.h"
#include "mtmd.h"
#include "mtmd-helper.h"

#define LOG_TAG "LlamaJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

// 动态分辨率视觉模型（Qwen2-VL 等）单张图片的 token 上限。
// 手机端必须限制：默认分辨率下一张图可能上千 token，直接顶爆 n_ubatch 与 KV cache。
constexpr int kImageMaxTokens = 256;

struct LlamaHandle {
    llama_model *model = nullptr;
    llama_context *ctx = nullptr;
    mtmd_context *mctx = nullptr; // 多模态上下文，未提供 mmproj 时为 nullptr
    // 取消标志：UI 退出对话时置位，生成循环尽快返回，释放全局锁，避免重进对话卡死
    std::atomic<bool> cancel{false};
};

std::recursive_mutex gMutex;

// 存活的 handle 注册表。requestCancel 刻意不拿 gMutex（那会阻塞到生成结束），
// 但必须防止「unload 已经 delete、取消请求还在写 cancel 标志」的 use-after-free。
std::mutex gAliveMutex;
std::unordered_set<LlamaHandle *> gAlive;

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

// 采样链 + 自回归生成。多模态与纯文本共用。
// 采样链顺序（官方推荐）：penalties → temperature → top_k → top_p → dist
std::string runSampling(LlamaHandle *handle, int maxNew,
                        float temperature, float topP, int topK, float repeatPenalty) {
    llama_context *ctx = handle->ctx;
    const llama_vocab *vocab = llama_model_get_vocab(handle->model);
    llama_sampler *sampler = llama_sampler_chain_init(llama_sampler_chain_default_params());
    // llama_sampler_init_penalties(n_vocab, penalty_last_n, repeat, freq, present)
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
    for (int i = 0; i < maxNew; ++i) {
        // 用户退出对话时置位 cancel：尽快收尾，释放全局锁，重进对话不会卡住
        if (handle->cancel.load(std::memory_order_relaxed)) {
            LOGI("生成被取消，step=%d", i);
            break;
        }
        llama_token token = llama_sampler_sample(sampler, ctx, -1);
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
        if (llama_decode(ctx, next) != 0) {
            LOGE("token decode failed at step=%d", i);
            break;
        }
    }
    llama_sampler_free(sampler);

    trimIncompleteUtf8(output);
    return output;
}

// 纯文本 prompt 的 token 化 + 分块解码
bool decodeTextPrompt(LlamaHandle *handle, const std::string &promptStr, int maxNew) {
    const llama_vocab *vocab = llama_model_get_vocab(handle->model);
    const int n_ctx = static_cast<int>(llama_n_ctx(handle->ctx));

    int n_prompt = llama_tokenize(vocab, promptStr.c_str(), static_cast<int32_t>(promptStr.size()),
                                  nullptr, 0, true, true);
    if (n_prompt == 0) return false;
    if (n_prompt < 0) n_prompt = -n_prompt;

    std::vector<llama_token> tokens(static_cast<size_t>(n_prompt));
    int count = llama_tokenize(vocab, promptStr.c_str(), static_cast<int32_t>(promptStr.size()),
                               tokens.data(), n_prompt, true, true);
    if (count <= 0) {
        LOGE("tokenize failed: %d", count);
        return false;
    }
    tokens.resize(static_cast<size_t>(count));

    // 为生成本身预留空间；超长时裁掉最旧的 token，避免 llama_decode 直接失败
    const int budget = std::max(64, n_ctx - maxNew - 8);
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
            return false;
        }
    }
    return true;
}

jlong initInternal(JNIEnv *env, jstring modelPath, jstring mmprojPath,
                   jint contextSize, jint threads) {
    std::lock_guard<std::recursive_mutex> lock(gMutex);
    const std::string path = jstringToStd(env, modelPath);
    if (path.empty()) return 0;
    const std::string mmproj = jstringToStd(env, mmprojPath);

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
    // 非因果注意力（视觉编码）要求 image token 数不超过 n_ubatch，这里留足余量
    ctxParams.n_ubatch = std::max(ctxParams.n_batch, static_cast<uint32_t>(kImageMaxTokens * 2));
    handle->ctx = llama_init_from_model(handle->model, ctxParams);
    if (handle->ctx == nullptr) {
        LOGE("create context failed");
        llama_model_free(handle->model);
        delete handle;
        return 0;
    }

    // 加载多模态投影器（mmproj）。失败不影响文本推理，只是没有视觉能力。
    if (!mmproj.empty()) {
        mtmd_context_params mparams = mtmd_context_params_default();
        mparams.use_gpu = false;
        mparams.print_timings = false;
        mparams.n_threads = threads;
        mparams.image_max_tokens = kImageMaxTokens;
        mparams.image_min_tokens = 0; // 0 = 使用 mmproj 元数据里的默认值
        handle->mctx = mtmd_init_from_file(mmproj.c_str(), handle->model, mparams);
        if (handle->mctx == nullptr) {
            LOGE("load mmproj failed: %s (将退化为纯文本)", mmproj.c_str());
        } else {
            LOGI("mmproj ok: vision=%d audio=%d", static_cast<int>(mtmd_support_vision(handle->mctx)),
                 static_cast<int>(mtmd_support_audio(handle->mctx)));
        }
    }

    LOGI("init ok: ctx=%d n_batch=%d n_ubatch=%d vision=%d",
         static_cast<int>(llama_n_ctx(handle->ctx)),
         static_cast<int>(ctxParams.n_batch),
         static_cast<int>(ctxParams.n_ubatch),
         static_cast<int>(handle->mctx != nullptr));
    {
        std::lock_guard<std::mutex> lk(gAliveMutex);
        gAlive.insert(handle);
    }
    return reinterpret_cast<jlong>(handle);
}

} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_iguiyo_tujian_ai_LlamaNative_init(
        JNIEnv *env, jobject /*thiz*/, jstring modelPath, jint contextSize, jint threads) {
    return initInternal(env, modelPath, nullptr, contextSize, threads);
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_iguiyo_tujian_ai_LlamaNative_initWithMmproj(
        JNIEnv *env, jobject /*thiz*/, jstring modelPath, jstring mmprojPath,
        jint contextSize, jint threads) {
    return initInternal(env, modelPath, mmprojPath, contextSize, threads);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_iguiyo_tujian_ai_LlamaNative_supportsVision(JNIEnv * /*env*/, jobject /*thiz*/, jlong ptr) {
    std::lock_guard<std::recursive_mutex> lock(gMutex);
    auto *handle = reinterpret_cast<LlamaHandle *>(ptr);
    if (handle == nullptr || handle->mctx == nullptr) return JNI_FALSE;
    return mtmd_support_vision(handle->mctx) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_iguiyo_tujian_ai_LlamaNative_nativeMediaMarker(JNIEnv *env, jobject /*thiz*/) {
    return env->NewStringUTF(mtmd_default_marker());
}

/**
 * 请求取消正在进行的生成。
 * 这里刻意不加 gMutex：生成线程持有该锁，加锁会一直阻塞到生成结束，反而更卡。
 * 只置一个原子标志，采样循环每个 token 检查一次，尽快返回并释放锁。
 */
extern "C" JNIEXPORT void JNICALL
Java_com_iguiyo_tujian_ai_LlamaNative_requestCancel(JNIEnv * /*env*/, jobject /*thiz*/, jlong ptr) {
    auto *handle = reinterpret_cast<LlamaHandle *>(ptr);
    if (handle == nullptr) return;
    // 在注册表锁内确认 handle 仍存活后再写标志，避免与 free 竞争导致 use-after-free
    std::lock_guard<std::mutex> lk(gAliveMutex);
    if (gAlive.find(handle) == gAlive.end()) return;
    handle->cancel.store(true, std::memory_order_relaxed);
    LOGI("收到取消请求");
}

extern "C" JNIEXPORT void JNICALL
Java_com_iguiyo_tujian_ai_LlamaNative_free(JNIEnv * /*env*/, jobject /*thiz*/, jlong ptr) {
    auto *handle = reinterpret_cast<LlamaHandle *>(ptr);
    if (handle == nullptr) return;
    // 先注销：此后 requestCancel 不会再碰到这块内存
    {
        std::lock_guard<std::mutex> lk(gAliveMutex);
        gAlive.erase(handle);
    }
    std::lock_guard<std::recursive_mutex> lock(gMutex);
    if (handle->mctx != nullptr) mtmd_free(handle->mctx);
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

    // 每次生成前清空 KV cache，位置永远从 0 开始，避免跨轮次位置错乱
    llama_memory_clear(llama_get_memory(handle->ctx), true);
    handle->cancel.store(false, std::memory_order_relaxed);

    if (!decodeTextPrompt(handle, promptStr, max_new)) {
        return env->NewStringUTF("");
    }
    const std::string output = runSampling(handle, max_new,
                                           temperature, topP, topK, repeatPenalty);
    return env->NewStringUTF(output.c_str());
}

/**
 * 多模态生成：prompt 中每个 mtmd 媒体标记（默认 <__media__>）对应 images 数组里的一张图片。
 * 无 mmproj 时自动退化为纯文本（图片标记会被剔除）。
 */
extern "C" JNIEXPORT jstring JNICALL
Java_com_iguiyo_tujian_ai_LlamaNative_generateWithImages(
        JNIEnv *env, jobject /*thiz*/, jlong ptr, jstring prompt, jobjectArray images,
        jint maxTokens, jfloat temperature, jfloat topP, jint topK, jfloat repeatPenalty) {
    std::lock_guard<std::recursive_mutex> lock(gMutex);
    auto *handle = reinterpret_cast<LlamaHandle *>(ptr);
    if (handle == nullptr || handle->ctx == nullptr || handle->model == nullptr) {
        return env->NewStringUTF("");
    }

    std::string promptStr = jstringToStd(env, prompt);
    const int n_ctx = static_cast<int>(llama_n_ctx(handle->ctx));
    const int max_new = std::max(1, std::min(static_cast<int>(maxTokens), n_ctx / 2));
    const int n_images = images == nullptr ? 0 : env->GetArrayLength(images);
    handle->cancel.store(false, std::memory_order_relaxed);

    // 没有多模态上下文或没有图片：走纯文本路径
    if (handle->mctx == nullptr || n_images <= 0 || !mtmd_support_vision(handle->mctx)) {
        llama_memory_clear(llama_get_memory(handle->ctx), true);
        if (!decodeTextPrompt(handle, promptStr, max_new)) return env->NewStringUTF("");
        const std::string out = runSampling(handle, max_new,
                                            temperature, topP, topK, repeatPenalty);
        return env->NewStringUTF(out.c_str());
    }

    // 1) 图片字节 → mtmd_bitmap
    std::vector<mtmd_bitmap *> bitmaps;
    bitmaps.reserve(static_cast<size_t>(n_images));
    mtmd_helper_init_opt opt = mtmd_helper_init_opt_default();
    for (int i = 0; i < n_images; ++i) {
        auto bytes = static_cast<jbyteArray>(env->GetObjectArrayElement(images, i));
        if (bytes == nullptr) continue;
        const jsize len = env->GetArrayLength(bytes);
        std::vector<unsigned char> buf(static_cast<size_t>(len));
        env->GetByteArrayRegion(bytes, 0, len, reinterpret_cast<jbyte *>(buf.data()));
        env->DeleteLocalRef(bytes);
        if (len <= 0) continue;
        mtmd_helper_bitmap_wrapper wrap =
                mtmd_helper_bitmap_init_from_buf(handle->mctx, buf.data(), buf.size(), false, opt);
        if (wrap.bitmap != nullptr) {
            bitmaps.push_back(wrap.bitmap);
        } else {
            LOGE("image %d 解码失败（%d 字节），已跳过", i, len);
        }
    }
    if (bitmaps.empty()) {
        llama_memory_clear(llama_get_memory(handle->ctx), true);
        if (!decodeTextPrompt(handle, promptStr, max_new)) return env->NewStringUTF("");
        const std::string out = runSampling(handle, max_new,
                                            temperature, topP, topK, repeatPenalty);
        return env->NewStringUTF(out.c_str());
    }

    // 2) prompt + bitmaps → 多模态 chunks（按媒体标记切分文本/图片段）
    mtmd_input_text text{};
    text.text = promptStr.c_str();
    text.text_len = promptStr.size();
    text.add_special = true;
    text.parse_special = true;

    mtmd_input_chunks *chunks = mtmd_input_chunks_init();
    std::vector<const mtmd_bitmap *> c_bitmaps(bitmaps.begin(), bitmaps.end());
    const int32_t tok = mtmd_tokenize(handle->mctx, chunks, &text, c_bitmaps.data(), c_bitmaps.size());

    std::string output;
    if (tok != 0) {
        LOGE("mtmd_tokenize 失败 code=%d（图片数与 %s 标记数不一致？）",
             tok, mtmd_default_marker());
    } else {
        const int n_tokens = static_cast<int>(mtmd_helper_get_n_tokens(chunks));
        LOGI("多模态 prompt：%d tokens，%zu 张图片，n_ctx=%d", n_tokens, bitmaps.size(), n_ctx);
        // 图片本身很吃 token：不直接失败，而是把生成长度压缩到剩余预算内，
        // 否则默认设置下「2 张图」必然超预算、每次都返回空回答。
        int effectiveMax = max_new;
        const int room = n_ctx - n_tokens - 8;
        if (room < 16) {
            LOGE("多模态 prompt 过长（%d tokens / n_ctx=%d），请减少图片数量或调大上下文长度",
                 n_tokens, n_ctx);
        } else if (handle->cancel.load(std::memory_order_relaxed)) {
            // 图片解码/切词阶段用户已退出：不再做最耗时的视觉编码
            LOGI("视觉生成在编码前被取消");
        } else {
            if (room < effectiveMax) effectiveMax = room;
            // 3) 清空 KV cache 后整体评估（内部会分别处理文本块与图片块）
            llama_memory_clear(llama_get_memory(handle->ctx), true);
            llama_pos new_n_past = 0;
            const int32_t eval = mtmd_helper_eval_chunks(
                    handle->mctx, handle->ctx, chunks,
                    0,               // n_past
                    0,               // seq_id
                    static_cast<int32_t>(llama_n_batch(handle->ctx)),
                    true,            // logits_last
                    &new_n_past);
            if (eval != 0) {
                LOGE("mtmd_helper_eval_chunks 失败 code=%d", eval);
            } else {
                output = runSampling(handle, effectiveMax,
                                     temperature, topP, topK, repeatPenalty);
            }
        }
    }

    mtmd_input_chunks_free(chunks);
    for (auto *bmp : bitmaps) mtmd_bitmap_free(bmp);
    return env->NewStringUTF(output.c_str());
}
