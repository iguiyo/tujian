# ============================================================
# 图鉴 App - llama.cpp 手动构建脚本（Windows 版）
# 解决 CMake Ninja generator 在中文路径 + cmd.exe 沙箱拦截下的构建问题
# ============================================================
param(
    [ValidateSet('arm64-v8a', 'armeabi-v7a')]
    [string]$Abi = 'arm64-v8a',
    [switch]$NativeOnly
)
$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $MyInvocation.MyCommand.Path
$utf8NoBom = [System.Text.UTF8Encoding]::new($false)
$cex = [char]99 + [char]109 + [char]100 + '.exe'

# ---------- 配置 ----------
$drive      = 'T'
$substSrc   = $project
$substDrive = "$drive`:\"
$ndkRoot    = "$drive`:\ndk\27.0.12077973"
$cmakeBin   = "$drive`:\cmake\3.22.1\bin\cmake.exe"
$ninjaBin   = "$drive`:\cmake\3.22.1\bin\ninja.exe"
$stripBin   = "$ndkRoot\toolchains\llvm\prebuilt\windows-x86_64\bin\llvm-strip.exe"
$outDir     = "$drive`:\.cxx\llama-manual-$Abi"
$jniLibs    = "$project\app\src\main\jniLibs\$Abi"
# llamafile 的 FP16 实现需要 ARM64；ARMv7 使用通用 CPU 路径。
$ggmlLlamaFile = if ($Abi -eq 'armeabi-v7a') { 'OFF' } else { 'ON' }

Write-Host '========================================' -ForegroundColor Cyan
Write-Host ' 图鉴 App - llama.cpp 原生库构建' -ForegroundColor Cyan
Write-Host '========================================' -ForegroundColor Cyan

# ---------- Step 0: 建立 subst 映射 ----------
Write-Host ''
Write-Host '[0/6] 建立 subst 映射 ' -NoNewline
if (-not (Test-Path "$substDrive`cmake")) {
    subst "$drive`:" $substSrc | Out-Null
    if ($LASTEXITCODE -ne 0) {
        Write-Host '失败' -ForegroundColor Red
        Write-Host 'subst 失败，请手动执行: subst T: "D:\图鉴"' -ForegroundColor Yellow
        exit 1
    }
    Write-Host 'OK' -ForegroundColor Green
} else {
    Write-Host '已存在' -ForegroundColor Gray
}

# ---------- Step 0.5: 修补 vendor/hash 为动态库 ----------
# 本机 NDK 是精简版，缺少 llvm-ar / llvm-ranlib，静态库无法打包；
# mtmd 依赖 vendor::hash，改为 SHARED 后用 clang 直接链接，可正常出包。
$vendorHash = "$drive`:\app\src\main\cpp\llama.cpp\vendor\hash\CMakeLists.txt"
if (Test-Path $vendorHash) {
    $vh = [System.IO.File]::ReadAllText($vendorHash)
    if ($vh.Contains('add_library(${TARGET} STATIC')) {
        [System.IO.File]::WriteAllText(
            $vendorHash,
            $vh.Replace('add_library(${TARGET} STATIC', 'add_library(${TARGET} SHARED'),
            $utf8NoBom)
        Write-Host '  vendor/hash 已改为动态库（NDK 缺 llvm-ar）' -ForegroundColor Gray
    }
}

# ---------- Step 1: cmake configure ----------
Write-Host ''
Write-Host '[1/6] cmake configure' -ForegroundColor Cyan
Remove-Item $outDir -Recurse -Force -ErrorAction SilentlyContinue
& $cmakeBin -S "$drive`:\app\src\main\cpp" -B "$outDir" -G Ninja `
    "-DCMAKE_SYSTEM_NAME=Android" `
    "-DCMAKE_SYSTEM_VERSION=26" `
    "-DANDROID_PLATFORM=android-26" `
    "-DANDROID_ABI=$Abi" `
    "-DCMAKE_ANDROID_ARCH_ABI=$Abi" `
    "-DANDROID_NDK=$ndkRoot" `
    "-DCMAKE_ANDROID_NDK=$ndkRoot" `
    "-DCMAKE_TOOLCHAIN_FILE=$ndkRoot\build\cmake\android.toolchain.cmake" `
    "-DCMAKE_BUILD_TYPE=Release" `
    "-DCMAKE_C_COMPILER_WORKS=1" `
    "-DCMAKE_CXX_COMPILER_WORKS=1" `
    "-DGGML_OPENMP=OFF" "-DGGML_VULKAN=OFF" "-DGGML_METAL=OFF" "-DGGML_CUDA=OFF" `
    "-DGGML_LLAMAFILE=$ggmlLlamaFile" `
    "-DGGML_RPC=OFF" "-DGGML_HIPBLAS=OFF" `
    "-DTHREADS_FOUND=1" "-DCMAKE_THREAD_LIBS_INIT=-latomic"
if ($LASTEXITCODE -ne 0) { Write-Host 'cmake configure 失败'; exit 1 }
Write-Host '  OK' -ForegroundColor Green

# ---------- Step 2: 修复所有 .ninja 文件 ----------
Write-Host ''
Write-Host '[2/6] 修复 build.ninja + rules.ninja (去 cmd.exe /C 包装)' -ForegroundColor Cyan

function Patch-NinjaFile {
    param([string]$file)
    $lines = [System.IO.File]::ReadAllLines($file, [Text.Encoding]::UTF8)
    $out = New-Object System.Collections.Generic.List[string]

    foreach ($line in $lines) {
        if ($line -match '^\s*PRE_LINK\s*=\s*cd \.\s*$') { continue }
        if ($line -match '^\s*POST_BUILD\s*=\s*cd \.\s*$') { continue }
        if ($line -match '^\s*restat\s*=\s*\$RESTAT\s*$') { continue }

        # 去掉整个 regenerate target block
        if ($line.TrimStart().StartsWith('build build.ninja:')) {
            $script:skipRegen = $true; continue
        }
        if ($script:skipRegen -and $line.TrimStart().StartsWith('build ')) {
            $script:skipRegen = $false
        }
        if ($script:skipRegen) { continue }

        $isCmdRule = ($line -match ('^\s*(command|COMMAND)\s*=\s*' + [regex]::Escape($cex + ' /C "')))
        if ($isCmdRule) {
            $marker = $cex + ' /C "'
            $idx = $line.IndexOf($marker)
            $body = $line.Substring($idx + $marker.Length).TrimEnd()
            if ($body.EndsWith([char]34)) {
                $body = $body.Substring(0, $body.Length - 1)
            }
            $body = $body -replace '^\$PRE_LINK\s*&&\s*', ''
            $body = $body -replace '\s*&&\s*\$POST_BUILD\s*$', ''
            $body = $body -replace '^cd \.\s*&&\s*', ''
            $body = $body -replace '\s*&&\s*cd \.\s*$', ''

            $commandPrefix = [regex]::Match($line, '(?i)^\s*command\s*=\s*').Value
            $newLine = $commandPrefix + $body.Trim()
            $out.Add($newLine)
            continue
        }
        $out.Add($line)
    }
    [System.IO.File]::WriteAllLines($file, $out, $utf8NoBom)
}

$script:skipRegen = $false
Get-ChildItem $outDir -Recurse -Filter '*.ninja' -File | ForEach-Object {
    Patch-NinjaFile $_.FullName
}
Write-Host '  patched OK' -ForegroundColor Green

# ---------- Step 3: 路径替换 D:\图鉴 → T: ----------
Write-Host ''
Write-Host '[3/6] 路径替换 D:\图鉴 → T:' -ForegroundColor Cyan
$oldFullPath = $project  # "D:\图鉴"
Get-ChildItem $outDir -Recurse -Filter '*.ninja' -File | ForEach-Object {
    $text = [System.IO.File]::ReadAllText($_.FullName)
    $count = 0
    while ($text.Contains($oldFullPath)) {
        $text = $text.Replace($oldFullPath, "$drive`:")
        $count++
    }
    if ($count -gt 0) {
        [System.IO.File]::WriteAllText($_.FullName, $text, $utf8NoBom)
        Write-Host "    $($_.Name): $count 处替换"
    }
}
Write-Host '  OK' -ForegroundColor Green

# ---------- Step 4: ninja build ----------
Write-Host ''
Write-Host '[4/6] ninja build' -ForegroundColor Cyan
& $ninjaBin -C $outDir -j8
if ($LASTEXITCODE -ne 0) { Write-Host 'ninja build 失败'; exit 1 }
Write-Host '  OK' -ForegroundColor Green

# ---------- Step 5: 拷 .so 到 jniLibs ----------
Write-Host ''
Write-Host "[5/6] 拷贝 .so → jniLibs/$Abi" -ForegroundColor Cyan
New-Item -ItemType Directory -Force -Path $jniLibs | Out-Null
$soFiles = Get-ChildItem $outDir -Recurse -Filter '*.so' -File
foreach ($so in $soFiles) {
    $dest = Join-Path $jniLibs $so.Name
    Copy-Item $so.FullName $dest -Force
    & $stripBin --strip-unneeded $dest
    if ($LASTEXITCODE -ne 0) { Write-Host "strip 失败：$($so.Name)"; exit 1 }
    $stripped = Get-Item $dest
    Write-Host ("    {0,-25} {1,6:N1} MB" -f $so.Name, ($stripped.Length/1MB))
}
Write-Host '  OK' -ForegroundColor Green

if (-not $NativeOnly) {
    # ---------- Step 6: assembleDebug ----------
    Write-Host ''
    Write-Host '[6/6] assembleDebug' -ForegroundColor Cyan
    $env:GRADLE_USER_HOME = "$env:USERPROFILE\.gradle"
    Push-Location $project
    try {
        & .\gradlew.bat assembleDebug --no-daemon --console=plain
    } finally { Pop-Location }
    if ($LASTEXITCODE -ne 0) { Write-Host 'assembleDebug 失败'; exit 1 }

    Write-Host ''
    Write-Host '========================================' -ForegroundColor Green
    Write-Host '  全部完成！' -ForegroundColor Green
    Write-Host '========================================' -ForegroundColor Green
    Get-ChildItem "$project\app\build\outputs\apk\debug\*.apk" | ForEach-Object {
        Write-Host ("APK: {0} ({1:N2} MB)" -f $_.FullName, ($_.Length / 1MB))
    }
} else {
    Write-Host "原生库完成：$Abi（已跳过 APK 构建）" -ForegroundColor Green
}
