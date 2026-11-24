<#
.SYNOPSIS
    启动 XXL-JOB 调度中心（3.4.1-SNAPSHOT，本地源码构建版）。

.DESCRIPTION
    端口和日志路径都已经在 xxl-job-admin 的源码里改好了，所以这个脚本本身
    **不需要再传任何启动参数** 就能跑起来：

      - server.port 默认已改为 8088（原值 8081 与 skill-user 冲突）
      - logback 默认写入相对路径 ./logs（原值 /data/applogs 在 Windows 下会落到
        盘根目录，无写权限会导致 logback 初始化失败、整个应用起不来）

    脚本做两件额外的事：
      1) 把 LOG_HOME 指到项目 logs 目录，让调度中心的日志和业务服务日志放在一起，
         便于排查（不是必须的，只是方便）；
      2) 检查 jar 和 JDK 是否存在，缺了直接给出构建命令。

.PARAMETER JavaHome
    JDK 17+ 的安装路径。默认取本机已验证可用的 D:\Computer_Science\JDK。
    注意本机默认的 JAVA_HOME 是 JDK 8，直接跑会 UnsupportedClassVersionError。

.PARAMETER Port
    想临时换端口时才传（例如 8088 被占用）。不传则用配置文件里的 8088。

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File scripts\start-xxl-job-admin.ps1

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File scripts\start-xxl-job-admin.ps1 -Port 8099
#>
param(
    [string]$JavaHome = 'D:\Computer_Science\JDK',
    [int]$Port = 0
)

$ErrorActionPreference = 'Stop'

$srcHome = 'D:\Computer_Science\xxl-job\xxl-job-master'
$jar = Join-Path $srcHome 'xxl-job-admin\target\xxl-job-admin-3.4.1-SNAPSHOT.jar'

if (-not (Test-Path $jar)) {
    Write-Host "找不到调度中心 jar：$jar" -ForegroundColor Red
    Write-Host "请先在 $srcHome 下执行（细节见 scripts\xxl-job-deploy.md 第 2 节）：" -ForegroundColor Yellow
    Write-Host '  mvn -o -B -Daether.enhancedLocalRepository.trackingFilename=_none_ -P !release -DskipTests install -pl xxl-job-core'
    Write-Host '  mvn -o -B -Daether.enhancedLocalRepository.trackingFilename=_none_ -P !release -DskipTests -N install'
    Write-Host '  mvn -o -B -Daether.enhancedLocalRepository.trackingFilename=_none_ -P !release -DskipTests package -pl xxl-job-admin'
    exit 1
}

$java = Join-Path $JavaHome 'bin\java.exe'
if (-not (Test-Path $java)) {
    Write-Host "找不到 java：$java（调度中心需要 JDK 17+，本机默认 JAVA_HOME 是 JDK 8）" -ForegroundColor Red
    exit 1
}

# 日志统一放项目 logs 下（可选，纯粹为了排查方便）
$repoRoot = Split-Path -Parent $PSScriptRoot
$env:LOG_HOME = Join-Path $repoRoot 'logs\xxl-job-admin'
New-Item -ItemType Directory -Path $env:LOG_HOME -Force | Out-Null

$effectivePort = if ($Port -gt 0) { $Port } else { 8088 }
Write-Host "启动调度中心：端口 $effectivePort，日志 $env:LOG_HOME" -ForegroundColor Green
Write-Host "访问地址：http://127.0.0.1:$effectivePort/xxl-job-admin/auth/login   账号 admin / 123456" -ForegroundColor Green

Set-Location (Split-Path $jar -Parent)
if ($Port -gt 0) {
    & $java -jar $jar "--server.port=$Port"
} else {
    & $java -jar $jar
}
