[CmdletBinding()]
param([ValidateRange(0, 65535)][int]$Port = 0)

$ErrorActionPreference = 'Stop'
$labDotnet = Join-Path $PSScriptRoot '../../dotnet.ps1'
Push-Location $PSScriptRoot
try {
    New-Item -ItemType Directory -Force -Path .local | Out-Null
    # Refuse to rebuild a running host; it owns the same lock while active.
    $buildLock = [IO.FileStream]::new((Join-Path $PSScriptRoot '.local/nrepl-host.lock'),
        [IO.FileMode]::OpenOrCreate, [IO.FileAccess]::ReadWrite, [IO.FileShare]::None)
    try {
        & $labDotnet build ClrStarBridge.csproj --no-restore --output .local/host
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }
    finally { $buildLock.Dispose() }
    & $labDotnet .local/host/ClrStarBridge.dll --nrepl $Port
    exit $LASTEXITCODE
}
finally { Pop-Location }
