# Patch build.ninja: strip cmd.exe wrapper + regenerate blocks + no BOM
$ErrorActionPreference = 'Stop'
$file = $args[0]
$lines = [System.IO.File]::ReadAllLines($file, [Text.Encoding]::UTF8)

$cex = [char]99 + [char]109 + [char]100 + '.exe'
$pack = $cex + ' ' + [char]47 + [char]67 + ' ' + [char]34 + 'cd /D '
$DQ = [char]34

$result = New-Object System.Collections.Generic.List[string]
$skipBlock = $false

foreach ($line in $lines) {
    if ($line.Contains('regenerate-during-build')) { continue }
    if ($line.Contains('pool = console')) { continue }
    if ($line.Contains('restat = 1')) { continue }
    if ($line.TrimStart().StartsWith('build build.ninja:')) { $skipBlock = $true; continue }
    if ($skipBlock -and $line.TrimStart().StartsWith('build ')) { $skipBlock = $false }
    if ($skipBlock) { continue }

    if ($line.Contains($pack)) {
        $idx = $line.IndexOf($pack)
        $rest = $line.Substring($idx + $pack.Length)
        $andIdx = $rest.IndexOf(' && ')
        if ($andIdx -ge 0) {
            $body = $rest.Substring($andIdx + 4)
        } else {
            $body = $rest
        }
        $body = $body.TrimEnd()
        if ($body.EndsWith($DQ)) {
            $body = $body.Substring(0, $body.Length - 1)
        }
        $cmdEq = $line.IndexOf('COMMAND = ')
        if ($cmdEq -ge 0) {
            $prefix = $line.Substring(0, $cmdEq + 10)
            $result.Add($prefix + $body)
            continue
        }
    }
    $result.Add($line)
}

# KEY: write WITHOUT BOM
$utf8NoBom = [System.Text.UTF8Encoding]::new($false)
[System.IO.File]::WriteAllLines($file, $result, $utf8NoBom)
Write-Host "Patched: $($lines.Count) -> $($result.Count) lines (no BOM)"
