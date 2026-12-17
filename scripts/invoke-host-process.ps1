[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Executable,
    [AllowEmptyCollection()][AllowEmptyString()][string[]]$ArgumentList = @(),
    [ValidateRange(1, 2147483647)][int]$TimeoutMs = 30000
)

$ErrorActionPreference = 'Stop'
$labRoot = Split-Path $PSScriptRoot -Parent
if (-not ('WslcClrLab.HostProcess' -as [type])) {
    Add-Type -Path (Join-Path $labRoot 'HostProcess.cs')
}

# Return the same result type used by the CLR recipes. The caller owns policy
# and presentation, including nonzero exit codes and normal application stderr.
[WslcClrLab.HostProcess]::Run($Executable, $ArgumentList, $TimeoutMs)
