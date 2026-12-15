[CmdletBinding()]
param([ValidateSet('watch','compile','stop')][string]$Action = 'watch')
$ErrorActionPreference = 'Stop'
& (Join-Path $PSScriptRoot '../../../browser-repl/extensions/react/project.ps1') -ProjectRoot $PSScriptRoot -Action $Action
