#requires -Version 5.1
<#
.SYNOPSIS
  按 scripts/sf-symbols-map.tsv 从 glasmio-icons AAR 的 SF Symbols 资产里裁出用到的子集，
  写到 app/src/main/assets/glasmio/sfcompose/（index.sfc + names.sfc + 73.sfc）。

.DESCRIPTION
  AAR 里的 assets/glasmio/sfcompose 是全量 SF Symbols（73 个切片 + index.sfc + names.sfc，约 72MB）。
  项目只用到映射表里的 SF 符号（当前 144 个）：这里按映射表从原切片里切出对应的 symbols/<name>.json 载荷，
  拼成新的 73.sfc，并生成只含这些名字的 index.sfc / names.sfc。

  切片编号用 73（原 AAR 只有 0..72）：app/build.gradle.kts 的 ignoreAssetsPatterns 排除 0..72.sfc，
  我们的 index.sfc / names.sfc 以 app main assets 覆盖 AAR 同名文件，73.sfc 是新增文件。
  升级 Glasmio 后若 AAR 切片数变了，要同步改 build.gradle.kts 的排除列表并重跑本脚本。

  输出目录必须位于 app/src/main/assets/glasmio/sfcompose 之下，写盘前断言、写盘后复核。
#>
[CmdletBinding()]
param(
    [string]$AarPath = '',
    [string]$MapPath = '',
    [string]$OutDir = ''
)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem

$repoRoot = Split-Path -Parent $PSScriptRoot
if (-not $MapPath) { $MapPath = Join-Path $PSScriptRoot 'sf-symbols-map.tsv' }
if (-not $OutDir) { $OutDir = Join-Path $repoRoot 'app\src\main\assets\glasmio\sfcompose' }
$expectedRoot = [System.IO.Path]::GetFullPath((Join-Path $repoRoot 'app\src\main\assets\glasmio\sfcompose'))
$outFull = [System.IO.Path]::GetFullPath($OutDir)
if (-not ($outFull.TrimEnd('\') -ieq $expectedRoot.TrimEnd('\'))) {
    throw "输出目录必须是 $expectedRoot，实际是 $outFull"
}

if (-not $AarPath) {
    $roots = @()
    if ($env:GRADLE_USER_HOME) { $roots += (Join-Path $env:GRADLE_USER_HOME 'caches\modules-2\files-2.1\io.github.neoruaa.glasmio\glasmio-icons') }
    $roots += (Join-Path $env:USERPROFILE '.gradle\caches\modules-2\files-2.1\io.github.neoruaa.glasmio\glasmio-icons')
    $roots += 'E:\DevCache\gradle\caches\modules-2\files-2.1\io.github.neoruaa.glasmio\glasmio-icons'
    foreach ($r in $roots) {
        if (-not (Test-Path $r)) { continue }
        $hit = Get-ChildItem $r -Recurse -Filter 'glasmio-icons-*.aar' -ErrorAction SilentlyContinue |
            Sort-Object Name -Descending | Select-Object -First 1
        if ($hit) { $AarPath = $hit.FullName; break }
    }
    if (-not $AarPath) { throw '找不到 glasmio-icons 的 AAR：请用 -AarPath 指定，或先跑一次 gradle 让依赖落进缓存。' }
}

function Read-EntryText([System.IO.Compression.ZipArchive]$zip, [string]$name) {
    $e = $zip.GetEntry($name)
    if (-not $e) { throw "AAR 里没有 $name" }
    $s = $e.Open()
    try {
        $gz = New-Object System.IO.Compression.GZipStream($s, [System.IO.Compression.CompressionMode]::Decompress)
        $sr = New-Object System.IO.StreamReader($gz, [System.Text.Encoding]::UTF8)
        try { return $sr.ReadToEnd() } finally { $sr.Dispose(); $gz.Dispose() }
    } finally { $s.Dispose() }
}

function Read-EntryBytes([System.IO.Compression.ZipArchive]$zip, [string]$name) {
    $e = $zip.GetEntry($name)
    if (-not $e) { throw "AAR 里没有 $name" }
    $s = $e.Open()
    try {
        $ms = New-Object System.IO.MemoryStream
        $s.CopyTo($ms)
        return $ms.ToArray()
    } finally { $s.Dispose() }
}

function Write-GzipText([string]$path, [string]$text) {
    $bytes = (New-Object System.Text.UTF8Encoding($false)).GetBytes($text)
    $fs = [System.IO.File]::Open($path, [System.IO.FileMode]::Create)
    try {
        $gz = New-Object System.IO.Compression.GZipStream($fs, [System.IO.Compression.CompressionLevel]::Optimal)
        try { $gz.Write($bytes, 0, $bytes.Length) } finally { $gz.Dispose() }
    } finally { $fs.Dispose() }
}

function Expand-GzipBytes([byte[]]$bytes) {
    $ms = New-Object System.IO.MemoryStream(, $bytes)
    try {
        $gz = New-Object System.IO.Compression.GZipStream($ms, [System.IO.Compression.CompressionMode]::Decompress)
        try {
            $out = New-Object System.IO.MemoryStream
            $gz.CopyTo($out)
            return $out.ToArray()
        } finally { $gz.Dispose() }
    } finally { $ms.Dispose() }
}

# ---- 映射表 ----
$map = New-Object System.Collections.Generic.List[object]
foreach ($line in (Get-Content -Path $MapPath -Encoding UTF8)) {
    $t = $line.Trim()
    if (-not $t -or $t.StartsWith('#')) { continue }
    $parts = $t -split "`t"
    if ($parts.Count -ne 2) { throw "映射表行格式不对（应为 HugeIcons<TAB>SF 名）: $line" }
    $map.Add([pscustomobject]@{ Huge = $parts[0].Trim(); Sf = $parts[1].Trim() })
}
$dup = $map | Group-Object Huge | Where-Object { $_.Count -gt 1 }
if ($dup) { throw "映射表里 HugeIcons 名重复: $($dup.Name -join ', ')" }
$sfNames = @($map | ForEach-Object { $_.Sf } | Sort-Object -Unique)
Write-Host "映射表: $($map.Count) 个 HugeIcons -> $($sfNames.Count) 个 SF 符号"

$zip = [System.IO.Compression.ZipFile]::OpenRead($AarPath)
try {
    # ---- 原 index.sfc ----
    $indexLines = (Read-EntryText $zip 'assets/glasmio/sfcompose/index.sfc') -split "`n" |
        ForEach-Object { $_.TrimEnd("`r") } | Where-Object { $_ }
    if ($indexLines[0] -ne 'GSFC1') { throw "index.sfc 头不是 GSFC1，而是 $($indexLines[0])" }
    $index = @{}
    for ($i = 1; $i -lt $indexLines.Count; $i++) {
        $p = $indexLines[$i] -split "`t"
        if ($p.Count -ne 4) { throw "index.sfc 第 $($i + 1) 行格式不对: $($indexLines[$i])" }
        $index[$p[0]] = [pscustomobject]@{ Shard = [int]$p[1]; Offset = [long]$p[2]; Length = [long]$p[3] }
    }

    # ---- 原 names.sfc ----
    $nameLines = (Read-EntryText $zip 'assets/glasmio/sfcompose/names.sfc') -split "`n" |
        ForEach-Object { $_.TrimEnd("`r") } | Where-Object { $_ }
    $canonical = New-Object 'System.Collections.Generic.HashSet[string]'
    $aliasTo = @{}
    foreach ($line in $nameLines) {
        $p = $line -split "`t"
        if ($p.Count -eq 1) { [void]$canonical.Add($p[0]) }
        elseif ($p.Count -eq 2) { $aliasTo[$p[0]] = $p[1] }
        else { throw "names.sfc 行格式不对: $line" }
    }

    foreach ($n in $sfNames) {
        if (-not $canonical.Contains($n)) { throw "SF 名不是 names.sfc 的规范名: $n" }
        if (-not $index.ContainsKey("symbols/$n.json")) { throw "index.sfc 里没有 symbols/$n.json" }
    }

    # ---- 要保留的载荷 ----
    $payloads = New-Object System.Collections.Generic.List[string]
    foreach ($fixed in @('symbols/index.json', 'symbols/resource-selection.json.sfgz', 'symbols/fill-images/index.json')) {
        if (-not $index.ContainsKey($fixed)) { throw "index.sfc 里没有 $fixed" }
        $payloads.Add($fixed)
    }
    foreach ($n in $sfNames) { $payloads.Add("symbols/$n.json") }

    # ---- 拼新切片 ----
    $newShardId = 73
    $shardCache = @{}
    $outShard = New-Object System.IO.MemoryStream
    $outIndex = New-Object System.Collections.Generic.List[string]
    $outIndex.Add('GSFC1')
    foreach ($p in $payloads) {
        $meta = $index[$p]
        if ($meta.Shard -ge $newShardId) { throw "原 AAR 已有切片 $($meta.Shard)（≥ $newShardId），需另选新切片编号并同步 build.gradle.kts" }
        if (-not $shardCache.ContainsKey($meta.Shard)) {
            $shardCache[$meta.Shard] = Read-EntryBytes $zip "assets/glasmio/sfcompose/$($meta.Shard).sfc"
        }
        $src = $shardCache[$meta.Shard]
        if (($meta.Offset + $meta.Length) -gt $src.Length) { throw "index 偏移越界: $p" }
        $off = $outShard.Position
        $outShard.Write($src, [int]$meta.Offset, [int]$meta.Length)
        $outIndex.Add("$p`t$newShardId`t$off`t$($meta.Length)")
    }
    $shardBytes = $outShard.ToArray()

    $outNames = New-Object System.Collections.Generic.List[string]
    foreach ($n in $sfNames) { $outNames.Add($n) }
    $sfSet = New-Object 'System.Collections.Generic.HashSet[string]'
    foreach ($n in $sfNames) { [void]$sfSet.Add($n) }
    foreach ($alias in ($aliasTo.Keys | Sort-Object)) {
        if ($sfSet.Contains($aliasTo[$alias])) { $outNames.Add("$alias`t$($aliasTo[$alias])") }
    }
}
finally {
    $zip.Dispose()
}

# ---- 写盘 ----
if (-not (Test-Path $outFull)) { New-Item -ItemType Directory -Path $outFull -Force | Out-Null }
$outIndexPath = Join-Path $outFull 'index.sfc'
$outNamesPath = Join-Path $outFull 'names.sfc'
$outShardPath = Join-Path $outFull "$newShardId.sfc"
foreach ($f in @($outIndexPath, $outNamesPath, $outShardPath)) {
    if (-not $f.StartsWith($expectedRoot, [System.StringComparison]::OrdinalIgnoreCase)) { throw "落点越界: $f" }
}
Write-GzipText $outIndexPath (($outIndex -join "`n") + "`n")
Write-GzipText $outNamesPath (($outNames -join "`n") + "`n")
[System.IO.File]::WriteAllBytes($outShardPath, $shardBytes)

# ---- 写后复核 ----
$newIndex = @{}
$outIndexText = [System.Text.Encoding]::UTF8.GetString((Expand-GzipBytes ([System.IO.File]::ReadAllBytes($outIndexPath))))
foreach ($line in (($outIndexText -split "`n") | ForEach-Object { $_.TrimEnd("`r") } | Where-Object { $_ })) {
    if ($line -eq 'GSFC1') { continue }
    $p = $line -split "`t"
    $newIndex[$p[0]] = [pscustomobject]@{ Shard = [int]$p[1]; Offset = [long]$p[2]; Length = [long]$p[3] }
}
$outNamesText = [System.Text.Encoding]::UTF8.GetString((Expand-GzipBytes ([System.IO.File]::ReadAllBytes($outNamesPath))))
$outCanonical = @(($outNamesText -split "`n") | ForEach-Object { $_.TrimEnd("`r") } | Where-Object { $_ -and ($_ -notmatch "`t") })
foreach ($n in $sfNames) { if ($outCanonical -notcontains $n) { throw "新 names.sfc 缺规范名: $n" } }
$outShardCheck = [System.IO.File]::ReadAllBytes($outShardPath)
$ok = 0
foreach ($name in $newIndex.Keys) {
    $m = $newIndex[$name]
    $chunk = New-Object byte[] ([int]$m.Length)
    [Array]::Copy($outShardCheck, [int]$m.Offset, $chunk, 0, [int]$m.Length)
    if ($name -match '^symbols/([^/]+)\.json$' -and $name -ne 'symbols/index.json') {
        $json = [System.Text.Encoding]::UTF8.GetString((Expand-GzipBytes $chunk)) | ConvertFrom-Json
        if ($json.name -ne $Matches[1]) { throw "符号载荷名不符: $name -> $($json.name)" }
        $ok++
    }
}
if ($ok -ne $sfNames.Count) { throw "符号载荷校验数量不符: $ok / $($sfNames.Count)" }
$total = (Get-Item $outIndexPath).Length + (Get-Item $outNamesPath).Length + (Get-Item $outShardPath).Length
Write-Host "写出 $outFull"
Get-ChildItem $outFull | ForEach-Object { Write-Host ("  {0,10:N0} B  {1}" -f $_.Length, $_.Name) }
Write-Host ("合计 {0:N0} B；校验通过 {1} 个符号载荷" -f $total, $ok)
