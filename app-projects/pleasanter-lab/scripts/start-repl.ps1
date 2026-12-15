[CmdletBinding()]
param([ValidateRange(0, 65535)][int]$NreplPort = 0, [switch]$BrowserRepl)
$ErrorActionPreference = 'Stop'
& (Join-Path $PSScriptRoot 'app.ps1') build-repl
& (Join-Path $PSScriptRoot 'app.ps1') run-repl -NreplPort $NreplPort -BrowserRepl:$BrowserRepl
