@echo off
setlocal
cd /d "%~dp0"

REM Install the current MQTT reactor so standalone samples can resolve internal artifacts.
call mvn -f ..\pom.xml -DskipTests install
if errorlevel 1 exit /b %errorlevel%

REM Start v3 and v5 samples. The broker must already be running.

start "mqtt-v3" cmd /k "cd /d %~dp0v3 && mvn spring-boot:run"
start "mqtt-v5" cmd /k "cd /d %~dp0v5 && mvn spring-boot:run"
