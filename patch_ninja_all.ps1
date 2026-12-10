# Patch ALL rules.ninja files + build.ninja in output dir
# 1. Strip cmd.exe /C "..." wrapper from rules.ninja command lines
# 2. Strip cmd.exe /C "cd . && ..." from build.ninja custom commands
# 3. Remove PRE_LINK/POST_BUILD = cd .
$ErrorActionPreference = 'Stop'
$outDir = $args[0]
$cex = [char]99 + [char]109 + [char]100 + '.exe'
$DQ = [char]34

$utf8NoBom = [System.Text.UTF8Encoding]::new($false)
$patched = 0

function Patch-NinjaFile {
    param([string]$file)
    $script:patched++
    $lines = [System.IO.File]::ReadAllLines($file, [Text.Encoding]::UTF8)
    $out = New-Object System.Collections.Generic.List[string]

    foreach ($line in $lines) {
        # Remove PRE_LINK = cd . and POST_BUILD = cd .
        if ($line -match '^\s*PRE_LINK\s*=\s*cd \.\s*$') { continue }
        if ($line -match '^\s*POST_BUILD\s*=\s*cd \.\s*$') { continue }

        # Remove restat lines (was linked with regenerate, but in rules it's per-rule)
        if ($line -match '^\s*restat\s*=\s*\$RESTAT\s*$') { continue }

        # Strip cmd.exe /C wrapper from rules.ninja "command = ..." lines
        if ($line -match ('^\s*command\s*=\s*' + [regex]::Escape($cex + ' /C "'))) {
            # Format: command = cmd.exe /C "$PRE_LINK && actual_command && $POST_BUILD"
            #   or    command = cmd.exe /C "actual_command"
            $idx = $line.IndexOf($cex + ' /C "' )
            if ($idx -lt 0) { $out.Add($line); continue }
            # Start after the opening "
            $cmdBody = $line.Substring($idx + ($cex + ' /C "').Length)
            # Remove trailing outer quote
            $cmdBody = $cmdBody.TrimEnd()
            if ($cmdBody.EndsWith($DQ)) {
                $cmdBody = $cmdBody.Substring(0, $cmdBody.Length - 1)
            }
            # Strip $PRE_LINK && and && $POST_BUILD patterns
            $cmdBody = $cmdBody -replace '^\$PRE_LINK\s*&&\s*', ''
            $cmdBody = $cmdBody -replace '\s*&&\s*\$POST_BUILD\s*$', ''
            # Strip standalone "cd . && " or "&& cd ."
            $cmdBody = $cmdBody -replace '^cd \.\s*&&\s*', ''
            $cmdBody = $cmdBody -replace '\s*&&\s*cd \.\s*$', ''
            # Build new line
            $prefixLen = $idx + ('command = ').Length - 0  # keep original indent+prefix structure
            $cmdEq = $line.IndexOf('command = ')
            $newLine = $line.Substring(0, $cmdEq + 'command = '.Length) + $cmdBody.Trim()
            $out.Add($newLine)
            continue
        }

        # Also catch build.ninja COMMAND lines with cmd.exe /C "cd . && ..."
        if ($line -match ('^\s*COMMAND\s*=\s*' + [regex]::Escape($cex + ' /C "'))) {
            $idx = $line.IndexOf($cex + ' /C "' )
            $rest = $line.Substring($idx + ($cex + ' /C "').Length)
            $rest = $rest.TrimEnd()
            if ($rest.EndsWith($DQ)) {
                $rest = $rest.Substring(0, $rest.Length - 1)
            }
            $rest = $rest -replace '^cd \.\s*&&\s*', ''
            $rest = $rest -replace '\s*&&\s*cd \.\s*$', ''
            $cmdEq = $line.IndexOf('COMMAND = ')
            $newLine = $line.Substring(0, $cmdEq + 'COMMAND = '.Length) + $rest.Trim()
            $out.Add($newLine)
            continue
        }

        $out.Add($line)
    }

    [System.IO.File]::WriteAllLines($file, $out, $utf8NoBom)
    Write-Host "  Patched $($script:patched): $file  ($($lines.Count) -> $($out.Count) lines)"
}

Write-Host "=== Patching all ninja files under $outDir ==="

# rules.ninja files
Get-ChildItem $outDir -Recurse -Filter 'rules.ninja' -File | ForEach-Object {
    Patch-NinjaFile $_.FullName
}

# build.ninja (main one)
$mainBuild = Join-Path $outDir 'build.ninja'
if (Test-Path $mainBuild) {
    Patch-NinjaFile $mainBuild
}

# Also any *.ninja files that might be included
Get-ChildItem $outDir -Recurse -Filter '*.ninja' -File | Where-Object {
    $_.Name -ne 'build.ninja' -and $_.Name -ne 'rules.ninja'
} | ForEach-Object {
    Patch-NinjaFile $_.FullName
}

Write-Host "=== Done: patched $patched files ==="
