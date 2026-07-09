@echo off
setlocal
cd /d "%~dp0"

REM 这个脚本只负责同时拉起 v3 / v5 两个 sample，本身不会启动 broker。
REM 如果你还没有本机 broker，请先按 README 里的 docker run 命令准备 mosquitto。

start "mqtt-v3" cmd /k "cd /d %~dp0v3 && mvn spring-boot:run"
start "mqtt-v5" cmd /k "cd /d %~dp0v5 && mvn spring-boot:run"
