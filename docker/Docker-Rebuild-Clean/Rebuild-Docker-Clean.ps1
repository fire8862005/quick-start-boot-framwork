# Rebuild-Docker-Clean.ps1
# Fully resets Docker Desktop and restores custom images from backup.

param (
    [string]$ConfigFile = ".\config.json"
)

# --- Step 0: Fix execution policy if needed ---
if ((Get-ExecutionPolicy -Scope CurrentUser) -eq "Restricted") {
    Write-Host "Setting execution policy to RemoteSigned for current user..." -ForegroundColor Yellow
    Set-ExecutionPolicy RemoteSigned -Scope CurrentUser -Force
}
$ErrorActionPreference = "Stop"

# --- Step 1: Load configuration ---
if (-not (Test-Path $ConfigFile)) {
    Write-Error "Configuration file not found: $ConfigFile"
    exit 1
}

try {
    $config = Get-Content $ConfigFile -Raw | ConvertFrom-Json
} catch {
    Write-Error "Failed to parse config.json: $_"
    exit 1
}

# --- Step 2: Confirmation ---
if (-not $config.skip_confirmation) {
    Write-Host "`n⚠️  This will:" -ForegroundColor Yellow
    Write-Host "   • Stop all containers"
    Write-Host "   • Prune Docker data (if enabled)"
    Write-Host "   • Unregister WSL2 distros: docker-desktop, docker-desktop-data"
    Write-Host "   • Restart Docker Desktop"
    Write-Host "   • Restore your backed-up images"
    Write-Host "`nPress ENTER to continue or CTRL+C to cancel." -ForegroundColor Cyan
    Read-Host
}

# --- Step 3: Clean up existing Docker state ---
Write-Host "`n[1/4] Cleaning up Docker and WSL..." -ForegroundColor Cyan

# Stop all containers (ignore errors)
docker stop $(docker ps -aq 2>$null) 2>$null | Out-Null

# Prune if enabled
if ($config.prune_before_rebuild) {
    Write-Host "    → Pruning all Docker data..."
    docker system prune -a -f --volumes 2>$null | Out-Null
}

# Shutdown WSL
Write-Host "    → Shutting down WSL..."
wsl --shutdown 2>$null
Start-Sleep -Seconds 5

# Unregister only if distro exists
$distros = @("docker-desktop-data", "docker-desktop")
foreach ($distro in $distros) {
    $list = wsl -l 2>$null
    if ($list -match "\\b$([regex]::Escape($distro))\\b") {
        Write-Host "    → Unregistering WSL distro: $distro"
        wsl --unregister $distro 2>$null | Out-Null
    } else {
        Write-Host "    → WSL distro '$distro' not found. Skipping."
    }
}

# --- Step 4: Launch Docker Desktop ---
Write-Host "`n[2/4] Starting Docker Desktop..." -ForegroundColor Cyan

if (-not (Test-Path $config.docker_desktop_exe)) {
    Write-Error "Docker Desktop executable not found: $($config.docker_desktop_exe)"
    exit 1
}

Start-Process -FilePath $config.docker_desktop_exe
Write-Host "    → Waiting for Docker Desktop to initialize..."

# --- Step 5: Wait for Docker daemon to be ready ---
Write-Host "`n[3/4] Waiting for Docker daemon to become ready..." -ForegroundColor Cyan
$timeout = 90
$ready = $false
for ($i = 0; $i -lt $timeout; $i += 5) {
    $version = docker version --format '{{.Server.Version}}' 2>$null
    if ($LASTEXITCODE -eq 0 -and -not [string]::IsNullOrWhiteSpace($version)) {
        Write-Host "    → Docker daemon ready. Version: $version" -ForegroundColor Green
        $ready = $true
        break
    }
    Write-Host "    → Still initializing... ($i sec)" -ForegroundColor Yellow
    Start-Sleep -Seconds 5
}

if (-not $ready) {
    Write-Error "Docker Desktop did not become ready within $timeout seconds."
    exit 1
}

# --- Step 6: Restore images ---
Write-Host "`n[4/4] Restoring custom images from backup..." -ForegroundColor Cyan

foreach ($project in $config.projects) {
    $projDir = Join-Path $config.backup_dir $project.name
    if (-not (Test-Path $projDir)) {
        Write-Host "    → Backup dir missing: $($project.name). Will pull images during start." -ForegroundColor Yellow
        continue
    }

    $tarFiles = Get-ChildItem $projDir -Filter "*.tar" -File
    if ($tarFiles.Count -eq 0) {
        Write-Host "    → No .tar files for $($project.name). Will pull images during start." -ForegroundColor Yellow
    } else {
        foreach ($tar in $tarFiles) {
            Write-Host "    → Loading: $($tar.Name)"
            docker load -i $tar.FullName *>$null
            if ($LASTEXITCODE -ne 0) {
                Write-Warning "      Failed to load image from $($tar.Name)"
            } else {
                Write-Host "      OK" -ForegroundColor Green
            }
        }
    }
}

# --- Step 7: Start all projects ---
Write-Host "`nStarting all projects via docker-compose..." -ForegroundColor Cyan

foreach ($project in $config.projects) {
    if (-not (Test-Path $project.compose_file)) {
        Write-Warning "    → Compose file not found: $($project.compose_file). Skipping project '$($project.name)'."
        continue
    }

    # 判断是否需要拉取镜像（用于日志提示）
    $willPull = $true
    if ($project.PSObject.Properties.Name -contains 'images_to_backup') {
        $imgs = $project.images_to_backup
        if ($imgs -is [array] -and $imgs.Count -gt 0) {
            $willPull = $false
        }
    }

    if ($willPull) {
        Write-Host "    → Starting project: $($project.name) [will pull images if not present]" -ForegroundColor Cyan
    } else {
        Write-Host "    → Starting project: $($project.name) [using restored images]" -ForegroundColor Green
    }

    docker-compose -f $project.compose_file up -d *>$null
    if ($LASTEXITCODE -ne 0) {
        Write-Warning "      Failed to start project '$($project.name)'"
    } else {
        Write-Host "      OK" -ForegroundColor Green
    }
}

# --- Final note about data directories ---
Write-Host "`n💡 Reminder: Your data volumes are preserved in:" -ForegroundColor Blue
foreach ($project in $config.projects) {
    if ($project.PSObject.Properties.Name -contains 'data_storage_roots') {
        $roots = $project.data_storage_roots
        if ($roots -is [array]) {
            foreach ($root in $roots) {
                Write-Host "    - $root"
            }
        }
    }
}

Write-Host "`n🎉 Rebuild completed successfully! All services should now be running." -ForegroundColor Green