<#
.SYNOPSIS
    AircraftWar 云排行榜 HTTP 接口冒烟测试（无需手机）。

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\http_smoke.ps1
    powershell -ExecutionPolicy Bypass -File tools\http_smoke.ps1 -Base http://127.0.0.1:8081

.NOTES
    退出码 0 = 全部通过；1 = 有失败。会向服务端真实写入一条测试成绩。
#>
param(
    [string]$Base = "http://127.0.0.1:8080"
)

$ErrorActionPreference = "Stop"
$script:passed = 0
$script:failed = @()

function Check($label, $actual, $expected) {
    $ok = "$actual" -eq "$expected"
    if ($ok) { $script:passed++ } else { $script:failed += "$label：期望 $expected，实际 $actual" }
    $tag = if ($ok) { "PASS" } else { "FAIL" }
    Write-Host ("  {0} {1,-46} 实际={2}" -f $tag, $label, $actual)
}

function Call($method, $path, $json) {
    $uri = "$Base$path"
    $params = @{ Uri = $uri; Method = $method; UseBasicParsing = $true }
    if ($null -ne $json) {
        $params.Body = [Text.Encoding]::UTF8.GetBytes($json)
        $params.ContentType = "application/json; charset=utf-8"
    }
    $resp = Invoke-WebRequest @params
    return $resp.Content
}

Write-Host "目标服务端：$Base"
Write-Host "[1/5] GET /api/ranks 可访问"
try {
    $json = Call "GET" "/api/ranks" $null
    Check "GET 返回合法 JSON 数组" ($json.TrimStart().StartsWith("[")) "True"
} catch {
    Write-Host "  FAIL 连不上服务端：$($_.Exception.Message)"
    Write-Host "  提示：先在 server\ 下执行 run-server.bat（8080 被占就用 run-server.bat 8888 8081）"
    exit 1
}

Write-Host "[2/5] POST /api/ranks 上传一条中文成绩"
$body = '{"name":"冒烟测试","score":777,"difficulty":"HARD"}'
Check "POST 返回 code=0" ((Call "POST" "/api/ranks" $body) -replace '\s','') '{"code":0}'

Write-Host "[3/5] GET 榜单包含刚上传的记录且分数正确"
$rows = (Call "GET" "/api/ranks" $null) | ConvertFrom-Json
$mine = $rows | Where-Object { $_.name -eq "冒烟测试" -and $_.score -eq 777 }
Check "榜单里有冒烟测试 777 分" ($null -ne $mine) "True"
Check "难度字段保持 HARD" ($mine.difficulty) "HARD"

Write-Host "[4/5] 榜单按分数降序"
$scores = @($rows | ForEach-Object { [int]$_.score })
$sorted = @($scores | Sort-Object -Descending)
Check "降序排列" (($scores -join ",") -eq ($sorted -join ",")) "True"

Write-Host "[5/5] 非法请求被拒绝"
$status = 0
try { Call "POST" "/api/ranks" '{"name":"x","score":-5}' } catch { $status = [int]$_.Exception.Response.StatusCode }
Check "负数分数返回 400" $status 400
$status = 0
try { Call "PUT" "/api/ranks" $null } catch { $status = [int]$_.Exception.Response.StatusCode }
Check "PUT 方法返回 405" $status 405

Write-Host ""
Write-Host ("{0} 项通过，{1} 项失败" -f $script:passed, $script:failed.Count)
foreach ($f in $script:failed) { Write-Host "  - $f" }
if ($script:failed.Count -gt 0) { exit 1 }
exit 0
