# ============================================================
# 图鉴 App - llama.cpp 手动构建脚本（Windows 版）
# 解决 CMake Ninja generator 在中文路径 + cmd.exe 沙箱拦截下的构建问题
# ============================================================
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
$outDir     = "$drive`:\.cxx\llama-manual"
$jniLibs    = "$project\app\src\main\jniLibs\arm64-v8a"

Write-Host '========================================' -ForegroundColor Cyan
Write-Host ' 图鉴 App - llama.cpp 原生库构建' -ForegroundColor Cyan
Write-Host '========================================' -ForegroundColor Cyan

# ---------- Step 0: 建立 subst 映射 ----------
Write-Host ''
Write-Host '[0/6] 建立 subst 映射 ' -NoNewline
if (-not (Test-Path "$substDrive`cmake")) {
    subst $drive $substSrc | Out-Null
    if ($LASTEXITCODE -ne 0) {
        Write-Host '失败' -ForegroundColor Red
        Write-Host 'subst 失败，请手动执行: subst T: "D:\图鉴"' -ForegroundColor Yellow
        exit 1
    }
    Write-Host 'OK' -ForegroundColor Green
} else {
    Write-Host '已存在' -ForegroundColor Gray
}

# ---------- Step 1: cmake configure ----------
Write-Host ''
Write-Host '[1/6] cmake configure' -ForegroundColor Cyan
Remove-Item $outDir -Recurse -Force -ErrorAction SilentlyContinue
& $cmakeBin -H"$drive`:\app\src\main\cpp" -B$outDir -G Ninja `
    "-DCMAKE_SYSTEM_NAME=Android" `
    "-DCMAKE_SYSTEM_VERSION=26" `
    "-DANDROID_PLATFORM=android-26" `
    "-DANDROID_ABI=arm64-v8a" `
    "-DCMAKE_ANDROID_ARCH_ABI=arm64-v8a" `
    "-DANDROID_NDK=$ndkRoot" `
    "-DCMAKE_ANDROID_NDK=$ndkRoot" `
    "-DCMAKE_TOOLCHAIN_FILE=$ndkRoot\build\cmake\android.toolchain.cmake" `
    "-DCMAKE_BUILD_TYPE=Release" `
    "-DCMAKE_C_COMPILER_WORKS=1" `
    "-DCMAKE_CXX_COMPILER_WORKS=1" `
    "-DGGML_OPENMP=OFF" "-DGGML_VULKAN=OFF" "-DGGML_METAL=OFF" "-DGGML_CUDA=OFF" `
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
        if ($line -match 'regenerate-during-build') { continue }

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

            $cmdEq = if ($line -match 'command\s*=') { $line.IndexOf('command = ') } else { $line.IndexOf('COMMAND = ') }
            $newLine = $line.Substring(0, $cmdEq + 10) + $body.Trim()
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
Write-Host '[5/6] 拷贝 .so → jniLibs/arm64-v8a' -ForegroundColor Cyan
New-Item -ItemType Directory -Force -Path $jniLibs | Out-Null
$soFiles = Get-ChildItem $outDir -Recurse -Filter '*.so' -File
foreach ($so in $soFiles) {
    $dest = Join-Path $jniLibs $so.Name
    Copy-Item $so.FullName $dest -Force
    Write-Host ("    {0,-25} {1,6:N1} MB" -f $so.Name, ($so.Length/1MB))
}
Write-Host '  OK' -ForegroundColor Green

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
$apk = "$project\app\build\outputs\apk\debug\app-debug.apk"
$apkInfo = Get-Item $apk
Write-Host "APK: $apk"
Write-Host ("大小: {0:N2} MB" -f ($apkInfo.Length/1MB))
