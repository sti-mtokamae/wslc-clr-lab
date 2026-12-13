param([Parameter(ValueFromRemainingArguments = $true)][string[]]$DotnetArgs)

$ErrorActionPreference = 'Stop'
$sdkRoot = Join-Path $PSScriptRoot '.dotnet'
$sdkExe = Join-Path $sdkRoot 'dotnet.exe'
if (-not (Test-Path $sdkExe)) { throw 'Run .\scripts\bootstrap.ps1 first.' }

$env:DOTNET_ROOT = $sdkRoot
$env:DOTNET_CLI_HOME = Join-Path $PSScriptRoot '.local/dotnet-home'
$env:NUGET_PACKAGES = Join-Path $PSScriptRoot '.local/nuget/packages'
$env:DOTNET_CLI_TELEMETRY_OPTOUT = '1'
$env:DOTNET_NOLOGO = '1'
& $sdkExe @DotnetArgs
exit $LASTEXITCODE
