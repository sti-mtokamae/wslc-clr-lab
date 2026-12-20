[CmdletBinding()]
param()
$ErrorActionPreference = 'Stop'
$labRoot = Split-Path $PSScriptRoot -Parent
$entry = Join-Path $labRoot 'scripts/invoke-readiness.ps1'
# Use a fresh PowerShell so the current source, not an earlier Add-Type, is tested.
if ('WslcClrLab.HostReadiness' -as [type]) { throw 'Run this check in a fresh PowerShell process.' }
Add-Type -Path @((Join-Path $labRoot 'HostReadiness.cs'), (Join-Path $PSScriptRoot 'fixtures/ReadinessChecks.cs'))
$count = [ReadinessChecks]::Synthetic()
Write-Output "PASS: $count C# readiness assertions (synthetic CLI only)."

$runRoot = Join-Path $labRoot ('.local/readiness-common-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $runRoot | Out-Null
$portFile = Join-Path $runRoot 'http.port'
$start = [Diagnostics.ProcessStartInfo]::new((Join-Path $PSHOME 'pwsh.exe'))
$start.UseShellExecute = $false
$start.CreateNoWindow = $true
$start.RedirectStandardOutput = $true
$start.RedirectStandardError = $true
foreach ($argument in @('-NoProfile', '-File', (Join-Path $PSScriptRoot 'fixtures/readiness-http.ps1'), '-PortFile', $portFile)) {
    $start.ArgumentList.Add($argument)
}
$fixture = [Diagnostics.Process]::Start($start)
$stdout = $fixture.StandardOutput.ReadToEndAsync()
$stderr = $fixture.StandardError.ReadToEndAsync()
try {
    $timer = [Diagnostics.Stopwatch]::StartNew()
    while (-not (Test-Path -LiteralPath $portFile)) {
        if ($fixture.HasExited) { throw ('HTTP fixture exited: ' + $stderr.Result) }
        if ($timer.Elapsed.TotalSeconds -gt 15) { throw 'HTTP fixture startup timeout' }
        Start-Sleep -Milliseconds 50
    }
    $baseUrl = 'http://127.0.0.1:' + (Get-Content -Raw -LiteralPath $portFile).Trim()
    # The public PowerShell entry must work independently of caller cwd and REPL.
    Push-Location ([IO.Path]::GetTempPath())
    try {
        foreach ($path in @('/ready', '/headers-only')) {
            $result = & $entry -Url ($baseUrl + $path) -ExpectedStatuses 200
            if (-not $result.Ok -or $result.LastCheck.Retryable -or $result.LastCheck.Retried) { throw "HTTP success failed: $path" }
        }
        $result = & $entry -Url ($baseUrl + '/recover?run=' + [guid]::NewGuid().ToString('N')) -ExpectedStatuses 200 -IntervalMs 25
        if (-not $result.Ok -or $result.Attempts -ne 2 -or -not $result.Observations[0].Retried -or $result.LastCheck.Retried) {
            throw 'HTTP not-ready to ready transition failed'
        }
        foreach ($test in @(@('/unavailable', 503), @('/redirect', 302))) {
            $result = & $entry -Url ($baseUrl + $test[0]) -ExpectedStatuses 200 -TimeoutMs 500 -IntervalMs 40 -ProbeTimeoutMs 200
            if ($result.Reason -ne 'timeout' -or $result.Ok -or -not ($result.Observations.StatusCode -contains $test[1])) {
                throw ('HTTP status mismatch not retained: ' + $test[0])
            }
            if ($result.Observations.StatusCode -contains 200) { throw 'Unexpected redirect following' }
        }
        $result = & $entry -Url ($baseUrl + '/redirect') -ExpectedStatuses 302
        if (-not $result.Ok -or $result.LastCheck.StatusCode -ne 302 -or $result.LastCheck.Retryable) { throw 'Explicit 302 expectation failed' }
        $result = & $entry -Container 'fixture-only' -Executable (Join-Path $runRoot 'does-not-exist.exe')
        if ($result.Reason -ne 'inspection-failed' -or $result.Attempts -ne 1 -or -not $result.LastCheck.Error) {
            throw 'PowerShell PostgreSQL runner start failure not retained'
        }
        $result = & $entry -Url ($baseUrl + '/drop') -ExpectedStatuses 200 -TimeoutMs 1200 -IntervalMs 40 -ProbeTimeoutMs 500
        if ($result.Reason -ne 'timeout' -or -not ($result.Observations.Reason -contains 'http-request-failed')) { throw 'HTTP disconnect not retained' }
        $result = & $entry -Url ($baseUrl + '/slow') -ExpectedStatuses 200 -TimeoutMs 500 -IntervalMs 40 -ProbeTimeoutMs 150
        if ($result.Reason -ne 'timeout' -or $result.ElapsedMs -gt 3000 -or $result.LastCheck.Reason -ne 'probe-timeout') {
            throw 'HTTP deadline did not bound a delayed response'
        }
    } finally { Pop-Location }
    Write-Output 'PASS: PowerShell entry, another cwd, headers only, retry, 503, 302, no redirects, disconnect, deadline, CLI startup failure.'
} finally {
    if (-not $fixture.HasExited) { $fixture.Kill($true); $fixture.WaitForExit() }
    $fixture.Dispose()
    if (Test-Path -LiteralPath $portFile) { Remove-Item -LiteralPath $portFile }
    Remove-Item -LiteralPath $runRoot
}
