﻿# 覆盖率门禁：汇总各模块 JaCoCo 行覆盖率，低于阈值即失败。
# 依赖 typingGame/pom.xml 中 jacoco-maven-plugin 在 test 阶段生成的 target/site/jacoco/jacoco.csv。
# 阈值是渐进基线，只允许随测试补充上调；调整阈值需在评审中说明理由。
param(
    [double]$MinimumLine = 0.85
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$csvFiles = Get-ChildItem -Path $root -Recurse -Filter 'jacoco.csv' -ErrorAction SilentlyContinue |
    Where-Object { $_.FullName -match '[\\/]target[\\/]site[\\/]jacoco[\\/]jacoco\.csv$' }
if (-not $csvFiles) {
    Write-Error '未找到 JaCoCo 报告，请先执行 mvn test（report 绑定在 test 阶段）。'
    exit 1
}

$totalCovered = 0
$totalMissed = 0
$rows = @()
foreach ($file in $csvFiles) {
    $data = Import-Csv $file.FullName
    $covered = ($data | Measure-Object -Property LINE_COVERED -Sum).Sum
    $missed = ($data | Measure-Object -Property LINE_MISSED -Sum).Sum
    if ($null -eq $covered) { $covered = 0 }
    if ($null -eq $missed) { $missed = 0 }
    $totalCovered += $covered
    $totalMissed += $missed
    $rel = $file.FullName.Substring($root.Length).TrimStart('\', '/')
    $module = $rel.Split([char[]]@('\', '/'), [System.StringSplitOptions]::RemoveEmptyEntries)[0]
    $sum = $covered + $missed
    $pct = 0
    if ($sum -gt 0) { $pct = [math]::Round(100 * $covered / $sum, 1) }
    $rows += [pscustomobject]@{ Module = $module; Line = "$pct%"; Covered = $covered; Total = $sum }
}

$rows | Sort-Object Total -Descending | Format-Table -AutoSize
$total = $totalCovered + $totalMissed
$ratio = 0
if ($total -gt 0) { $ratio = $totalCovered / $total }
Write-Output ("JaCoCo 行覆盖率: {0:P1} ({1}/{2})，门禁阈值 {3:P0}" -f $ratio, $totalCovered, $total, $MinimumLine)
if ($ratio -lt $MinimumLine) {
    Write-Error ("覆盖率低于门禁：{0:P1} < {1:P0}。请补充测试，或在评审后调整阈值。" -f $ratio, $MinimumLine)
    exit 1
}
