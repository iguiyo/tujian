# 图鉴 - 带 llama.cpp 原生推理的 APK 构建脚本
# 在 PowerShell 5+ 里执行，首次运行前先 Set-ExecutionPolicy RemoteSigned
# 用法：右键 PowerShell 终端在仓库根目录下运行： .\build-llama.ps1
#
# 前置条件（脚本会自动检查）：
#   1. NDK r27c 解压到 ndk\27.0.12077973（source.properties 里 Revision=27.2.12479018）
#      下载：https://dl.google.com/android/repository/android-ndk-r27c-windows.zip
#      然后：ninja.exe 必须放到 ndk\27.0.12077973\prebuilt\windows-x86_64\bin\（NDK r27c 已不内置）
#      ninja：https://github.com/ninja-build/ninja/releases/latest/download/ninja-win.zip
#   2. 官方 CMake 3.22.1 解压到 cmake\3.22.1（bin\cmake.exe 和 bin\ninja.exe 都在）
#      下载：https://dl.google.com/android/repository/cmake-3.22.1-windows.zip
#      然后 local.properties 里加一行：cmake.dir=<绝对路径到 cmake\3.22.1>
#   3. llama.cpp 源码在 app\src\main\cpp\llama.cpp\（目录下直接有 CMakeLists.txt）
#      git clone --depth 1 https://github.com/ggerganov/llama.cpp.git app/src/main/cpp/llama.cpp
#   4. Java 17 + Android SDK（已在 local.properties 里配置 sdk.dir）

$ErrorActionPreference = 'Stop'

Write-Host '=== 图鉴 llama.cpp 原生构建脚本 ===' -ForegroundColor Cyan

$ndk = Resolve-Path '.\ndk\27.0.12077973' -ErrorAction SilentlyContinue
$cmake = Resolve-Path '.\cmake\3.22.1' -ErrorAction SilentlyContinue
$llama = Resolve-Path '.\app\src\main\cpp\llama.cpp' -ErrorAction SilentlyContinue
$propFile = Resolve-Path '.\local.properties' -ErrorAction SilentlyContinue

function Check($name, $ok, $hint) {
    if ($ok) { Write-Host "  [OK] $name" -ForegroundColor Green }
    else     { Write-Host "  [!!] $name  — $hint" -ForegroundColor Red }
}

Write-Host '前置检查：'
Check 'NDK 27.0.12077973'      ($null -ne $ndk)   '下载 android-ndk-r27c-windows.zip 解压到 ndk\27.0.12077973'
Check 'ninja.exe 在 NDK bin'   (Test-Path '.\ndk\27.0.12077973\prebuilt\windows-x86_64\bin\ninja.exe') '下载 ninja-win.zip 放到 ndk\...\bin'
Check 'CMake 3.22.1'           ($null -ne $cmake) '下载 cmake-3.22.1-windows.zip 解压到 cmake\3.22.1'
Check 'cmake.dir 在 local.properties' ($(Get-Content '.\local.properties' -ErrorAction SilentlyContinue | Select-String 'cmake.dir=')) 'local.properties 加 cmake.dir=<路径>'
Check 'llama.cpp 源码'          ($null -ne $llama) 'git clone --depth 1 https://github.com/ggerganov/llama.cpp.git app/src/main/cpp/llama.cpp'
Check 'local.properties 存在'   ($null -ne $propFile) '配置 sdk.dir=...'

$missing = @()
if (-not $ndk)   { $missing += 'NDK' }
if (-not (Test-Path '.\ndk\27.0.12077973\prebuilt\windows-x86_64\bin\ninja.exe')) { $missing += 'ninja.exe' }
if (-not $cmake) { $missing += 'CMake 3.22.1' }
if (-not (Get-Content '.\local.properties' | Select-String 'cmake.dir=')) { $missing += 'local.properties 里的 cmake.dir' }
if (-not $llama) { $missing += 'llama.cpp 源码' }

if ($missing.Count -gt 0) {
    Write-Host "缺少：$($missing -join ', ')，请先补齐再跑。" -ForegroundColor Red
    exit 1
}

Write-Host ''
Write-Host '=== 清理旧构建产物 ===' -ForegroundColor Cyan
Remove-Item '.\app\.cxx' -Recurse -Force -ErrorAction SilentlyContinue
Remove-Item '.\app\build' -Recurse -Force -ErrorAction SilentlyContinue
Remove-Item '.cxx' -Recurse -Force -ErrorAction SilentlyContinue
Remove-Item '.externalNativeBuild' -Recurse -Force -ErrorAction SilentlyContinue

Write-Host ''
Write-Host '=== 开始构建（首次 native 编译会比较慢，大概 10-15 分钟） ===' -ForegroundColor Cyan
$env:GRADLE_USER_HOME = '$env:USERPROFILE\.gradle'
& .\gradlew.bat assembleDebug -PwithLlama=true --no-daemon --console=plain

Write-Host ''
if ($LASTEXITCODE -eq 0) {
    $apk = Resolve-Path '.\app\build\outputs\apk\debug\app-debug.apk'
    $so  = Get-ChildItem '.\app\build\intermediates\merged_native_libs\debug\out\lib\arm64-v8a\*.so' -ErrorAction SilentlyContinue
    Write-Host "构建成功！APK：$apk" -ForegroundColor Green
    Write-Host "大小：$([math]::Round($apk.Length / 1MB, 2)) MB"
    if ($so) {
        Write-Host '打包进 APK 的 native 库：'
        $so | ForEach-Object { Write-Host "  $($_.Name)  $([math]::Round($_.Length/1MB,2)) MB" }
    } else {
        Write-Host '[注意] 没找到 .so，说明 native 编译没真正跑起来，检查上面的日志' -ForegroundColor Yellow
    }
} else {
    Write-Host "构建失败（exit=$LASTEXITCODE），看上面日志排错" -ForegroundColor Red
}
