# typing-game 冒烟脚本（P4-3）
# 用途：compose 起栈后确认 8 个服务健康（网关 + 7 个核心微服务）+ 关键业务链路可用
#       实验能力 lab-svc 默认不启动，需先 `docker compose --profile lab up -d lab-svc` 并加 -IncludeLab
# 用法：
#   pwsh ./deploy/smoke.ps1                # 默认 127.0.0.1
#   pwsh ./deploy/smoke.ps1 -BaseUrl http://127.0.0.1:8080 -TimeoutSeconds 300
#   pwsh ./deploy/smoke.ps1 -IncludeLab    # 同时检查实验服务 lab-svc
#   pwsh ./deploy/smoke.ps1 -Username test -Password test123 -NewPassword 'Test@12345'
#       种子账号被标记「首次登录强制改密」时，脚本先走真实改密链路再登录验证业务接口；
#       重复运行会用 NewPassword 登录，避免第二次执行失败
param(
    [string]$BaseUrl = "http://127.0.0.1:8080",
    [int]$TimeoutSeconds = 240,
    [switch]$IncludeLab,
    [string]$Username = "test",
    [string]$Password = "test123",
    [string]$NewPassword = "Test@12345"
)

$ErrorActionPreference = 'Continue'
$script:failures = 0

function Check([string]$name, [string]$url, [string]$expectedPattern = '', [hashtable]$headers = $null) {
    try {
        $args = @{ Uri = $url; UseBasicParsing = $true; TimeoutSec = 10 }
        if ($headers) { $args.Headers = $headers }
        $resp = Invoke-WebRequest @args
        $body = $resp.Content
        if ($expectedPattern -and $body -notmatch $expectedPattern) {
            Write-Host ("[FAIL] {0} -> {1} (body: {2})" -f $name, $resp.StatusCode, $body.Substring(0, [Math]::Min(160, $body.Length))) -ForegroundColor Red
            $script:failures++
        } else {
            Write-Host ("[ OK ] {0} -> {1}" -f $name, $resp.StatusCode) -ForegroundColor Green
        }
    } catch {
        Write-Host ("[FAIL] {0} -> {1}" -f $name, $_.Exception.Message) -ForegroundColor Red
        $script:failures++
    }
}

function CheckPost([string]$name, [string]$url, [string]$body, [string]$expectedPattern = '') {
    try {
        $resp = Invoke-WebRequest -Uri $url -Method Post -ContentType 'application/json' -Body $body -UseBasicParsing -TimeoutSec 10
        $content = $resp.Content
        if ($expectedPattern -and $content -notmatch $expectedPattern) {
            Write-Host ("[FAIL] {0} -> {1} (body: {2})" -f $name, $resp.StatusCode, $content.Substring(0, [Math]::Min(160, $content.Length))) -ForegroundColor Red
            $script:failures++
        } else {
            Write-Host ("[ OK ] {0} -> {1}" -f $name, $resp.StatusCode) -ForegroundColor Green
        }
    } catch {
        Write-Host ("[FAIL] {0} -> {1}" -f $name, $_.Exception.Message) -ForegroundColor Red
        $script:failures++
    }
}

# 登录并返回完整响应；失败返回 $null，由调用方决定是否回退尝试新口令
function Invoke-Login([string]$user, [string]$pass) {
    try {
        return Invoke-RestMethod -Uri "$BaseUrl/api/v1/auth/login" -Method Post -ContentType 'application/json' `
            -Body (@{ username = $user; password = $pass } | ConvertTo-Json) -TimeoutSec 10
    } catch {
        return $null
    }
}

function Wait-Service([string]$name, [string]$url, [int]$timeout) {
    $deadline = (Get-Date).AddSeconds($timeout)
    while ((Get-Date) -lt $deadline) {
        try {
            $r = Invoke-WebRequest -Uri $url -UseBasicParsing -TimeoutSec 5
            if ($r.StatusCode -eq 200) {
                Write-Host ("[ OK ] {0} 已就绪" -f $name) -ForegroundColor Green
                return $true
            }
        } catch { }
        Start-Sleep -Seconds 5
    }
    Write-Host ("[FAIL] {0} 在 {1}s 内未就绪：{2}" -f $name, $timeout, $url) -ForegroundColor Red
    $script:failures++
    return $false
}

$services = @(
    @{ Name = 'api-gateway';  Url = "$BaseUrl/actuator/health" },
    @{ Name = 'user-svc';     Url = 'http://127.0.0.1:8081/user-svc/actuator/health' },
    @{ Name = 'auth-svc';     Url = 'http://127.0.0.1:8088/auth-svc/actuator/health' },
    @{ Name = 'game-core-svc';Url = 'http://127.0.0.1:8082/game-core-svc/actuator/health' },
    @{ Name = 'ai-svc';       Url = 'http://127.0.0.1:8083/ai-svc/actuator/health' },
    @{ Name = 'chat-svc';     Url = 'http://127.0.0.1:8084/chat-svc/actuator/health' },
    @{ Name = 'admin-svc';    Url = 'http://127.0.0.1:8085/admin-svc/actuator/health' },
    @{ Name = 'dict-svc';     Url = 'http://127.0.0.1:8087/dict-svc/actuator/health' }
)
# 实验能力不随默认栈启动，只有显式启用 profile lab 后才纳入健康检查
if ($IncludeLab) {
    $services += @{ Name = 'lab-svc'; Url = 'http://127.0.0.1:8086/lab-svc/actuator/health' }
}

Write-Host "== 1/3 等待服务健康 ==" -ForegroundColor Cyan
foreach ($svc in $services) {
    [void](Wait-Service -name $svc.Name -url $svc.Url -timeout $TimeoutSeconds)
}

Write-Host "`n== 2/3 业务链路（经网关）==" -ForegroundColor Cyan
$login = Invoke-Login $Username $Password
if (-not $login) {
    # 重复运行时种子口令已被改为 NewPassword，回退尝试新口令，保证冒烟可重复执行
    $login = Invoke-Login $Username $NewPassword
    if ($login) { $Password = $NewPassword }
}
if ($login) {
    Write-Host ("[ OK ] 登录 {0} -> 200" -f $Username) -ForegroundColor Green
} else {
    Write-Host ("[FAIL] 登录 {0} 失败（旧口令与新口令均不可用）" -f $Username) -ForegroundColor Red
    $script:failures++
}

# V3 迁移把种子账号标记为「首次登录必须改密」：此时业务接口 403 是预期安全拦截，
# 冒烟必须先走真实改密链路，再用无标记的新令牌验证业务接口，否则测不到主链路。
if ($login -and $login.data.mustChangePassword) {
    try {
        $changeBody = @{ oldPassword = $Password; newPassword = $NewPassword; confirmPassword = $NewPassword } | ConvertTo-Json
        $changeResp = Invoke-WebRequest -Uri "$BaseUrl/api/v1/auth/change-password" -Method Post -ContentType 'application/json' `
            -Body $changeBody -Headers @{ Authorization = "Bearer $($login.data.accessToken)" } -UseBasicParsing -TimeoutSec 10
        Write-Host ("[ OK ] 强制改密 /api/v1/auth/change-password -> {0}" -f $changeResp.StatusCode) -ForegroundColor Green
        $login = Invoke-Login $Username $NewPassword
        if ($login) { $Password = $NewPassword } else {
            Write-Host "[FAIL] 改密后重新登录失败" -ForegroundColor Red
            $script:failures++
        }
    } catch {
        Write-Host ("[FAIL] 强制改密 /api/v1/auth/change-password -> {0}" -f $_.Exception.Message) -ForegroundColor Red
        $script:failures++
    }
}

$token = ''
if ($login -and $login.data.mustChangePassword -eq $false) { $token = $login.data.accessToken }

if ($token) {
    $headers = @{ Authorization = "Bearer $token" }
    Check '当前用户配置 /api/v1/user/config' "$BaseUrl/api/v1/user/config" '"userId"' $headers
    Check '训练目标 /api/v1/user/training-goals/current' "$BaseUrl/api/v1/user/training-goals/current" '' $headers
    Check '排行榜 /api/v1/leaderboard'  "$BaseUrl/api/v1/leaderboard?gameMode=endless&limit=5"
    Check '词库列表 /api/v1/dictionary' "$BaseUrl/api/v1/dictionaries/system" '' $headers
    Check '游戏规则 /api/v1/game/config/char-types' "$BaseUrl/api/v1/game/config/char-types" '' $headers

    # 内部接口必须对网关不可见（安全断言）
    try {
        $internal = Invoke-WebRequest -Uri "$BaseUrl/api/v1/internal/users/1" -UseBasicParsing -TimeoutSec 5 -Headers $headers
        Write-Host ("[FAIL] 内部接口经网关返回 {0}，应被网关拦截为 404" -f $internal.StatusCode) -ForegroundColor Red
        $script:failures++
    } catch {
        $code = 0
        if ($_.Exception.Response) { $code = [int]$_.Exception.Response.StatusCode }
        if ($code -eq 404) {
            Write-Host "[ OK ] 内部接口经网关 404（符合预期）" -ForegroundColor Green
        } else {
            Write-Host ("[WARN] 内部接口经网关返回 {0}，期望 404" -f $code) -ForegroundColor Yellow
        }
    }
} else {
    Write-Host "[WARN] 未取得 token，跳过需登录的接口" -ForegroundColor Yellow
}

Write-Host "`n== 3/3 结果 ==" -ForegroundColor Cyan
if ($script:failures -eq 0) {
    $serviceCount = if ($IncludeLab) { '9 个服务' } else { '8 个服务' }
    Write-Host ("冒烟通过：{0}健康 + 核心链路可用" -f $serviceCount) -ForegroundColor Green
    exit 0
} else {
    Write-Host ("冒烟失败：{0} 项" -f $script:failures) -ForegroundColor Red
    exit 1
}
