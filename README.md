# 图鉴 · Tujian

一款纯本地优先的安卓私人记录与目标追踪工具。

- **不收集任何用户数据**：图鉴记录、计划打卡、AI 对话、self 模块全部保存在本机私有目录
- **不主动上传**：联网仅发生在本地模型文件下载
- **可离线 AI**：内置 llama.cpp 推理引擎，加载 GGUF 模型后可完全离线对话（无云端 AI）

## 应用结构

底部四个一级板块：**图鉴 / self / AI / 设置**。

| 板块 | 说明 |
|---|---|
| 📖 图鉴 | 多栏目自由记录（观影 / 读书 / 追剧 / 原创…），每栏目自定义字段（文本 / 数值 / 图片 / 音频 / 视频 / 品质标签），收藏等级与解锁进度 |
| 👤 self | 今日概览 + 7 个自管理入口：今日计划、健身计划、饮食计划、开发工作、自媒体、咨询工作、游戏娱乐；每条记录支持配图与视频 |
| 🤖 AI | 仅本地 GGUF 离线对话，思考内容折叠、思考/不思考切换、流式输出；视觉模型（主模型 + mmproj）可直接发图识图 |
| ⚙️ 设置 | 数据备份与恢复、导出文件管理、缓存清理、7 套主题、Word / PDF 导出、关于 |

> `计划` 已并入 self 板块的「今日计划」，不再作为独立一级板块。

## 下载安装

前往 **[v1.1.8 Release](https://github.com/iguiyo/tujian/releases/tag/v1.1.8)** 下载与设备架构匹配的安装包：

- `tujian-v1.1.8-arm64-v8a.apk`：推荐，适用于绝大多数现代 Android 设备
- `tujian-v1.1.8-armeabi-v7a.apk`：适用于旧的 32 位设备
- 系统要求：Android 8.0（API 26）及以上

v1.1.8 使用正式证书签名。如果之前安装过其他证书签名的版本，需要先卸载旧版再安装。

## v1.1.8 更新要点

- **计划打卡记录可编辑**：点击任意一条打卡记录即可回填数值、备注、配图与视频，保存后原地更新
- **打卡支持视频**：计划打卡与 self 各模块统一支持图片 + 视频附件，可全屏预览播放
- **模型下载更稳**：视觉推荐模型换成魔搭上有完整 mmproj 的仓库；仅在 HuggingFace 上的仓库（Llama / Phi / Mistral）选中后自动切到 HF Mirror，避免一上来就 404
- **导入失败可定位**：图片改为单次输入流解码（修复部分机型「选完图立刻失败」），视频扩展名按 MIME 兜底推导；失败时直接显示具体原因（格式不支持 / 空间不足 / 目录不可写）
- **存储与目录加固**：私有目录写入前做可写性探测，外置存储不可写时自动回退内部目录；下载前检查剩余空间
- **内存与后台优化**：选图进入相册不再触发模型释放重载，仅在系统真正内存紧张时释放推理资源
- **关于页更新**：补充板块说明、本地 AI 能力、隐私与使用提示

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
- Room 2.6.1（数据库版本 11，含图鉴、计划、self 与 AI 数据表）
- WorkManager（模型下载、打卡提醒）
- llama.cpp + libmtmd（本地 GGUF 推理与视觉，可选）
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

产物位于 `app/build/outputs/apk/release/`，发布时重命名为：

- `app-arm64-v8a-release.apk` → `tujian-v1.1.8-arm64-v8a.apk`
- `app-armeabi-v7a-release.apk` → `tujian-v1.1.8-armeabi-v7a.apk`

### 发布签名

在项目根目录填写 `keystore.properties`（已 gitignore，密钥不入库）：

```properties
storeFile=tujian-release.jks
storePassword=你的密钥库密码
keyAlias=tujian
keyPassword=你的密钥密码
```

没有密钥库时先生成一次：

```powershell
keytool -genkeypair -v -keystore tujian-release.jks -alias tujian -keyalg RSA -keysize 2048 -validity 36500
```

`storeFile` 相对项目根目录（也可写绝对路径）。三项信息齐全时 `assembleRelease` 自动使用正式签名，否则回退 debug 签名，不影响构建。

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
│   ├── db/          # Room（数据库版本 11：图鉴/计划/self/AI 设置）
│   └── entity/      # 数据实体
├── ui/
│   ├── gallery/     # 图鉴多栏目
│   ├── plan/        # 计划打卡 + self 首页与各子模块入口
│   ├── ai/          # ChatScreen + ModelDownloadScreen + ModelManageScreen
│   ├── self/        # 健身 + 饮食 + 开发 + 自媒体 + 咨询 + 游戏 + StableCalendar
│   ├── profile/     # 设置 / 备份 / 存储清理 / 关于
│   ├── components/  # 媒体附件、图表、通用控件
│   └── theme/       # 三套主题材质、明暗配色、Haze 模糊与性能模式
├── util/            # ExportDirProvider + WordExporter + PdfExporter + BackupManager
└── worker/          # 模型下载、打卡提醒 Worker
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
