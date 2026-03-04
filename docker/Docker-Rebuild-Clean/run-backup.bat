@echo off
set ROOT_DIR=%~dp0
set INTERNAL_DIR=%ROOT_DIR%_internal
set SCRIPT_PATH=%INTERNAL_DIR%\backup_custom_images.py

REM ============================================================
REM User entry (safe): backup Docker images
REM Steps:
REM 1) Read projects[*].images_to_backup from _internal\config.json
REM 2) Export local images to .tar files in backup_dir
REM 3) Copy compose files into backup directory
REM Note: this script is non-destructive (no reset/delete operations)
REM ============================================================

echo [+] Starting Docker image backup...
cd /d "%ROOT_DIR%"

py -3 "%SCRIPT_PATH%"
if %errorlevel% neq 0 (
    python "%SCRIPT_PATH%"
)

if %errorlevel% neq 0 (
    echo.
    echo [ERROR] Backup failed! Check _internal\config.json, Python and Docker Desktop status.
) else (
    echo.
    echo [OK] Backup completed successfully!
)

pause
