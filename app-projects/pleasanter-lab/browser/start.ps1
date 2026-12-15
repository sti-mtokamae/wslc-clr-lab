[CmdletBinding()]
param([ValidateSet('watch', 'compile', 'stop')][string]$Action = 'watch')
$ErrorActionPreference = 'Stop'
$shared = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../../../browser-repl'))
& (Join-Path $shared 'scripts/repl.ps1') -Action $Action -ProjectRoot $PSScriptRoot
