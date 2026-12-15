param([Parameter(ValueFromRemainingArguments = $true)][string[]]$JavaArgs)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'scripts/java-runtime.ps1')
Invoke-WithLabJava $PSScriptRoot {
    & (Join-Path $env:JAVA_HOME 'bin/java.exe') @JavaArgs
}
exit $LASTEXITCODE
