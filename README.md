# 图鉴

纯本地优先的安卓记录与目标追踪 App：图鉴 / 计划 / AI / 我的 四个模块，除云端 AI 请求与模型下载外不联网，不主动上传任何用户数据。

## 技术栈

- Kotlin + Jetpack Compose（Material 3，单 Activity）
- Room（本地数据库）
- WorkManager（模型下载、打卡提醒）
- minSdk 26 / targetSdk 35 / JDK 17

## 构建

1. 安装 Android SDK（platform 35、build-tools 35），并在项目根目录创建 `local.properties`：

```properties
sdk.dir=D:\\your\\android-sdk
```

2. 编译 Debug 包：

```powershell
.\gradlew.bat assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

> 项目路径允许包含中文（已在 `gradle.properties` 中开启 `android.overridePathCheck`）。

## 本地 GGUF 推理（可选）

默认安装包**不包含** llama.cpp 原生库，云端 AI 对话、模型下载 / 导入 / 管理功能均正常可用；本地推理会在界面提示「未内置原生库」。

如需启用本地推理：

```powershell
.\build-llama.ps1
```

脚本会自动检查并引导补齐所有依赖（NDK r27c + CMake 3.22.1 + ninja + llama.cpp 源码），然后构建带 `libllama_jni.so` 的 APK。首次 native 编译约 10–15 分钟。

### 手动步骤（也可以直接执行）

1. 下载 NDK r27c（`https://dl.google.com/android/repository/android-ndk-r27c-windows.zip`）
   解压到 `ndk\27.0.12077973`（Revision 27.2.12479018）
2. NDK r27c 已**不内置** ninja，单独下载 `https://github.com/ninja-build/ninja/releases/latest/download/ninja-win.zip`
   把 `ninja.exe` 放到 `ndk\27.0.12077973\prebuilt\windows-x86_64\bin\`
3. 下载官方 CMake 3.22.1（`https://dl.google.com/android/repository/cmake-3.22.1-windows.zip`）
   解压到 `cmake\3.22.1`（自带 ninja.exe），在 `local.properties` 里加：
   ```properties
   cmake.dir=D:\\图鉴\\cmake\\3.22.1
   ```
4. 拉 llama.cpp 源码：
   ```powershell
   git clone --depth 1 https://github.com/ggerganov/llama.cpp.git app/src/main/cpp/llama.cpp
   ```
5. 构建：
   ```powershell
   .\gradlew.bat assembleDebug -PwithLlama=true
   ```

APK 位置：`app/build/outputs/apk/debug/app-debug.apk`，native 库在 `lib\arm64-v8a\libllama_jni.so`。

## 目录结构

```
app/src/main/java/com/iguiyo/tujian
├── ai/          # 云端 SSE、llama.cpp 引擎、硬件检测、模型下载
├── data/
│   ├── db/      # Room 实体、DAO、数据库
│   ├── model/   # 枚举与数据模型
│   └── repo/    # 图鉴 / 计划 / AI / 设置 / 模型仓库
├── ui/
│   ├── components/  # 共用折线图、通用组件
│   ├── gallery/     # 图鉴模块
│   ├── plan/        # 计划模块
│   ├── ai/          # AI 模块
│   ├── profile/     # 我的 / 设置 / 清理 / 备份
│   └── theme/       # 7 套主题
├── util/        # 加密、文件、图片、日期、备份
└── worker/      # 模型下载、打卡提醒
```

## 数据与隐私

- 所有业务数据保存在应用私有目录（`getExternalFilesDir` / 内部存储），媒体文件只保存相对路径。
- 云端 API Key 使用 Android Keystore AES-GCM 加密后入库，不保存明文。
- 删除应用即删除全部本地数据。
