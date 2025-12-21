# Backup-CustomImages.ps1
# Backs up specified Docker IMAGES (not containers) as .tar files.
# Designed for offline restore without re-pulling from network.

param (
    [string]$ConfigFile = ".\config.json"
)

if ((Get-ExecutionPolicy -Scope CurrentUser) -eq "Restricted") {
    Set-ExecutionPolicy RemoteSigned -Scope CurrentUser -Force
}
$ErrorActionPreference = "Stop"

# --- Load config ---
if (-not (Test-Path $ConfigFile)) { Write-Error "Config not found: $ConfigFile"; exit 1 }
$config = Get-Content $ConfigFile -Raw | ConvertFrom-Json

# --- Wait for Docker daemon ---
Write-Host "Waiting for Docker daemon..." -ForegroundColor Cyan
$timeout = 60
for ($i = 0; $i -lt $timeout; $i += 5) {
    if (docker version --format '{{.Server.Version}}' 2>$null) {
        Write-Host "Docker ready." -ForegroundColor Green
        break
    }
    Start-Sleep 5
}
if ($i -ge $timeout) { Write-Error "Docker not ready."; exit 1 }

# --- Backup each project's images ---
foreach ($project in $config.projects) {
    Write-Host "`n[Project] $($project.name)" -ForegroundColor Magenta

    $projDir = Join-Path $config.backup_dir $project.name
    New-Item -ItemType Directory -Path $projDir -Force | Out-Null

    # --- Handle image backup (optional) ---
    $hasImagesToBackup = $false
    if ($project.PSObject.Properties.Name -contains 'images_to_backup') {
        $imagesList = $project.images_to_backup
        if ($imagesList -is [array] -and $imagesList.Count -gt 0) {
            $hasImagesToBackup = $true
            foreach ($img in $imagesList) {
                if ([string]::IsNullOrWhiteSpace($img)) { continue }

                # Check if image exists locally
                $found = docker images --format "{{.Repository}}:{{.Tag}}" | Where-Object { $_ -eq $img }
                if (-not $found) {
                    Write-Warning "  → Image not found locally: $img"
                    continue
                }

                # Safe filename
                $safeName = $img -replace '[\\/:*?"<>|]', '_'
                $tarPath = Join-Path $projDir "$safeName.tar"

                Write-Host "  → Saving image: $img"
                docker save $img -o $tarPath *>$null
                if ($LASTEXITCODE -ne 0) {
                    Write-Error "  → Failed to save image: $img"
                    continue
                }
                Write-Host "    OK: $tarPath" -ForegroundColor Green
            }
        }
    }

    if (-not $hasImagesToBackup) {
        Write-Host "  → No images to backup. Will pull from registry during rebuild." -ForegroundColor Yellow
    }

    # --- Always back up compose file ---
    if (Test-Path $project.compose_file) {
        Copy-Item $project.compose_file -Destination $projDir -Force
        Write-Host "  → Compose file backed up." -ForegroundColor Cyan
    } else {
        Write-Warning "  → Compose file not found: $($project.compose_file)"
    }

    # --- Print data storage roots (if configured) ---
    if ($project.PSObject.Properties.Name -contains 'data_storage_roots') {
        $roots = $project.data_storage_roots
        if ($roots -is [array] -and $roots.Count -gt 0) {
            Write-Host "  → Data directories (preserved externally):" -ForegroundColor Blue
            foreach ($root in $roots) {
                Write-Host "      $root"
            }
        }
    }
}

Write-Host "`n✅ Image backup completed! Location: $($config.backup_dir)" -ForegroundColor Green