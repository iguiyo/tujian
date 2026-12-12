# 图鉴 · Tujian

一款纯本地优先的安卓私人记录与目标追踪工具。

- **不收集任何用户数据**：图鉴记录、计划打卡、AI 对话、self 模块全部保存在本机私有目录
- **不主动上传**：联网仅发生在本地模型文件下载
- **可离线 AI**：内置 llama.cpp 推理引擎，加载 GGUF 模型后可完全离线对话（无云端 AI）

| 模块 | 说明 |
|---|---|
| 📖 图鉴 | 多栏目自由记录（观影/读书/追剧/原创...），每栏目自定义字段 |
| ✅ 计划 | 目标追踪 + 打卡日历，折线图查看趋势 |
| 🤖 AI | 仅本地 GGUF 离线对话，思考折叠、流式输出；视觉模型可看图 |
| 👤 self | 计划 / 健身 / 饮食 / 开发 / 自媒体 / 咨询 / 游戏 / 图鉴总览 八个入口 |

## 下载安装

前往 **[v1.1.7 Release](https://github.com/iguiyo/tujian/releases/tag/v1.1.7)** 下载与设备架构匹配的安装包：

- `arm64-v8a`：5.71 MiB，推荐，适用于绝大多数现代 Android 设备
- `armeabi-v7a`：5.35 MiB，适用于旧的 32 位设备
- 系统要求：Android 8.0（API 26）及以上

当前安装包使用 debug 证书签名，便于直接安装体验；正式分发时可替换为独立发布签名。

## 主题画风

- **抽屉收纳**：木纹背景、奶油卡片、细边与抽屉拉手，提供明暗两套配色
- **图书书页**：纸页横线、装订细节与钢笔色强调，提供明暗两套配色
- **玻璃拟态**：半透明磨砂、真实背景模糊，无卡片描边与阴影，提供明暗两套配色
- **性能模式**：在「设置 → 外观」中关闭纹理、模糊与装饰，优先保证低配设备流畅度

---

## 🎨 在线交互原型

不用安装 APK，直接用浏览器体验完整交互——底部 Tab 切换、图鉴栏目录入、计划打卡、AI 对话界面、self 各子模块都可以真实点击。

**▶ 在线体验：<https://iguiyo.github.io/tujian/>**

- 单文件实现，零外部依赖；支持三套主题材质、移动端安全区与不同屏幕尺寸
- 也可直接看源码：[图鉴-交互原型.html](图鉴-交互原型.html)
- 在线版仅用于演示界面与交互，数据不落库；实际功能请安装 APK

---

## 技术栈

- Kotlin + Jetpack Compose（Material 3，单 Activity 导航）
- Room 2.6.1（数据库版本 9，含图鉴、self 与 AI 数据表）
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

产物按 ABI 拆分：

- `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk`
- `app/build/outputs/apk/debug/app-armeabi-v7a-debug.apk`

Release 构建会额外启用 R8、资源压缩与原生库压缩；原生构建脚本会自动剥离无用调试符号：

```powershell
.\gradlew.bat assembleRelease
```

产物位于 `app/build/outputs/apk/release/`。

> 项目路径允许包含中文（gradle.properties 已开启 `android.overridePathCheck=true`）。

### 启用本地 GGUF 推理（可选）

安装包内置 arm64-v8a 与 armeabi-v7a 的 llama.cpp 原生库，导入/下载 GGUF 模型后即可离线对话。直接构建 APK 会使用仓库中的预编译 `.so`，无需安装 NDK。

仅在需要重新编译原生库时，先将 llama.cpp 源码放入 `app/src/main/cpp/llama.cpp/`（该目录不入库），再分别执行：

```powershell
.\build-llama.ps1 -Abi arm64-v8a -NativeOnly
.\build-llama.ps1 -Abi armeabi-v7a -NativeOnly
.\gradlew.bat assembleRelease
```

脚本使用项目内置 NDK r27 + CMake 3.22.1 + ninja 与 `app/src/main/cpp/llama.cpp` 源码，生成 `libllama_jni.so` 等原生库。省略 `-NativeOnly` 时会继续构建 Debug APK。

## 目录结构

```
app/src/main/java/com/iguiyo/tujian
├── ai/              # LlamaEngine + NativeLlamaEngine + LocalModelManager + 模型下载
├── data/
│   ├── db/          # Room（数据库版本 9：图鉴/计划/self/AI 设置）
│   └── entity/      # 数据实体
├── ui/
│   ├── gallery/     # 图鉴多栏目
│   ├── plan/        # 计划 + 打卡
│   ├── ai/          # ChatScreen + ModelManageScreen + ThinkSplitter
│   ├── self/        # 健身 + 饮食 + 开发 + 自媒体 + 咨询 + 游戏 + StableCalendar
│   ├── profile/     # 设置 / 备份 / 存储清理 / 关于
│   └── theme/       # 三套主题材质、明暗配色、Haze 模糊与性能模式
├── util/            # ExportDirProvider + WordExporter + PdfExporter + BackupManager + ThinkSplitter
└── worker/          # 模型下载 Worker
app/src/main/cpp/    # llama.cpp 源码 + llama_jni.cpp（JNI 桥接）
app/src/main/jniLibs/    # 两种 ABI 各自的 llama.cpp 预编译原生库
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
