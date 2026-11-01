# SSE 端到端探针：自己登录拿 token → 用 ?token= 连网关上的 SSE → 记录 35 秒内收到的全部事件。
#
# 为什么写成自包含的：之前想先把 token 写文件、再另起脚本读，
# 结果写文件那一步失败了（生成了空文件），后面几次测试全都在"没带 token"的状态下跑，
# 白白把 401 当成了服务端问题。自包含脚本没有这种跨步骤的状态依赖。
#
# 用法（先用一个你确定能登录的账号）：
#   powershell -NoProfile -ExecutionPolicy Bypass -File scripts/sse-e2e.ps1 -Username yrf -Password 你的密码
#
# 注意：Windows PowerShell 5.1 读 UTF-8 脚本必须带 BOM，否则中文注释会被按 ANSI 解析，
# 报 "Missing expression after ','"。这个文件已存成带 BOM 的 UTF-8，别用无 BOM 的方式重存。
param(
    [string]$Gateway = "http://127.0.0.1:18080",
    [Parameter(Mandatory = $true)][string]$Username,
    [Parameter(Mandatory = $true)][string]$Password,
    [int]$Seconds = 35
)

$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Net.Http

$out = Join-Path (Get-Location) "sse-e2e.log"
if (Test-Path $out) { Remove-Item $out -Force }
function Log($msg) { $msg | Out-File -FilePath $out -Append -Encoding utf8 }

# --- 1. 登录拿 token（登录接口在网关白名单里，不需要 token） ---
$body = "{""username"":""$Username"",""password"":""$Password""}"
$loginResp = Invoke-WebRequest -Method POST -Uri "$Gateway/user/login" `
    -ContentType "application/json; charset=utf-8" `
    -Body ([System.Text.Encoding]::UTF8.GetBytes($body)) -UseBasicParsing -TimeoutSec 20
$loginJson = [System.Text.Encoding]::UTF8.GetString($loginResp.RawContentStream.ToArray()) | ConvertFrom-Json
if ($loginJson.code -ne 200) {
    Log "LOGIN FAILED: $($loginJson.code) $($loginJson.msg)"
    exit 1
}
$token = $loginJson.data.token
Log "LOGIN OK userId=$($loginJson.data.userId) tokenLen=$($token.Length)"

# --- 2. 同一个 token，先用 Header 打一个普通接口，确认 token 本身有效 ---
$hdrResp = Invoke-WebRequest -Uri "$Gateway/service/consult/unread/total" `
    -Headers @{ Authorization = "Bearer $token" } -UseBasicParsing -TimeoutSec 20
Log "HEADER 认证: HTTP$([int]$hdrResp.StatusCode) $([System.Text.Encoding]::UTF8.GetString($hdrResp.RawContentStream.ToArray()))"

# --- 3. 用 ?token= 连 SSE（浏览器 EventSource 就是这么传的） ---
$url = "$Gateway/service/consult/sse?token=$token"
Log "SSE URL 长度=$($url.Length)"

$client = New-Object System.Net.Http.HttpClient
$client.Timeout = [System.Threading.Timeout]::InfiniteTimeSpan
$req = New-Object System.Net.Http.HttpRequestMessage([System.Net.Http.HttpMethod]::Get, $url)
$resp = $client.SendAsync($req, [System.Net.Http.HttpCompletionOption]::ResponseHeadersRead).Result
Log "SSE STATUS $([int]$resp.StatusCode) contentType=$($resp.Content.Headers.ContentType)"

if ([int]$resp.StatusCode -ne 200) {
    $txt = $resp.Content.ReadAsStringAsync().Result
    Log "SSE BODY: $txt"
    $client.Dispose()
    exit 1
}

$stream = $resp.Content.ReadAsStreamAsync().Result
$reader = New-Object System.IO.StreamReader($stream, [System.Text.Encoding]::UTF8)
$deadline = (Get-Date).AddSeconds($Seconds)
while ((Get-Date) -lt $deadline) {
    $line = $reader.ReadLine()
    if ($null -eq $line) { break }
    Log $line
}
Log "CLOSING"
$reader.Dispose()
$client.Dispose()
