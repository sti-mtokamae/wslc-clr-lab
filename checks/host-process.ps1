[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$labRoot = Split-Path $PSScriptRoot -Parent
Add-Type -Path (Join-Path $labRoot 'HostProcess.cs')
$shellExe = Join-Path $PSHOME 'pwsh.exe'
$fixture = Join-Path $PSScriptRoot 'fixtures/host-process.ps1'

# Verify ArgumentList preserves empty strings, spaces, quotes and shell syntax.
$values = [string[]]@('', 'two words', '日本語', 'quote"inside', '$(never-run); & |')
$result = [WslcClrLab.HostProcess]::Run($shellExe,
    [string[]](@('-NoProfile', '-File', $fixture, 'arguments') + $values), 15000)
$actual = @($result.StandardOutput | ConvertFrom-Json)
if ($result.ExitCode -ne 0 -or $result.TimedOut -or $actual.Count -ne $values.Count) {
    throw "Argument check failed: $($result.StandardError)"
}
for ($index = 0; $index -lt $values.Count; $index++) {
    if ($actual[$index] -cne $values[$index]) { throw "Argument $index changed" }
}

# More than a pipe buffer on both streams, with a failing exit code.
$result = [WslcClrLab.HostProcess]::Run($shellExe,
    [string[]]@('-NoProfile', '-File', $fixture, 'output'), 15000)
if ($result.ExitCode -ne 7 -or $result.TimedOut -or
    $result.StandardOutput.Length -ne 262144 -or $result.StandardError.Length -ne 262144) {
    throw 'Concurrent output/nonzero exit check failed'
}

$result = [WslcClrLab.HostProcess]::Run($shellExe,
    [string[]]@('-NoProfile', '-File', $fixture, 'wait'), 1500)
if (-not $result.TimedOut -or $result.ElapsedMs -ge 15000) {
    throw 'Timeout did not stop the child command promptly'
}

$missingFailed = $false
try { [WslcClrLab.HostProcess]::Run('wslc-lab-missing-executable.exe', [string[]]@(), 1000) | Out-Null }
catch [ComponentModel.Win32Exception] { $missingFailed = $true }
if (-not $missingFailed) { throw 'Missing executable was mistaken for success' }

'PASS: argument boundaries/Unicode, concurrent stdout/stderr, exit 7, timeout, missing executable.'
