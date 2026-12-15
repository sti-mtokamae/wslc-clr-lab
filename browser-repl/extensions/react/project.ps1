[CmdletBinding()]
param([Parameter(Mandatory)][string]$ProjectRoot,
      [ValidateSet('watch','compile','stop')][string]$Action = 'watch')
$ErrorActionPreference = 'Stop'
$shared = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
$project = (Resolve-Path -LiteralPath $ProjectRoot).Path
if ($Action -ne 'stop') {
    $public = Join-Path $project '.local/public'
    New-Item -ItemType Directory -Path $public -Force | Out-Null
    if (Test-Path -LiteralPath (Join-Path $project 'index.html')) {
        Copy-Item -LiteralPath (Join-Path $project 'index.html') -Destination (Join-Path $public 'index.html') -Force
    }
    & (Join-Path $shared '.local/node-v24.24.0-win-x64/node.exe') (Join-Path $PSScriptRoot 'build-host.mjs') `
        (Join-Path $project 'host.mjs') (Join-Path $public 'react-host.js')
    if ($LASTEXITCODE -ne 0) { throw 'React host bundle failed; run extensions/react/bootstrap.ps1 first.' }
}
& (Join-Path $shared 'scripts/repl.ps1') -Action $Action -ProjectRoot $project
