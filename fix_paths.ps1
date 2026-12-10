# Fix path escape bug: D$:/xxx -> D:/xxx (CMake Ninja generator Windows drive letter quirk)
$ErrorActionPreference = 'Stop'
$file = $args[0]
$lines = [System.IO.File]::ReadAllLines($file, [Text.Encoding]::UTF8)

$result = foreach ($line in $lines) {
    # Replace patterns like "D$:/", "C$:/", "E$:\"  ->  "D:/", "C:/", "E:\"
    # Match: drive letter + $ + colon + slash or backslash
    $fixed = [regex]::Replace($line, '([A-Za-z])\$:([/\\])', '$1:$2')
    $fixed
}

$utf8NoBom = [System.Text.UTF8Encoding]::new($false)
[System.IO.File]::WriteAllLines($file, $result, $utf8NoBom)
Write-Host "Fixed paths in $file. Lines: $($lines.Count)"

# Check how many replacements were made
$count = 0
foreach ($l in $lines) { if ($l -match '[A-Za-z]\$:') { $count++ } }
Write-Host "Lines with D$: pattern before fix: $count"
