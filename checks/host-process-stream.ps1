[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$labRoot = Split-Path $PSScriptRoot -Parent
Add-Type -Path (Join-Path $labRoot 'HostProcessStream.cs')
$shellExe = Join-Path $PSHOME 'pwsh.exe'
$fixture = Join-Path $PSScriptRoot 'fixtures/host-process.ps1'

function Wait-Snapshot($Stream, [scriptblock]$Condition) {
    $timer = [Diagnostics.Stopwatch]::StartNew()
    do {
        $snapshot = $Stream.Snapshot()
        if (& $Condition $snapshot) { return $snapshot }
        if ($timer.Elapsed.TotalSeconds -gt 15) { throw 'Stream condition timed out' }
        Start-Sleep -Milliseconds 25
    } while ($true)
}

try {
    # Read before process exit; bound both buffers even for output without lines.
    foreach ($attempt in 1..2) {
        $stream = [WslcClrLab.HostProcessStream]::Start($shellExe,
            [string[]]@('-NoProfile', '-File', $fixture, 'stream'), 1024)
        try {
            $ready = Wait-Snapshot $stream { param($s) $s.StandardOutput.EndsWith('ready') -and $s.StandardError.EndsWith('ready') }
            if ($ready.Completed -or $ready.StandardOutput.Length -gt 1024 -or
                $ready.StandardError.Length -gt 1024 -or $ready.DroppedOutputChars -le 0 -or
                $ready.DroppedErrorChars -le 0) { throw 'Live bounded-buffer check failed' }
            $stopped = $stream.Stop(5000)
            if (-not $stopped.Completed -or -not $stopped.Cancelled) { throw 'Cancellation did not complete' }
            $again = $stream.Stop(5000)
            if ($again.ExitCode -ne $stopped.ExitCode -or $again.StandardOutput -cne $stopped.StandardOutput) {
                throw 'Repeated Stop changed the retained result'
            }
            if ([WslcClrLab.HostProcessStream]::ActiveCount -ne 0) { throw 'Stream registration leaked' }
        }
        finally { $stream.Dispose() }
    }
    # Natural failure must be distinct from a requested cancellation.
    $stream = [WslcClrLab.HostProcessStream]::Start($shellExe,
        [string[]]@('-NoProfile', '-File', $fixture, 'output'), 1024)
    try {
        $done = Wait-Snapshot $stream { param($s) $s.Completed }
        if ($done.ExitCode -ne 7 -or $done.Cancelled -or $done.Error -or
            $done.StandardOutput.Length -ne 1024 -or $done.StandardError.Length -ne 1024) {
            throw 'Natural exit/output check failed'
        }
    }
    finally { $stream.Dispose() }
    'PASS: live reads, bounded buffers, cancellation, idempotent cleanup, restart, natural exit 7.'
}
finally { [WslcClrLab.HostProcessStream]::StopAll() }
