[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$labRoot = Split-Path $PSScriptRoot -Parent
$checkRoot = Join-Path $labRoot '.local/nrepl-check'
$appRoot = Join-Path $checkRoot 'app'
$runRoot = Join-Path $checkRoot ('run-' + [guid]::NewGuid().ToString('N'))
$portFile = Join-Path $runRoot '.nrepl-port'

function Send-NreplEval([int]$Port, [string]$Code, [switch]$Stopping) {
    $message = 'd'
    foreach ($entry in ([ordered]@{code=$Code; id='lifecycle'; ns='user'; op='eval'}).GetEnumerator()) {
        foreach ($value in @($entry.Key, $entry.Value)) {
            $message += [Text.Encoding]::UTF8.GetByteCount($value).ToString() + ':' + $value
        }
    }
    $message += 'e'
    $client = [Net.Sockets.TcpClient]::new()
    try {
        $client.Connect('127.0.0.1', $Port)
        $stream = $client.GetStream()
        $stream.ReadTimeout = 10000
        $bytes = [Text.Encoding]::UTF8.GetBytes($message)
        $stream.Write($bytes, 0, $bytes.Length)
        $buffer = [byte[]]::new(16384)
        $reply = ''
        while ($reply -notmatch '4:done') {
            try { $read = $stream.Read($buffer, 0, $buffer.Length) }
            catch [IO.IOException] { if ($Stopping) { break }; throw }
            if ($read -eq 0) { if ($Stopping) { break }; throw 'Disconnected before eval completed.' }
            $reply += [Text.Encoding]::UTF8.GetString($buffer, 0, $read)
        }
        if (-not $Stopping) { return $reply }
    }
    finally { $client.Dispose() }
}

Push-Location $labRoot
try {
    & ./dotnet.ps1 build --no-restore --output $appRoot
    if ($LASTEXITCODE -ne 0) { throw 'Build failed.' }
    New-Item -ItemType Directory -Path $runRoot -Force | Out-Null
    foreach ($attempt in 1..2) {
        $start = [Diagnostics.ProcessStartInfo]::new((Join-Path $labRoot '.dotnet/dotnet.exe'))
        $start.WorkingDirectory = $runRoot
        $start.UseShellExecute = $false
        $start.CreateNoWindow = $true
        $start.RedirectStandardOutput = $true
        $start.RedirectStandardError = $true
        $start.Environment.Remove('JACK_IN_NREPL_PORT_FILE') | Out-Null
        foreach ($argument in @((Join-Path $appRoot 'WslcClrLab.dll'), '--nrepl', '0')) {
            $start.ArgumentList.Add($argument)
        }
        $hostProcess = [Diagnostics.Process]::Start($start)
        $stdout = $hostProcess.StandardOutput.ReadToEndAsync()
        $stderr = $hostProcess.StandardError.ReadToEndAsync()
        $idleClient = [Net.Sockets.TcpClient]::new()
        try {
            $timer = [Diagnostics.Stopwatch]::StartNew()
            while (-not (Test-Path -LiteralPath $portFile)) {
                if ($hostProcess.HasExited) { throw ('Host exited before ready: ' + $stderr.Result) }
                if ($timer.Elapsed.TotalSeconds -gt 90) { throw 'Host startup timed out.' }
                Start-Sleep -Milliseconds 200
            }
            $port = [int](Get-Content -LiteralPath $portFile)
            # Keep a client blocked on input, as Calva does between evaluations.
            $idleClient.Connect('127.0.0.1', $port)
            $reply = Send-NreplEval $port '(System.Environment/ProcessId)'
            if (-not $reply.Contains([string]$hostProcess.Id)) { throw 'Unexpected eval response.' }
            Send-NreplEval $port '(WslcClrLab.Lab/Stop)' -Stopping
            if (-not $hostProcess.WaitForExit(10000)) { throw 'Host stayed alive with an idle client.' }
            if ($hostProcess.ExitCode -ne 0) { throw ('Host exit code: ' + $hostProcess.ExitCode) }
            if (Test-Path -LiteralPath $portFile) { throw 'Port file remained after shutdown.' }
            Write-Output "PASS $attempt`: eval, idle-client shutdown, exit 0, port-file cleanup."
        }
        finally {
            $idleClient.Dispose()
            if (-not $hostProcess.HasExited) {
                $hostProcess.Kill()
                $hostProcess.WaitForExit()
            }
            $hostProcess.Dispose()
        }
    }
}
finally { Pop-Location }
