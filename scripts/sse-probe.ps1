# SSE 联调脚本：连上 /service/consult/sse，把收到的事件原样写到 sse-events.log
#
# 运行前必须先 Add-Type -AssemblyName System.Net.Http ——
# Windows PowerShell 5.1 默认没有把 System.Net.Http 放进已加载程序集，
# 直接 New-Object System.Net.Http.HttpClient 会抛
# "找不到类型 [System.Net.Http.HttpClient]: 请确认加载了包含该类型的程序集"。
# 这个坑和业务代码无关，是探针脚本自身的问题，写在这里免得下次再踩。
#
# 用法（仓库根目录）：
#   powershell -NoProfile -File scripts/sse-probe.ps1 -UserId 3 -Seconds 25
# 另开一个窗口发消息，然后看 sse-events.log。
param(
    [long]$UserId = 3,
    [int]$Seconds = 25,
    # 直连服务时用身份头；走网关（8080）时改成
    #   http://127.0.0.1:8080/service/consult/sse?token=<JWT>
    # 因为浏览器的 EventSource 不能自定义请求头，只能把 token 放 query。
    [string]$Url = "http://127.0.0.1:18082/service/consult/sse"
)

$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Net.Http

$out = Join-Path (Get-Location) "sse-events.log"
if (Test-Path $out) { Remove-Item $out -Force }

$client = New-Object System.Net.Http.HttpClient
$client.Timeout = [System.Threading.Timeout]::InfiniteTimeSpan

$req = New-Object System.Net.Http.HttpRequestMessage([System.Net.Http.HttpMethod]::Get, $Url)
$req.Headers.Add("X-User-Id", "$UserId")
$req.Headers.Add("X-User-Name", "u$UserId")

"CONNECTING $Url as userId=$UserId" | Out-File -FilePath $out -Encoding utf8

$resp = $client.SendAsync($req, [System.Net.Http.HttpCompletionOption]::ResponseHeadersRead).Result
"STATUS $([int]$resp.StatusCode) ct=$($resp.Content.Headers.ContentType)" |
    Out-File -FilePath $out -Append -Encoding utf8

# ResponseHeadersRead 是关键：默认的 ResponseContentRead 会等整个响应体读完，
# 而 SSE 的响应体永远不结束 —— 用默认值会一直挂在那里，一个事件都拿不到。
$stream = $resp.Content.ReadAsStreamAsync().Result
$reader = New-Object System.IO.StreamReader($stream, [System.Text.Encoding]::UTF8)

$deadline = (Get-Date).AddSeconds($Seconds)
while ((Get-Date) -lt $deadline) {
    $line = $reader.ReadLine()
    if ($null -eq $line) { break }
    $line | Out-File -FilePath $out -Append -Encoding utf8
}

"CLOSING" | Out-File -FilePath $out -Append -Encoding utf8
$reader.Dispose()
$client.Dispose()
