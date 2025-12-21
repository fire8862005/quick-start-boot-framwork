@echo off
set SCRIPT_DIR=%~dp0
set SCRIPT_NAME=Rebuild-Docker-Clean.ps1

REM 检查是否以管理员身份运行
net session >nul 2>&1
if %errorlevel% == 0 (
    echo [+] Administrator privileges confirmed. Starting rebuild...
) else (
    echo [!] Administrator privileges required. Elevating...
    powershell -Command ^
        "Start-Process -Verb RunAs -FilePath 'pwsh' -ArgumentList @( '-NoProfile', '-ExecutionPolicy', 'Bypass', '-WorkingDirectory', '%SCRIPT_DIR%', '-File', '%SCRIPT_DIR%%SCRIPT_NAME%' )"
    exit /b
)

REM 以管理员身份继续执行（确保工作目录正确）
cd /d "%SCRIPT_DIR%"

REM 使用更安全的执行策略和配置
pwsh -NoProfile -ExecutionPolicy Bypass -File "%SCRIPT_NAME%"

if %errorlevel% neq 0 (
    echo.
    echo [ERROR] Rebuild failed! Check config.json and Docker Desktop path.
) else (
    echo.
    echo [OK] Rebuild completed successfully!
)

pause