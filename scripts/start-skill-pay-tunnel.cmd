@echo off
REM =====================================================================
REM Start skill-pay with the PUBLIC TUNNEL notify_url, so Alipay can
REM actually call us back asynchronously.
REM
REM Why: skill-pay's notify_url defaults to http://127.0.0.1:8080/...,
REM which only this machine can reach. Alipay's servers can never call it,
REM so you would have to rely on the front-end "query pay result" fallback.
REM With the tunnel: Alipay -> frp-few.com:27486 -> gateway 8080 -> skill-pay
REM
REM NOTE: comments here are ASCII on purpose. cmd.exe parses .cmd files in
REM the system ANSI codepage (GBK on zh-CN Windows), so UTF-8 Chinese in a
REM REM line gets mis-decoded and executed as a command -- that is exactly
REM what bit us the first time (it also broke the following "set" lines,
REM so JAVA_HOME stayed at JDK 8 and the jar failed with class version 61).
REM
REM Usage: double-click, or: .\scripts\start-skill-pay-tunnel.cmd
REM Stop : Ctrl+C, or kill the java process listening on 8085.
REM
REM Requirement: stop the skill-pay instance in IDEA first, otherwise
REM port 8085 is already taken and this script cannot bind.
REM =====================================================================

setlocal

REM Absolute path: do NOT rely on inherited JAVA_HOME (it points at JDK 8 here).
set "JAVA_EXE=D:\Computer_Science\JDK\bin\java.exe"

REM Public tunnel address of the gateway. Change this if the tunnel moves.
set "SKILL_NOTIFY_URL=http://frp-few.com:27486/pay/alipay/notify"

REM Where the buyer's browser lands after paying. The browser runs on this
REM machine, so the local front-end address is correct here.
set "SKILL_RETURN_URL=http://127.0.0.1:5273/pay-result"

cd /d "%~dp0.."

echo [start] java           = %JAVA_EXE%
echo [start] SKILL_NOTIFY_URL = %SKILL_NOTIFY_URL%
echo [start] SKILL_RETURN_URL = %SKILL_RETURN_URL%
echo [start] cwd            = %CD%
echo [start] launching skill-pay ...

REM --spring.rabbitmq.listener.simple.auto-startup=false
REM   With no local RabbitMQ the consumer retries forever and floods the log.
REM   Disabling it does NOT break payments: when MQ publish fails, skill-pay
REM   degrades to a synchronous call to /internal/order/pay-result.
"%JAVA_EXE%" -Dfile.encoding=UTF-8 -Dsun.stdout.encoding=UTF-8 -Dsun.stderr.encoding=UTF-8 -jar "skill-pay\target\skill-pay-1.0-SNAPSHOT.jar" --spring.rabbitmq.listener.simple.auto-startup=false

echo [exit] java exited with code %ERRORLEVEL%
endlocal
