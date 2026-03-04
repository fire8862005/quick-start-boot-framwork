@echo off
set ROOT_DIR=%~dp0
set INTERNAL_DIR=%ROOT_DIR%_internal
set SCRIPT_PATH=%INTERNAL_DIR%\rebuild_docker_clean.py

REM ============================================================
REM User entry (destructive): rebuild Docker runtime environment
REM Steps:
REM 1) Elevate to administrator if needed
REM 2) Run precheck first; abort on critical errors
REM 3) Ask for explicit confirmation before rebuild
REM 4) Rebuild will stop containers and reset docker-desktop WSL distros
REM 5) Restore backed up images and start compose projects
REM ============================================================

REM Check admin rights (more reliable than net session)
powershell -NoProfile -Command ^
  "$p=[Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent(); if($p.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)){exit 0}else{exit 1}"
if %errorlevel% == 0 (
    echo [+] Administrator privileges confirmed. Starting rebuild...
) else (
    echo [!] Administrator privileges required. Elevating...
    echo [!] A new elevated window should open. Approve the UAC prompt.
    powershell -NoProfile -Command ^
        "try { Start-Process -Verb RunAs -FilePath 'cmd.exe' -ArgumentList '/c cd /d ""%ROOT_DIR%"" && ""%~f0""' -ErrorAction Stop; exit 0 } catch { exit 1 }"
    if %errorlevel% neq 0 (
        echo.
        echo [ERROR] Elevation failed or was cancelled.
        pause
    )
    exit /b
)

cd /d "%ROOT_DIR%"

echo [+] Running safety precheck...
py -3 "%SCRIPT_PATH%" --precheck
if %errorlevel% neq 0 (
    python "%SCRIPT_PATH%" --precheck
)
if %errorlevel% neq 0 (
    echo.
    echo [ERROR] Precheck failed. Rebuild aborted.
    pause
    exit /b 1
)

echo.
choice /M "Proceed with destructive rebuild now"
if errorlevel 2 (
    echo.
    echo [INFO] Rebuild cancelled by user.
    pause
    exit /b 0
)

py -3 "%SCRIPT_PATH%" --yes
if %errorlevel% neq 0 (
    python "%SCRIPT_PATH%" --yes
)

if %errorlevel% neq 0 (
    echo.
    echo [ERROR] Rebuild failed! Check _internal\config.json, Python and Docker Desktop path.
) else (
    echo.
    echo [OK] Rebuild completed successfully!
)

pause
