[CmdletBinding()]
param()
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
$labRoot = Split-Path $PSScriptRoot -Parent
. (Join-Path $labRoot 'scripts/java-runtime.ps1')
$jdk = Get-LabJavaSettings $labRoot
$savedHome = [Environment]::GetEnvironmentVariable('JAVA_HOME', 'Process')
$savedPath = [Environment]::GetEnvironmentVariable('PATH', 'Process')
$fixture = [IO.Path]::GetFullPath((Join-Path $labRoot ('.local/java-check-' + [guid]::NewGuid().ToString('N'))))
function Assert-Restored([string]$ExpectedHome) {
    if ([Environment]::GetEnvironmentVariable('JAVA_HOME', 'Process') -cne $ExpectedHome -or
        [Environment]::GetEnvironmentVariable('PATH', 'Process') -cne $savedPath) {
        throw 'Java invocation leaked environment changes.'
    }
}
try {
    New-Item -ItemType Directory -Path $fixture | Out-Null
    Copy-Item -LiteralPath (Join-Path $labRoot 'java.json') -Destination (Join-Path $fixture 'java.json')
    $env:JAVA_HOME = Join-Path $fixture 'missing-system-java'
    $sentinel = $env:JAVA_HOME
    $source = Join-Path $fixture 'Probe.java'
    'class Probe { public static void main(String[] args) { System.out.println(System.getProperty("java.home")); System.out.println(System.getProperty("java.runtime.version")); System.out.println(System.getenv("JAVA_HOME")); } }' |
        Set-Content -LiteralPath $source -Encoding utf8NoBOM
    $result = @(& (Join-Path $labRoot 'java.ps1') $source)
    if ($LASTEXITCODE -ne 0 -or $result.Count -ne 3 -or $result[0] -ne $jdk.Home -or
        $result[1] -notin @($jdk.Config.version, "$($jdk.Config.version)-LTS") -or $result[2] -ne $jdk.Home) {
        throw 'Java source compilation did not use the pinned JDK and JAVA_HOME.'
    }
    Assert-Restored $sentinel
    try { Invoke-WithLabJava $labRoot { throw 'expected-java-check-failure' } }
    catch { if ($_.Exception.Message -ne 'expected-java-check-failure') { throw } }
    Assert-Restored $sentinel
    & (Join-Path $labRoot 'java.ps1') --invalid-java-check-option 2>$null
    if ($LASTEXITCODE -eq 0) { throw 'Java wrapper swallowed a native failure.' }
    Assert-Restored $sentinel
    [Environment]::SetEnvironmentVariable('JAVA_HOME', [NullString]::Value, 'Process')
    Invoke-WithLabJava $labRoot { if ($env:JAVA_HOME -ne $jdk.Home) { throw 'Wrong JAVA_HOME.' } }
    if ($null -ne [Environment]::GetEnvironmentVariable('JAVA_HOME', 'Process')) { throw 'Originally absent JAVA_HOME was not removed.' }
    $missingRejected = $false
    try { Get-LabJavaHome $fixture | Out-Null }
    catch { if ($_.Exception.Message -notlike 'Pinned JDK is not prepared*') { throw }; $missingRejected = $true }
    if (-not $missingRejected) { throw 'Missing pinned JDK was accepted.' }
    $global:LASTEXITCODE = 0
    'PASS: pinned JDK source compilation; JAVA_HOME/PATH restoration on success, exception and native failure; no system-Java fallback.'
} finally {
    $value = if ($null -eq $savedHome) { [NullString]::Value } else { $savedHome }
    [Environment]::SetEnvironmentVariable('JAVA_HOME', $value, 'Process')
    [Environment]::SetEnvironmentVariable('PATH', $savedPath, 'Process')
    if (Test-Path -LiteralPath $fixture) {
        $resolved = (Resolve-Path -LiteralPath $fixture).Path
        $allowed = [IO.Path]::GetFullPath((Join-Path $labRoot '.local')) + [IO.Path]::DirectorySeparatorChar
        if (-not $resolved.StartsWith($allowed, [StringComparison]::OrdinalIgnoreCase)) { throw 'Unexpected Java check cleanup path.' }
        Remove-Item -LiteralPath $resolved -Recurse -Force
    }
}
