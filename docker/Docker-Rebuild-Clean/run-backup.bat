@echo off
set SCRIPT_DIR=%~dp0
set SCRIPT_NAME=Backup-CustomImages.ps1

echo [+] Starting Docker image backup...

REM 确保在脚本所在目录执行（避免路径问题）
cd /d "%SCRIPT_DIR%"

REM 使用 pwsh 执行，并传递 -NoProfile 提升速度、-ExecutionPolicy Bypass 避免策略干扰
pwsh -NoProfile -ExecutionPolicy Bypass -File "%SCRIPT_NAME%"

if %errorlevel% neq 0 (
    echo.
    echo [ERROR] Backup failed! Check config.json and ensure Docker Desktop is running.
) else (
    echo.
    echo [OK] Backup completed successfully!
)

pause