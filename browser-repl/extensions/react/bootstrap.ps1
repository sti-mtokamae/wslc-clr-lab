[CmdletBinding()]
param()
$ErrorActionPreference = 'Stop'
$shared = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
& (Join-Path $shared 'scripts/bootstrap.ps1')
$nodeRoot = Join-Path $shared '.local/node-v24.24.0-win-x64'
$savedPath = $env:PATH
$savedCache = $env:npm_config_cache
try {
    $env:PATH = "$nodeRoot;$savedPath"
    $env:npm_config_cache = Join-Path $shared '.local/npm-cache'
    Push-Location $PSScriptRoot
    try {
        & (Join-Path $nodeRoot 'npm.cmd') ci --no-audit --no-fund
        if ($LASTEXITCODE -ne 0) { throw 'React option npm ci failed.' }
    } finally { Pop-Location }
} finally { $env:PATH = $savedPath; $env:npm_config_cache = $savedCache }
