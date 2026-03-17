@echo off
setlocal
cd /d "%~dp0"

REM 这个脚本只负责同时拉起 4 个 sample，本身不会启动 broker。
REM 如果你还没有本机 broker，请先按 README 里的 docker run 命令准备 mosquitto。

start "mqtt-pv3" cmd /k "cd /d %~dp0pv3 && mvn spring-boot:run"
start "mqtt-pv5" cmd /k "cd /d %~dp0pv5 && mvn spring-boot:run"
start "mqtt-siv3" cmd /k "cd /d %~dp0siv3 && mvn spring-boot:run"
start "mqtt-siv5" cmd /k "cd /d %~dp0siv5 && mvn spring-boot:run"
