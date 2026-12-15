$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$version = '24.24.0'
$expectedSha256 = '97cde0e6f2bfc44422cdb37ea507ca06f257b8bd70852ee532d44684e46561fc'
$archiveName = "node-v$version-win-x64.zip"
$nodeRoot = Join-Path $projectRoot ".local/node-v$version-win-x64"
$readyFile = Join-Path $nodeRoot '.bootstrap-complete'
if ((Test-Path -LiteralPath $readyFile) -and (Test-Path -LiteralPath (Join-Path $nodeRoot 'node.exe'))) {
    & (Join-Path $nodeRoot 'node.exe') --version
    exit $LASTEXITCODE
}
$downloads = Join-Path $projectRoot '.local/downloads'
New-Item -ItemType Directory -Path $downloads -Force | Out-Null
$archive = Join-Path $downloads $archiveName
if (-not (Test-Path -LiteralPath $archive)) {
    Invoke-WebRequest -Uri "https://nodejs.org/dist/v$version/$archiveName" -OutFile $archive
}
if ((Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash.ToLowerInvariant() -ne $expectedSha256) {
    throw 'Node.js archive SHA-256 mismatch; refusing to extract.'
}
Expand-Archive -LiteralPath $archive -DestinationPath (Join-Path $projectRoot '.local') -Force
& (Join-Path $nodeRoot 'node.exe') --version
if ($LASTEXITCODE -ne 0) { throw 'Local Node.js verification failed.' }
$expectedSha256 | Set-Content -LiteralPath $readyFile -Encoding utf8
Write-Host "Node.js is available at $nodeRoot; the system PATH is unchanged."
