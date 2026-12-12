# 冷启动 / 后台唤醒测量（R1 基线工具）
#
# 用法（在仓库根执行）：
#   powershell -NoProfile -File scripts\perf\measure-startup.ps1
#   powershell -NoProfile -File scripts\perf\measure-startup.ps1 -Package edu.jxslu.schedule.debug -Runs 5
#   powershell -NoProfile -File scripts\perf\measure-startup.ps1 -Alarms
#
# 只测 release 包才有意义：debug 无 R8、装了 StrictMode、包名不同。

param(
    [string]$Package = 'edu.jxslu.schedule',
    [string]$Activity = 'edu.jxslu.schedule.MainActivity',
    [int]$Runs = 10,
    [string]$Serial = '',
    [switch]$Alarms,
    [string]$Adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
)

$ErrorActionPreference = 'Stop'

function Invoke-Adb {
    param([string[]]$Arguments)
    if ($Serial) { & $Adb -s $Serial @Arguments } else { & $Adb @Arguments }
}

if (-not (Test-Path $Adb)) {
    throw "找不到 adb: $Adb （用 -Adb 指定，或设 ANDROID_HOME）"
}

$devices = (Invoke-Adb @('devices')) -split "`r?`n" | Where-Object { $_ -match '\sdevice$' }
if (-not $devices) { throw '没有在线设备。先 adb devices 确认。' }
if (-not $Serial -and @($devices).Count -gt 1) {
    throw ("有多台设备在线，用 -Serial 指定：" + ($devices -join ' | '))
}

# 包是否装了（装错包测出来是系统默认启动时间，会误判成"优化有效"）
$installed = (Invoke-Adb @('shell', 'pm', 'list', 'packages', $Package)) -join ''
if ($installed -notmatch [regex]::Escape($Package)) {
    throw "设备上没有 $Package ，先 adb install -r 装包"
}

Write-Host "包: $Package" -ForegroundColor Cyan
Write-Host "次数: $Runs （每次 -S 强制停进程，等于冷启动）" -ForegroundColor Cyan
Write-Host ''

$rows = @()
for ($i = 1; $i -le $Runs; $i++) {
    # -S: 先 force-stop 再启动；-W: 等首帧并打印 TotalTime / WaitTime
    $out = (Invoke-Adb @('shell', 'am', 'start', '-W', '-S', '-n', "$Package/$Activity")) -join "`n"
    $total = if ($out -match 'TotalTime:\s*(\d+)') { [int]$Matches[1] } else { $null }
    $wait = if ($out -match 'WaitTime:\s*(\d+)') { [int]$Matches[1] } else { $null }
    if ($null -eq $total) {
        Write-Warning "第 $i 次没解析到 TotalTime，原始输出：`n$out"
        continue
    }
    $rows += [pscustomobject]@{ Run = $i; TotalMs = $total; WaitMs = $wait }
    Write-Host ("  第 {0,2} 次: TotalTime {1,5} ms   WaitTime {2,5} ms" -f $i, $total, $wait)
    Start-Sleep -Milliseconds 800   # 让系统落定，避免下一次撞上 GC/后台收尾
}

if (-not $rows) { throw '一次都没测到，检查包名与 Activity 全限定名。' }

function Get-Stats {
    param([int[]]$Values)
    $sorted = @($Values | Sort-Object)
    $n = $sorted.Count
    $median = if ($n % 2 -eq 1) {
        $sorted[[int](($n - 1) / 2)]
    } else {
        [int](($sorted[$n / 2 - 1] + $sorted[$n / 2]) / 2)
    }
    [pscustomobject]@{
        Min    = $sorted[0]
        Median = $median
        P90    = $sorted[[Math]::Min($n - 1, [int][Math]::Ceiling($n * 0.9) - 1)]
        Max    = $sorted[$n - 1]
        Avg    = [int](($Values | Measure-Object -Average).Average)
    }
}

$totalStats = Get-Stats ($rows.TotalMs)
$waitStats = Get-Stats (@($rows.WaitMs | Where-Object { $null -ne $_ }))

Write-Host ''
Write-Host '================ 结果 ================' -ForegroundColor Green
Write-Host ("TotalTime (首帧绘制完成)  中位数 {0} ms   最小 {1}   最大 {2}   均值 {3}   P90 {4}" -f `
        $totalStats.Median, $totalStats.Min, $totalStats.Max, $totalStats.Avg, $totalStats.P90)
if ($waitStats) {
    Write-Host ("WaitTime (含启动调度)     中位数 {0} ms   最小 {1}   最大 {2}" -f `
            $waitStats.Median, $waitStats.Min, $waitStats.Max)
}

# 直接可粘贴进 docs/perf-plan-2026-12.md 第 11 节的一行
$stamp = Get-Date -Format 'yyyy-MM-dd HH:mm'
Write-Host ''
Write-Host ("基线行: 冷启动 TTID 中位数 = {0} ms  ({1}, release)" -f $totalStats.Median, $stamp) -ForegroundColor Yellow

if ($Alarms) {
    Write-Host ''
    Write-Host '================ 后台唤醒 ================' -ForegroundColor Green
    $alarm = (Invoke-Adb @('shell', 'dumpsys', 'alarm')) -join "`n"
    $ours = @(($alarm -split "`n") | Where-Object { $_ -match [regex]::Escape($Package) })
    Write-Host ("alarm 里本应用的条目: {0} 行" -f $ours.Count)
    $ours | Select-Object -First 25 | ForEach-Object { Write-Host "  $_" }

    $jobs = (Invoke-Adb @('shell', 'dumpsys', 'jobscheduler', $Package)) -join "`n"
    $pending = @(($jobs -split "`n") | Where-Object { $_ -match 'Registered|JOB #' })
    Write-Host ("JobScheduler 注册任务: {0} 行" -f $pending.Count)
    $pending | Select-Object -First 25 | ForEach-Object { Write-Host "  $_" }
}
