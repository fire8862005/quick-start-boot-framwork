$ErrorActionPreference = 'Stop'

$repositoryRoot = git rev-parse --show-toplevel
if ($LASTEXITCODE -ne 0 -or [string]::IsNullOrWhiteSpace($repositoryRoot)) {
    $message = -join [char[]]@(0x5F53, 0x524D, 0x76EE, 0x5F55, 0x4E0D, 0x5728, 0x20, 0x47, 0x69, 0x74, 0x20, 0x4ED3, 0x5E93, 0x4E2D, 0x3002)
    throw $message
}

$hookPath = Join-Path $repositoryRoot '.githooks/pre-commit'
if (-not (Test-Path -LiteralPath $hookPath -PathType Leaf)) {
    $message = (-join [char[]]@(0x672A, 0x627E, 0x5230, 0x20, 0x47, 0x69, 0x74, 0x20, 0x68, 0x6F, 0x6F, 0x6B, 0xFF1A)) + $hookPath
    throw $message
}

git -C $repositoryRoot config core.hooksPath .githooks
if ($LASTEXITCODE -ne 0) {
    $message = (-join [char[]]@(0x914D, 0x7F6E, 0x20)) + 'core.hooksPath' + (-join [char[]]@(0x20, 0x5931, 0x8D25, 0x3002))
    throw $message
}

$configuredPath = git -C $repositoryRoot config --local --get core.hooksPath
if ($configuredPath -ne '.githooks') {
    $message = 'core.hooksPath' + (-join [char[]]@(0x20, 0x914D, 0x7F6E, 0x4E0D, 0x6B63, 0x786E, 0xFF1A)) + $configuredPath
    throw $message
}

$message = 'Git hooks ' + (-join [char[]]@(0x5DF2, 0x542F, 0x7528, 0xFF1A)) + 'core.hooksPath=.githooks'
Write-Host $message
