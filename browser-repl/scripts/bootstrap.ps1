[CmdletBinding()]
param()
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$labRoot = Split-Path $root -Parent
& (Join-Path $labRoot 'scripts/bootstrap-java.ps1')
$version = '24.24.0'
$hash = '97cde0e6f2bfc44422cdb37ea507ca06f257b8bd70852ee532d44684e46561fc'
$nodeRoot = Join-Path $root ".local/node-v$version-win-x64"
if (-not (Test-Path (Join-Path $nodeRoot '.bootstrap-complete'))) {
    $downloads = Join-Path $root '.local/downloads'
    New-Item -ItemType Directory -Path $downloads -Force | Out-Null
    $archive = Join-Path $downloads "node-v$version-win-x64.zip"
    if (-not (Test-Path -LiteralPath $archive)) {
        Invoke-WebRequest "https://nodejs.org/dist/v$version/node-v$version-win-x64.zip" -OutFile $archive
    }
    if ((Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash.ToLowerInvariant() -ne $hash) {
        throw 'Node.js SHA-256 mismatch.'
    }
    Expand-Archive -LiteralPath $archive -DestinationPath (Join-Path $root '.local') -Force
    $hash | Set-Content (Join-Path $nodeRoot '.bootstrap-complete')
}
$savedPath = $env:PATH
$savedCache = $env:npm_config_cache
try {
    $env:PATH = "$nodeRoot;$savedPath"
    $env:npm_config_cache = Join-Path $root '.local/npm-cache'
    Push-Location $root
    try {
        & (Join-Path $nodeRoot 'npm.cmd') ci --no-audit --no-fund
        if ($LASTEXITCODE -ne 0) { throw 'Browser REPL npm ci failed.' }
    } finally { Pop-Location }
} finally { $env:PATH = $savedPath; $env:npm_config_cache = $savedCache }
