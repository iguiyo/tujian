## v1.0.28

### 移除云端 AI（完全本地化）
- AI 板块只保留本地 GGUF 离线对话，删除云端配置页、云端客户端与 API Key 存储
- 数据库升级到 v8：删除 `cloud_ai_config` 表，历史云端会话自动切换为本地会话
- 移除明文 HTTP 放行配置，仅保留模型下载所需的 HTTPS 访问
- 图鉴 / 计划的「AI 分析」入口改为使用当前加载的本地模型

### 修复本地模型输出语无伦次（根因）
- **stale 原生库**：APK 内置的 `libllama_jni.so` 早于采样修复，现已重新编译打包
- **采样器参数错误**：`llama_sampler_init_penalties` 按新 API 传入
  `(n_vocab, last_n, repeat, freq, present)`，此前把重复惩罚当成 last_n、repeat 传 0，
  导致正 logit 被除以 0（inf），采样分布被破坏
- **KV cache 未清理**：每次生成前调用 `llama_memory_clear`，跨会话/多轮不再复用旧上下文
- **prompt 溢出**：按 token 预算裁剪历史，超出 `n_ctx` 时保留最近的对话，避免 decode 失败
- **历史消息污染**：`[THINK:...]` / `[STATS:...]` 等内部标记不再进入模型上下文
- **UTF-8 截断**：生成长度用尽时裁掉不完整的 UTF-8 尾部，避免乱码

### 其他修复
- 视频封面抽帧的 MediaMetadataRetriever 泄漏与空指针告警

---

APK 目标设备: Android 8.0+ (API 26+), arm64-v8a
