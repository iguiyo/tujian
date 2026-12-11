# 图鉴 · Tujian

一款纯本地优先的安卓私人记录与目标追踪工具。

- **不收集任何用户数据**：图鉴记录、计划打卡、AI 对话、self 模块全部保存在本机私有目录
- **不主动上传**：联网仅发生在本地模型文件下载
- **可离线 AI**：内置 llama.cpp 推理引擎，加载 GGUF 模型后可完全离线对话（无云端 AI）

| 模块 | 说明 |
|---|---|
| 📖 图鉴 | 多栏目自由记录（观影/读书/追剧/原创...），每栏目自定义字段 |
| ✅ 计划 | 目标追踪 + 打卡日历，折线图查看趋势 |
| 🤖 AI | 仅本地 GGUF 离线对话，思考折叠、流式输出 |
| 👤 self | 健身 / 饮食 / 开发 / 自媒体 / 咨询 / 游戏 六个子模块 |

---

## 🎨 在线交互原型

不用安装 APK，直接用浏览器体验完整交互——底部 Tab 切换、图鉴栏目录入、计划打卡、AI 对话界面、self 各子模块都可以真实点击。

**▶ 在线体验：<https://iguiyo.github.io/tujian/>**

- 单文件实现，零外部依赖，手机浏览器打开体验最佳（界面按 390×844 设计）
- 也可直接看源码：[图鉴-交互原型.html](图鉴-交互原型.html)
- 在线版仅用于演示界面与交互，数据不落库；实际功能请安装 APK

---

## 技术栈

- Kotlin + Jetpack Compose（Material 3，单 Activity 导航）
- Room v4（15 张数据表，含 self 专属表）
- WorkManager（模型下载、打卡提醒）
- llama.cpp（本地 GGUF 推理，可选）
- minSdk 26 / targetSdk 35 / JDK 17 / AGP 8.7

## 构建

1. 安装 Android SDK（platform 35、build-tools 35），在项目根目录创建 `local.properties`：

```properties
sdk.dir=D:\\your\\android-sdk
```

2. 编译 Debug 包：

```powershell
.\gradlew.bat assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

> 项目路径允许包含中文（gradle.properties 已开启 `android.overridePathCheck=true`）。

### 启用本地 GGUF 推理（可选）

默认安装包**已内置** arm64-v8a 的 llama.cpp 原生库，导入/下载 GGUF 模型后即可离线对话。

```powershell
.\build-llama.ps1
```

脚本自动检查 NDK r27c + CMake 3.22.1 + ninja + llama.cpp 源码，构建带 `libllama_jni.so` 的 APK。首次 native 编译约 10–15 分钟。

## 目录结构

```
app/src/main/java/com/iguiyo/tujian
├── ai/              # LlamaEngine + NativeLlamaEngine + LocalModelManager + 模型下载
├── data/
│   ├── db/          # Room v4（15 张表：图鉴/计划/self 6 模块/AI 设置）
│   └── entity/      # 数据实体
├── ui/
│   ├── gallery/     # 图鉴多栏目
│   ├── plan/        # 计划 + 打卡
│   ├── ai/          # ChatScreen + ModelManageScreen + ThinkSplitter
│   ├── self/        # 健身 + 饮食 + 开发 + 自媒体 + 咨询 + 游戏 + StableCalendar
│   ├── profile/     # 设置 / 备份 / 存储清理 / 关于
│   └── theme/       # 7 套主题
├── util/            # ExportDirProvider + WordExporter + PdfExporter + BackupManager + ThinkSplitter
└── worker/          # 模型下载 Worker
app/src/main/cpp/    # llama.cpp 源码 + llama_jni.cpp（JNI 桥接）
app/src/main/jniLibs/arm64-v8a/  # 预编译的 5 个 .so（可选）
```

## 数据与隐私

- 所有业务数据保存在 `getExternalFilesDir()` / 内部存储，媒体文件只保存相对路径
- 应用完全本地运行，不包含任何云端 AI 接口与密钥存储
- 删除应用即删除全部本地数据
- 应用私有目录、不申请 MANAGE_EXTERNAL_STORAGE

## 导出功能

Word/PDF 导出默认写入公共目录：`手机存储/Documents/图鉴导出/`，用户可直接通过文件管理器访问。

---

## License

MIT License © iguiyo
