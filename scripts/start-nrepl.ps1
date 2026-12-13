[CmdletBinding()]
param([ValidateRange(0, 65535)][int]$Port = 0)

$ErrorActionPreference = 'Stop'
$labRoot = Split-Path $PSScriptRoot -Parent
Push-Location $labRoot
try {
    # Keep the user's ordinary console REPL build separate from this host.
    & ./dotnet.ps1 build --no-restore --output .local/nrepl-app
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    & ./dotnet.ps1 .local/nrepl-app/WslcClrLab.dll --nrepl $Port
    exit $LASTEXITCODE
}
finally {
    Pop-Location
}
