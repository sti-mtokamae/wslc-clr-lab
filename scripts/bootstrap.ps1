[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$labRoot = Split-Path $PSScriptRoot -Parent
$sdkRoot = Join-Path $labRoot '.dotnet'
$sdkExe = Join-Path $sdkRoot 'dotnet.exe'
$sdkVersion = (Get-Content (Join-Path $labRoot 'global.json') -Raw | ConvertFrom-Json).sdk.version
if (Test-Path (Join-Path $sdkRoot "sdk/$sdkVersion")) {
    & $sdkExe --version
    exit $LASTEXITCODE
}

# Microsoft release metadata, verified 2026-12-12. Do not execute a downloaded installer.
$sdkUrl = "https://builds.dotnet.microsoft.com/dotnet/Sdk/$sdkVersion/dotnet-sdk-$sdkVersion-win-x64.zip"
$expectedHash = '0f6f74b00a3a610520f722ae54ef00fdd5039df797eae23f42ed705a0d7d156759ca4aedbf888f5039d60d75e9a547e330e03e3f73a567a06c519fb09237c282'
$downloadRoot = Join-Path $labRoot '.local/downloads'
New-Item -ItemType Directory -Force $downloadRoot, $sdkRoot | Out-Null
$archive = Join-Path $downloadRoot "dotnet-sdk-$sdkVersion-win-x64.zip"
if (-not (Test-Path $archive)) {
    Invoke-WebRequest $sdkUrl -OutFile $archive
}
if ((Get-FileHash $archive -Algorithm SHA512).Hash -ine $expectedHash) {
    throw "SDK SHA-512 mismatch: $archive"
}
Expand-Archive -LiteralPath $archive -DestinationPath $sdkRoot -Force
& $sdkExe --version
if ($LASTEXITCODE -ne 0) { throw 'Local SDK installation failed' }
