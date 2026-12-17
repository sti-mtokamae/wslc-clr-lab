[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$labRoot = Split-Path $PSScriptRoot -Parent
$entry = Join-Path $labRoot 'scripts/invoke-host-process.ps1'
$fixture = Join-Path $PSScriptRoot 'fixtures/host-process.ps1'
$shellExe = Join-Path $PSHOME 'pwsh.exe'

# Consumer cwd must not affect source discovery. Exercise PowerShell binding,
# not just the C# method: empty and special arguments must survive this entry.
Push-Location ([IO.Path]::GetTempPath())
try {
    $values = [string[]]@('', 'two words', '日本語', 'quote"inside', '$(never-run); & |')
    $result = & $entry -Executable $shellExe -ArgumentList (@('-NoProfile', '-File', $fixture, 'arguments') + $values)
    $actual = @($result.StandardOutput | ConvertFrom-Json)
    if ($result.ExitCode -ne 0 -or $result.TimedOut -or $actual.Count -ne $values.Count) {
        throw 'PowerShell entry argument check failed'
    }
    for ($index = 0; $index -lt $values.Count; $index++) {
        if ($actual[$index] -cne $values[$index]) { throw "Argument $index changed" }
    }

    # Repeated invocation reuses the loaded type and preserves failure details.
    $result = & $entry -Executable $shellExe -ArgumentList @('-NoProfile', '-File', $fixture, 'output')
    if ($result.ExitCode -ne 7 -or $result.TimedOut -or
        $result.StandardOutput.Length -ne 262144 -or $result.StandardError.Length -ne 262144) {
        throw 'PowerShell entry lost output or the nonzero exit code'
    }
    $result = & $entry -Executable $shellExe -ArgumentList @('-NoProfile', '-File', $fixture, 'wait') -TimeoutMs 1500
    if (-not $result.TimedOut -or $result.ElapsedMs -ge 15000) {
        throw 'PowerShell entry timeout did not finish promptly'
    }
    Write-Host 'PASS: PowerShell entry from another cwd, literal arguments, repeated use, failure output and timeout.'
} finally { Pop-Location }
