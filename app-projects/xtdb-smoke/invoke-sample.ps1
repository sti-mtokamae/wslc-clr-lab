[CmdletBinding()]
param(
    [Parameter(Mandatory)][ValidateSet('Put','Get')][string]$Action,
    [Parameter(Mandatory)][string]$TargetFile,
    [string]$LocalId = 'wslc-wait'
)

$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$target = Get-Content -Raw -LiteralPath $TargetFile | ConvertFrom-Json
$sessions = wslc system session list
if ($LASTEXITCODE -or -not $target.Session -or
    -not ($sessions -match ('\s' + [regex]::Escape($target.Session) + '\s*$'))) {
    throw 'The specified WSLc session is not active.'
}
$status = & (Join-Path $PSScriptRoot 'xtdb.ps1') -Action Status -Session $target.Session `
    -Name $target.Name -Owner $target.Owner -SqlPort $target.SqlPort -HealthPort $target.HealthPort
$mounts = @($status.Mounts | Where-Object Destination -CEQ '/var/lib/xtdb')
if (-not $status.Running -or -not $target.DataDirectory -or $mounts.Count -ne 1 -or
    $mounts[0].Type -cne 'bind' -or -not $mounts[0].ReadWrite -or
    $mounts[0].Source -ine (Resolve-Path -LiteralPath $target.DataDirectory).Path) {
    throw 'Expected the running instance and exact writable bind mount in the local profile.'
}

$project = Join-Path $PSScriptRoot 'XtdbSmoke.csproj'
& (Join-Path $root 'dotnet.ps1') run --project $project --no-build -- "sample-$($Action.ToLowerInvariant())" $target.SqlPort $LocalId $root
if ($LASTEXITCODE) { throw "Sample client exited $LASTEXITCODE." }
